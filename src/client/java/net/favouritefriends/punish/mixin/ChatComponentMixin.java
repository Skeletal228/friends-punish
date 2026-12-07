package net.favouritefriends.punish.mixin;

import net.favouritefriends.punish.ChatCompact;
import net.favouritefriends.punish.ChatHooks;
import net.favouritefriends.punish.ChatPatches;
import net.favouritefriends.punish.ChatSearch;
import net.favouritefriends.punish.ChatStore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.function.Predicate;

/**
 * Длинная история чата, листание и поиск.
 *
 * Обычная игра хранит только 100 последних сообщений и 100 строк на экране:
 * всё, что старше, удаляется, и листать дальше некуда. Здесь оба ограничения
 * сняты — чат держит ChatSearch.MAX_MESSAGES сообщений, и все они листаются.
 *
 * Чат также не очищается при выходе с сервера (F3+D очищает как раньше),
 * а каждое новое сообщение уходит в ChatStore — он хранит чат между запусками игры.
 *
 * Перед каждым сообщением ставится время, одинаковые сообщения подряд
 * склеиваются в одно со счётчиком (x2) — см. ChatTime и ChatCompact.
 *
 * Поиск ничего не удаляет: он только решает, какие сообщения показывать.
 *
 * Всё это включается одной галочкой в настройках — «Функции ChatPatches» (см. ChatPatches).
 * Пока она выключена, каждая врезка сразу отдаёт управление игре, и чат работает так,
 * как будто мода нет: 100 сообщений, без времени и счётчика, при выходе с сервера стирается.
 */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin implements ChatHooks {

	@Shadow @Final private List<GuiMessage> allMessages;
	@Shadow @Final private List<GuiMessage.Line> trimmedMessages;
	@Shadow @Final private Minecraft minecraft;
	@Shadow private int chatScrollbarPos;
	@Shadow private Predicate<GuiMessage> visibleMessageFilter;

	@Shadow
	private int getWidth() {
		throw new AssertionError();
	}

	@Shadow
	private double getScale() {
		throw new AssertionError();
	}

	@Shadow
	private int getLineHeight() {
		throw new AssertionError();
	}

	@Shadow
	public abstract void scrollChat(int lines);

	@Shadow
	public abstract int getLinesPerPage();

	@Shadow
	public abstract void resetChatScroll();

	@Shadow
	private void refreshTrimmedMessages() {
		throw new AssertionError();
	}

	/**
	 * Готовые строки каждого сообщения (нижняя строка — первая, как в самом чате).
	 * Разбивка длинного сообщения на строки — самое дорогое место, поэтому она
	 * делается один раз, а при поиске и пересборке чата берётся отсюда.
	 */
	@Unique
	private IdentityHashMap<GuiMessage, GuiMessage.Line[]> friendsPunish$lines = new IdentityHashMap<>();

	/** Текст сообщений для поиска. Живёт, только пока идёт поиск. */
	@Unique
	private IdentityHashMap<GuiMessage, String> friendsPunish$texts = new IdentityHashMap<>();

	/** Ширина чата, под которую нарезаны строки. */
	@Unique
	private int friendsPunish$cacheWidth = -1;

	/** Что решено про сообщение, которое прямо сейчас добавляется в чат: новое оно или повтор. */
	@Unique
	private ChatCompact.Plan friendsPunish$plan;

	// ---------------------------------------------------------------- история

	/** Игра не режет историю на 100 сообщениях — лишнее убираем сами, ниже. */
	@ModifyConstant(method = "addMessageToQueue", constant = @Constant(intValue = 100))
	private int friendsPunish$keepMessages(int limit) {
		return ChatPatches.on() ? Integer.MAX_VALUE : limit;
	}

	/** Игра не режет экранные строки на 100 — иначе листать было бы некуда. */
	@ModifyConstant(method = "addMessageToDisplayQueue", constant = @Constant(intValue = 100))
	private int friendsPunish$keepLines(int limit) {
		return ChatPatches.on() ? Integer.MAX_VALUE : limit;
	}

	/**
	 * Сообщение ещё только идёт в чат: дописываем к нему время, а если это
	 * повтор последнего сообщения — и счётчик (x2). Само прошлое сообщение
	 * убирается чуть позже, когда новое уже встало на место.
	 */
	@ModifyVariable(method = "addMessage", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private Component friendsPunish$timeAndCounter(Component original) {
		friendsPunish$plan = null;
		if (!ChatPatches.on() && !ChatCompact.enabled()) return original;
		try {
			if (original == null) return original;
			long now = System.currentTimeMillis();
			ChatCompact.Plan plan = ChatCompact.plan(allMessages, original, now);
			Component line = ChatCompact.line(original, plan, now);
			friendsPunish$plan = plan;
			return line;
		} catch (Throwable ignored) {
			friendsPunish$plan = null;
			return original;
		}
	}

	/**
	 * Новое сообщение встало в чат: убираем его прошлый повтор, сохраняем на диск,
	 * а самые старые сообщения сверх лимита уходят вместе со своими строками.
	 */
	@Inject(method = "addMessageToQueue", at = @At("TAIL"))
	private void friendsPunish$trimHistory(GuiMessage message, CallbackInfo ci) {
		ChatCompact.Plan plan = friendsPunish$plan;
		friendsPunish$plan = null;
		boolean patchesEnabled = ChatPatches.on();
		boolean compactEnabled = ChatCompact.enabled();
		// Если оба независимых режима выключены, оставляем поведение ванильного чата.
		if (!patchesEnabled && !compactEnabled) return;
		try {
			if (compactEnabled && plan != null && plan.replace() != null) friendsPunish$drop(plan.replace(), message);
		} catch (Throwable ignored) {}
		try {
			long saved = 0L;
			if (patchesEnabled) {
				saved = ChatStore.add(message, plan == null ? 1 : plan.count(), plan == null ? 0L : plan.replaceSaved());
			}
			if (compactEnabled && plan != null) ChatCompact.commit(message, plan, saved);
			else ChatCompact.reset();
		} catch (Throwable ignored) {}
		if (!patchesEnabled) return;
		try {
			boolean dropped = false;
			while (allMessages.size() > ChatSearch.MAX_MESSAGES) {
				GuiMessage old = allMessages.removeLast();
				friendsPunish$lines.remove(old);
				friendsPunish$texts.remove(old);
				while (!trimmedMessages.isEmpty() && trimmedMessages.getLast().parent() == old) {
					trimmedMessages.removeLast();
					dropped = true;
				}
			}
			if (dropped && chatScrollbarPos > 0) scrollChat(0);
		} catch (Throwable ignored) {}
	}

	/**
	 * Убрать из чата прошлый повтор сообщения: само сообщение и его строки на экране.
	 * Новое сообщение (keep) к этому моменту уже стоит первым.
	 */
	@Unique
	private void friendsPunish$drop(GuiMessage old, GuiMessage keep) {
		// Прошлое сообщение стоит сразу за новым; на всякий случай смотрим чуть дальше.
		int limit = Math.min(allMessages.size(), 4);
		boolean removed = false;
		for (int i = 0; i < limit; i++) {
			if (allMessages.get(i) == old) {
				allMessages.remove(i);
				removed = true;
				break;
			}
		}
		if (!removed) return;
		friendsPunish$lines.remove(old);
		friendsPunish$texts.remove(old);

		// Его строки идут сразу за строками нового сообщения (или первыми, если новое не показано).
		int at = 0;
		int size = trimmedMessages.size();
		while (at < size && trimmedMessages.get(at).parent() == keep) at++;
		int gone = 0;
		while (at < trimmedMessages.size() && trimmedMessages.get(at).parent() == old) {
			trimmedMessages.remove(at);
			gone++;
		}
		// Чат пролистан вверх — строк под экраном стало меньше, экран должен остаться на месте.
		if (gone > 0 && chatScrollbarPos > at) {
			chatScrollbarPos = Math.max(0, chatScrollbarPos - gone);
			scrollChat(0);
		}
	}

	/**
	 * Выход с сервера чат не стирает. F3+D (flag = false) стирает как раньше.
	 * С выключенными функциями чат при выходе стирается, как в обычной игре.
	 */
	@Inject(method = "clearMessages", at = @At("HEAD"), cancellable = true)
	private void friendsPunish$keepOnDisconnect(boolean onDisconnect, CallbackInfo ci) {
		if (onDisconnect && ChatPatches.on()) {
			ci.cancel();
			return;
		}
		friendsPunish$lines.clear();
		friendsPunish$texts.clear();
		friendsPunish$plan = null;
		try {
			ChatCompact.reset();
		} catch (Throwable ignored) {}
	}

	/**
	 * F3+D стирает чат совсем: вместе с чатом на экране стирается и сохранённый
	 * на диске. Вызывается в самом конце очистки — после того, как игра дописала
	 * в чат задержанные сообщения и стёрла их вместе с остальными.
	 */
	@Inject(method = "clearMessages", at = @At("TAIL"))
	private void friendsPunish$forgetSaved(boolean onDisconnect, CallbackInfo ci) {
		// Функции выключены — сохранённый чат не трогаем (см. ChatStore).
		if (onDisconnect || !ChatPatches.on()) return;
		try {
			ChatStore.clear();
		} catch (Throwable ignored) {}
	}

	/** Сменились размер или масштаб чата — строки надо нарезать заново. */
	@Inject(method = "rescaleChat", at = @At("HEAD"))
	private void friendsPunish$dropLines(CallbackInfo ci) {
		friendsPunish$lines.clear();
	}

	// ------------------------------------------------------- новые сообщения

	/** Идёт поиск, а новое сообщение под него не подходит — на экран не выводим. */
	@Inject(method = "addMessageToDisplayQueue", at = @At("HEAD"), cancellable = true)
	private void friendsPunish$hideWhileSearching(GuiMessage message, CallbackInfo ci) {
		try {
			if (ChatPatches.on() && ChatSearch.isActive() && !ChatSearch.matches(message)) ci.cancel();
		} catch (Throwable ignored) {}
	}

	/** Запоминаем строки нового сообщения; при поиске подсвечиваем в них совпадение. */
	@Inject(method = "addMessageToDisplayQueue", at = @At("RETURN"))
	private void friendsPunish$rememberLines(GuiMessage message, CallbackInfo ci) {
		// Запас строк нужен только длинной истории и поиску.
		if (!ChatPatches.on()) return;
		try {
			friendsPunish$checkWidth();
			int size = trimmedMessages.size();
			int k = 0;
			while (k < size && trimmedMessages.get(k).parent() == message) k++;
			if (k == 0) return;
			GuiMessage.Line[] lines = new GuiMessage.Line[k];
			for (int i = 0; i < k; i++) lines[i] = trimmedMessages.get(i);
			friendsPunish$lines.put(message, lines);
			if (!ChatSearch.isActive()) return;
			for (int i = 0; i < k; i++) {
				GuiMessage.Line shown = ChatSearch.highlight(lines[i]);
				if (shown != lines[i]) trimmedMessages.set(i, shown);
			}
		} catch (Throwable ignored) {}
	}

	// ------------------------------------------------------ пересборка чата

	/**
	 * Пересборка экранных строк: после поиска, смены настроек чата, гашения
	 * подсветки. Строки берутся готовые, поэтому даже полный чат собирается
	 * мгновенно. Место, до которого чат был пролистан, сохраняется.
	 */
	@Inject(method = "refreshTrimmedMessages", at = @At("HEAD"), cancellable = true)
	private void friendsPunish$fastRefresh(CallbackInfo ci) {
		// Функции выключены — чат собирает сама игра.
		if (!ChatPatches.on()) return;
		try {
			friendsPunish$rebuild();
			ci.cancel();
		} catch (Throwable ignored) {
			// Что-то пошло не так — пусть чат соберёт сама игра.
		}
	}

	@Unique
	private void friendsPunish$rebuild() {
		int width = friendsPunish$checkWidth();
		boolean searching = ChatSearch.isActive();
		if (!searching && !friendsPunish$texts.isEmpty()) friendsPunish$texts.clear();

		// Запоминаем, на каком сообщении стоит низ экрана, чтобы вернуться туда же.
		int oldPos = chatScrollbarPos;
		GuiMessage anchor = null;
		int anchorShift = 0;
		if (oldPos > 0 && oldPos < trimmedMessages.size()) {
			anchor = trimmedMessages.get(oldPos).parent();
			int j = oldPos;
			while (j > 0 && trimmedMessages.get(j - 1).parent() == anchor) j--;
			anchorShift = oldPos - j;
		}

		int n = allMessages.size();
		// В запасе остались строки давно ушедших сообщений — выбрасываем их.
		boolean prune = friendsPunish$lines.size() > n + 256;
		IdentityHashMap<GuiMessage, GuiMessage.Line[]> kept = prune ? new IdentityHashMap<>(n + 16) : null;

		ArrayList<GuiMessage.Line> out = new ArrayList<>(n + (n >> 2) + 16);
		for (int i = 0; i < n; i++) {
			GuiMessage message = allMessages.get(i);
			if (message == null) continue;
			GuiMessage.Line[] lines = friendsPunish$lines.get(message);
			if (kept != null && lines != null) kept.put(message, lines);
			if (!visibleMessageFilter.test(message)) continue;
			if (searching) {
				String text = friendsPunish$texts.get(message);
				if (text == null) {
					text = ChatSearch.textOf(message);
					friendsPunish$texts.put(message, text);
				}
				if (!ChatSearch.matchesText(text)) continue;
			}
			if (lines == null) {
				lines = friendsPunish$split(message, width);
				friendsPunish$lines.put(message, lines);
				if (kept != null) kept.put(message, lines);
			}
			if (searching) {
				for (GuiMessage.Line line : lines) out.add(ChatSearch.highlight(line));
			} else {
				Collections.addAll(out, lines);
			}
		}
		if (kept != null) friendsPunish$lines = kept;

		trimmedMessages.clear();
		trimmedMessages.addAll(out);

		if (oldPos > 0) {
			int pos = oldPos;
			if (anchor != null) {
				int size = trimmedMessages.size();
				for (int i = 0; i < size; i++) {
					if (trimmedMessages.get(i).parent() == anchor) {
						pos = i + anchorShift;
						break;
					}
				}
			}
			chatScrollbarPos = pos;
			scrollChat(0);
		}
	}

	/**
	 * «Функции ChatPatches» включили или выключили в настройках — перестраиваем чат под новый режим.
	 * Выключили: остаются 100 последних сообщений, как в обычной игре, дальше чат ведёт сама игра.
	 * Включили: чат начинает копиться с этого момента.
	 */
	@Override
	public void friendsPunish$modeChanged() {
		friendsPunish$lines.clear();
		friendsPunish$texts.clear();
		friendsPunish$plan = null;
		try {
			ChatCompact.reset();
		} catch (Throwable ignored) {}
		if (!ChatPatches.on()) {
			while (allMessages.size() > ChatPatches.VANILLA_MESSAGES) allMessages.removeLast();
		}
		this.refreshTrimmedMessages();
		this.resetChatScroll();
	}

	/**
	 * Пересборка строк без сдвига экрана. С включёнными функциями своя пересборка и так возвращает
	 * экран на то же сообщение. С выключенными чат собирает сама игра, а она при этом сбрасывает
	 * прокрутку в самый низ — возвращаем её на место: сообщения те же, строк столько же.
	 */
	@Override
	public void friendsPunish$refreshInPlace() {
		if (ChatPatches.on()) {
			this.refreshTrimmedMessages();
			return;
		}
		int pos = chatScrollbarPos;
		this.refreshTrimmedMessages();
		if (pos > 0) {
			chatScrollbarPos = pos;
			this.scrollChat(0);
		}
	}

	/** Ширина строки чата — та же формула, что у самой игры. */
	@Unique
	private int friendsPunish$checkWidth() {
		int width = Mth.floor((double) this.getWidth() / this.getScale());
		if (width != friendsPunish$cacheWidth) {
			friendsPunish$lines.clear();
			friendsPunish$cacheWidth = width;
		}
		return width;
	}

	// ------------------------------------------------- сообщение под курсором

	/**
	 * Какое сообщение нарисовано под курсором. Расчёт тот же, что у самой игры,
	 * когда она рисует чат: низ чата на 40 выше низа экрана, строки идут вверх.
	 */
	@Override
	public GuiMessage friendsPunish$messageAt(double mouseX, double mouseY, int screenHeight) {
		try {
			double scale = this.getScale();
			if (scale <= 0) return null;
			int lineHeight = this.getLineHeight();
			if (lineHeight <= 0) return null;
			int maxWidth = Mth.ceil((float) this.getWidth() / (float) scale);
			int bottom = Mth.floor((float) (screenHeight - 40) / (float) scale);
			double x = mouseX / scale - 4.0;
			double y = mouseY / scale;
			if (x < -4.0 || x > maxWidth + 8.0 || y >= bottom) return null;
			int row = (int) ((bottom - y) / lineHeight);
			if (row < 0 || row >= this.getLinesPerPage()) return null;
			int index = chatScrollbarPos + row;
			if (index < 0 || index >= trimmedMessages.size()) return null;
			return trimmedMessages.get(index).parent();
		} catch (Throwable ignored) {
			return null;
		}
	}

	/** Нарезать сообщение на строки. Порядок как в чате: нижняя строка первой. */
	@Unique
	private GuiMessage.Line[] friendsPunish$split(GuiMessage message, int width) {
		List<FormattedCharSequence> parts = message.splitLines(this.minecraft.font, width);
		int k = parts.size();
		GuiMessage.Line[] lines = new GuiMessage.Line[k];
		for (int j = 0; j < k; j++) {
			lines[k - 1 - j] = new GuiMessage.Line(message, parts.get(j), j == k - 1);
		}
		return lines;
	}
}
