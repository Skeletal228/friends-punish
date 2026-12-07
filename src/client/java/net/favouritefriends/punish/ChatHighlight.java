package net.favouritefriends.punish;

import net.favouritefriends.punish.mixin.ChatComponentAccessor;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;

/**
 * Подсветка нарушения в чате на несколько секунд.
 *
 * Как было раньше с красным экраном: строка загорается красной на alertFlashSeconds
 * секунд (по умолчанию 3) и потом возвращается к обычному виду. Экран при этом
 * не заливается — краснеет только само нарушение.
 *
 * Строка ищется среди самых свежих сообщений: сначала по самому объекту красной
 * строки (даже если к ней потом дописали кнопки), и только если его нет — по
 * точному тексту. Так две одинаковые строки подряд не путаются, и каждая гаснет.
 */
public final class ChatHighlight {

	/**
	 * Сколько самых свежих сообщений просматривать. Подсветка живёт секунды,
	 * так что строка всегда рядом; весь чат (тысячи сообщений) перебирать незачем.
	 */
	private static final int SCAN_LIMIT = 400;
	private static final class Slot {
		/** Строка, которую показываем, пока горит подсветка. */
		final Component red;
		/** Строка без подсветки — её возвращаем через N секунд. */
		final Component plain;
		final long until;
		/** Строка уже погашена — второй раз не трогаем. */
		boolean restored;
		long nextRetryAt;
		int missedScans;

		Slot(Component red, Component plain, long until) {
			this.red = red;
			this.plain = plain;
			this.until = until;
		}
	}

	private static final List<Slot> slots = new ArrayList<>();

	private ChatHighlight() {}

	/** Запомнить пару «красный вариант / обычный вариант» и снять подсветку по времени. */
	public static void schedule(Component red, Component plain) {
		if (red == null || plain == null) return;
		PunishConfig cfg = PunishClient.CONFIG;
		int sec = cfg == null ? 3 : Math.max(1, Math.min(10, cfg.alertFlashSeconds));
		long until = System.nanoTime() + (long) sec * 1_000_000_000L;
		synchronized (slots) {
			slots.removeIf(s -> s.restored);
			slots.add(new Slot(red, plain, until));
			if (slots.size() > 40) slots.remove(0);
		}
	}

	/**
	 * Та же строка чата, но без красной подсветки — в таком виде чат сохраняется
	 * на диск, чтобы после перезапуска игры нарушение не осталось красным навсегда.
	 * Подсветки на строке нет — возвращается она сама.
	 */
	public static Component plain(Component content) {
		if (content == null) return null;
		List<Slot> list;
		synchronized (slots) {
			if (slots.isEmpty()) return content;
			list = new ArrayList<>(slots);
		}
		try {
			// Сначала по самому объекту красной строки (как и при гашении)...
			for (int i = list.size() - 1; i >= 0; i--) {
				Slot s = list.get(i);
				if (s.restored || !contains(content, s.red, 0)) continue;
				Component back = swap(content, s.red, s.plain, 0);
				return back == null ? s.plain : back;
			}
			// ...и только потом по точному тексту (время и счётчик (x2), которые
			// дописывает сам мод, в сравнении не участвуют и остаются на месте).
			String text = ChatCompact.withoutExtras(content.getString());
			for (int i = list.size() - 1; i >= 0; i--) {
				Slot s = list.get(i);
				if (!s.restored && text.equals(s.red.getString())) return ChatCompact.rewrap(content, s.plain);
			}
		} catch (Throwable ignored) {}
		return content;
	}

	/**
	 * Вызывается каждый тик клиента.
	 * Важное ограничение: не более одной истёкшей подсветки за тик. Раньше в один тик
	 * копировался список всех слотов, затем для каждого истёкшего слота сканировались
	 * сотни сообщений и перестраивался чат. При пачке совпавших таймеров это давало
	 * заметный фриз. Теперь работа строго дозируется и не создаёт промежуточные списки.
	 */
	public static void tick() {
		long now = System.nanoTime();
		Slot due = null;
		synchronized (slots) {
			var iterator = slots.iterator();
			while (iterator.hasNext()) {
				Slot slot = iterator.next();
				if (slot.restored) {
					iterator.remove();
					continue;
				}
				if (now >= slot.until && now >= slot.nextRetryAt) {
					// Если строка уже выпала из окна свежих сообщений, не сканируем чат 20 раз/с.
					slot.nextRetryAt = now + 250_000_000L;
					due = slot;
					break;
				}
			}
		}
		if (due == null) return;

		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.gui == null) return;
		ChatComponent chat = ChatBridge.chat();
		if (chat == null) return;
		List<GuiMessage> all = messages(chat);
		if (all == null) return;

