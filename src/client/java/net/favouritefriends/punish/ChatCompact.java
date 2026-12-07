package net.favouritefriends.punish;

import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Одинаковые сообщения подряд превращаются в одно со счётчиком: «текст (x5)».
 *
 * Сравнивается только с самым последним сообщением чата, поэтому порядок
 * сообщений не меняется: строка просто остаётся одна, а число рядом растёт.
 * В логах (клавиша H) при этом остаётся каждое сообщение со своим временем.
 *
 * Пустые строки тоже склеиваются в одну, но без счётчика: сервер, который
 * «очищает чат» сотней пустых строк, больше не оставляет дыру в истории.
 *
 * Всё состояние — в игровом потоке.
 */
public final class ChatCompact {
	private ChatCompact() {}

	private static final DateTimeFormatter HMS = DateTimeFormatter.ofPattern("HH:mm:ss");
	/** Так выглядит наш счётчик в конце строки. */
	private static final Pattern PIECE = Pattern.compile(" \\(x\\d+\\)");
	private static final Pattern PIECE_AT_END = Pattern.compile(" \\(x\\d+\\)$");
	private static final int GRAY = 0xAAAAAA;

	/** Последнее сообщение чата, с которым сравнивается следующее. */
	private static GuiMessage last;
	private static String lastKey;
	private static int lastCount;
	/** Когда такое сообщение пришло в первый раз. */
	private static long lastFirst;
	/** Время, под которым последнее сообщение записано в сохранённый чат (0 — не записано). */
	private static long lastSaved;
	/** Отслеживает переключение тумблера, чтобы старый счётчик не продолжался после выключения. */
	private static Boolean previousEnabled;

	/**
	 * Что делать с новым сообщением.
	 *
	 * @param key     текст для сравнения со следующим сообщением
	 * @param count   сколько раз подряд оно уже пришло (вместе с этим)
	 * @param first   когда пришло в первый раз
	 * @param replace прошлое такое же сообщение, которое надо убрать из чата (null — убирать нечего)
	 * @param replaceSaved время, под которым прошлое сообщение записано в сохранённый чат
	 */
	public record Plan(String key, int count, long first, GuiMessage replace, long replaceSaved) {
		public boolean blank() {
			return key.isBlank();
		}
	}

	/** Независимый переключатель компактирования в owo-config. */
	public static boolean enabled() {
		boolean current;
		try {
			current = PunishClient.OWO_CONFIG != null && PunishClient.OWO_CONFIG.chatStackerEnabled();
		} catch (Throwable ignored) {
			current = false;
		}
		if (previousEnabled == null || previousEnabled != current) {
			reset();
			previousEnabled = current;
		}
		return current;
	}

	/** Решить, новое это сообщение или повтор последнего. Чат при этом не меняется. */
	public static Plan plan(List<GuiMessage> all, Component original, long now) {
		String key = original == null ? "" : original.getString();
		if (enabled() && last != null && key.equals(lastKey) && !all.isEmpty() && all.get(0) == last) {
			return new Plan(key, lastCount + 1, lastFirst, last, lastSaved);
		}
		return new Plan(key, 1, now, null, 0L);
	}

	/** Сообщение добавлено в чат — следующее будет сравниваться с ним. */
	public static void commit(GuiMessage added, Plan plan, long saved) {
		last = added;
		lastKey = plan.key();
		lastCount = plan.count();
		lastFirst = plan.first();
		lastSaved = saved;
	}

	/** Сообщение в чате заменили другим объектом (например, сняли красную подсветку) — счёт продолжается. */
	public static void replaced(GuiMessage old, GuiMessage now) {
		if (old != null && old == last) last = now;
	}

	/** Чат очищен — сравнивать больше не с чем. */
	public static void reset() {
		last = null;
		lastKey = null;
		lastCount = 0;
		lastFirst = 0L;
		lastSaved = 0L;
	}

	/** Кусок « (x5)» для конца строки. При наведении — когда сообщение пришло в первый раз. */
	public static MutableComponent piece(int count, long first) {
		LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(first), ZoneId.systemDefault());
		Style style = Style.EMPTY
				.withColor(TextColor.fromRgb(GRAY))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal(
						"Одинаковых сообщений подряд: " + count + "\nПервое — в " + HMS.format(t))));
		return Component.literal(" (x" + count + ")").withStyle(style);
	}

	/** Это наш счётчик? (по тексту: « (x5)») */
	public static boolean isPiece(String text) {
		return text != null && text.length() >= 5 && PIECE.matcher(text).matches();
	}

	/** Текст строки чата без того, что дописал сам мод: времени в начале и счётчика в конце. */
	public static String withoutExtras(String text) {
		if (text == null) return "";
		String s = text;
		if (s.length() >= 11 && ChatTime.isPiece(s.substring(0, 11))) s = s.substring(11);
		java.util.regex.Matcher m = PIECE_AT_END.matcher(s);
		if (m.find()) s = s.substring(0, m.start());
		return s;
	}

	/**
	 * То же сообщение с другим содержимым: время в начале и счётчик в конце
	 * остаются от прежней строки, середина заменяется.
	 */
	public static Component rewrap(Component line, Component inner) {
		if (line == null || inner == null) return inner;
		try {
			List<Component> parts = line.getSiblings();
			if (parts.isEmpty() || !line.getContents().equals(Component.empty().getContents())) return inner;
			Component first = parts.get(0);
			Component tail = parts.get(parts.size() - 1);
			boolean time = ChatTime.isPiece(first.getString());
			boolean counter = parts.size() > 1 && isPiece(tail.getString());
			if (!time && !counter) return inner;
			MutableComponent out = Component.empty();
			if (time) out.append(first);
			out.append(inner);
			if (counter) out.append(tail);
			return out;
		} catch (Throwable e) {
			return inner;
		}
	}

	/**
	 * Строка чата целиком: время, само сообщение и счётчик повторов.
	 * Пустая строка остаётся пустой — без времени и без счётчика.
	 */
	public static Component line(Component original, Plan plan, long now) {
		if (original == null || plan == null || plan.blank()) return original;
		boolean time = ChatTime.enabled() && !ChatTime.startsWithTime(plan.key());
		boolean counter = plan.count() > 1;
		if (!time && !counter) return original;
		MutableComponent out = Component.empty();
		if (time) out.append(ChatTime.piece(now));
		out.append(original);
		if (counter) out.append(piece(plan.count(), plan.first()));
		return out;
	}
}