		boolean finished = false;
		int idx = find(all, due);
		if (idx >= 0) {
			GuiMessage old = all.get(idx);
			try {
				Component back = swap(old.content(), due.red, due.plain, 0);
				if (back == null) back = ChatCompact.rewrap(old.content(), due.plain);
				GuiMessage calm = new GuiMessage(old.addedTime(), back, old.signature(), old.source(), old.tag());
				all.set(idx, calm);
				ChatCompact.replaced(old, calm);
				refresh(chat);
				finished = true;
			} catch (Throwable ignored) {
				// Повторим на следующем тике: не теряем исходную строку при временной ошибке.
			}
		} else {
			due.missedScans++;
			if (now - due.until > 5_000_000_000L || due.missedScans >= 20) finished = true;
		}
		if (finished) {
			synchronized (slots) { slots.remove(due); }
		}
	}

	/** Найти красную строку среди свежих сообщений (самое новое — первое в списке). */
	private static int find(List<GuiMessage> all, Slot s) {
		int limit = Math.min(all.size(), SCAN_LIMIT);
		String redText = s.red.getString();
		for (int i = 0; i < limit; i++) {
			GuiMessage m = all.get(i);
			if (m == null || m.content() == null) continue;
			Component content = m.content();
			if (content == s.red) return i;
			String raw = content.getString();
			if (redText.equals(ChatCompact.withoutExtras(raw))) return i;
			// Дерево компонентов обходим только для сообщения, в котором вообще может быть наша строка.
			if ((raw.startsWith(redText) || raw.contains(redText)) && contains(content, s.red, 0)) return i;
		}
		return -1;
	}

	/** Есть ли внутри строки чата та самая красная строка. */
	static boolean contains(Component node, Component red, int depth) {
		if (node == red) return true;
		if (node == null || depth > 6) return false;
		if (isCopyOf(node, red)) return true;
		for (Component child : node.getSiblings()) {
			if (contains(child, red, depth + 1)) return true;
		}
		return false;
	}

	/**
	 * Строка чата с красной частью, заменённой на обычную. Всё, что дописано
	 * вокруг (кнопки, ответ по правилам), остаётся. null — красной части нет.
	 */
	static Component swap(Component node, Component red, Component plain, int depth) {
		if (node == red) return plain;
		if (node == null || depth > 6) return null;
		List<Component> parts = node.getSiblings();
		if (isCopyOf(node, red)) {
			MutableComponent out = plain.copy();
			for (int i = red.getSiblings().size(); i < parts.size(); i++) out.append(parts.get(i));
			return out;
		}
		for (int i = 0; i < parts.size(); i++) {
			Component replaced = swap(parts.get(i), red, plain, depth + 1);
			if (replaced == null) continue;
			MutableComponent out = MutableComponent.create(node.getContents()).setStyle(node.getStyle());
			for (int j = 0; j < parts.size(); j++) out.append(j == i ? replaced : parts.get(j));
			return out;
		}
		return null;
	}

	/** Копия красной строки, к которой дописали что-то в конец: начало у них общее. */
	private static boolean isCopyOf(Component node, Component red) {
		List<Component> mine = red.getSiblings();
		List<Component> theirs = node.getSiblings();
		if (mine.isEmpty() || theirs.size() < mine.size()) return false;
		for (int i = 0; i < mine.size(); i++) {
			if (theirs.get(i) != mine.get(i)) return false;
		}
		return true;
	}

	private static List<GuiMessage> messages(ChatComponent chat) {
		try {
			return ((ChatComponentAccessor) chat).friendsPunish$allMessages();
		} catch (Throwable t) {
			return null;
		}
	}

	/** Показать изменённую строку. Чат при этом не сдвигается: пролистан вверх — остаётся там же. */
	private static void refresh(ChatComponent chat) {
		try {
			if (chat instanceof ChatHooks hooks) hooks.friendsPunish$refreshInPlace();
			else ((ChatComponentAccessor) chat).friendsPunish$refreshTrimmedMessages();
		} catch (Throwable ignored) {}
	}
}
