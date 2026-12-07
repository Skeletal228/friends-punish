package net.favouritefriends.punish;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

/**
 * Время перед каждым сообщением чата: «[18:41:39] текст» — как в ChatPatches.
 *
 * Цвет берётся из настройки «Цвет времени», если она включена, иначе серый.
 * При наведении на время показываются дата и время целиком.
 */
public final class ChatTime {
	private ChatTime() {}

	private static final DateTimeFormatter HMS = DateTimeFormatter.ofPattern("HH:mm:ss");
	private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss");
	/** Так выглядит наше время в начале строки. */
	private static final Pattern PIECE = Pattern.compile("\\[\\d{2}:\\d{2}:\\d{2}] ");
	private static final int GRAY = 0xAAAAAA;

	/** Включено ли время в чате (галочка в настройках; работает вместе с «Функциями ChatPatches»). */
	public static boolean enabled() {
		PunishConfig cfg = PunishClient.CONFIG;
		return ChatPatches.on() && cfg.chatTime;
	}

	/** Кусок «[ЧЧ:ММ:СС] » для начала строки. */
	public static MutableComponent piece(long millis) {
		LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault());
		Style style = Style.EMPTY
				.withColor(TextColor.fromRgb(color()))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal(FULL.format(t))));
		return Component.literal("[" + HMS.format(t) + "] ").withStyle(style);
	}

	/** Это наш кусок со временем? (по тексту: «[12:34:56] ») */
	public static boolean isPiece(String text) {
		return text != null && text.length() == 11 && PIECE.matcher(text).matches();
	}

	/** Время в начале строки в любом привычном виде: «[18:41:39]», «[18:41]», «18:41:39 ». */
	private static final Pattern ANY_TIME = Pattern.compile("^\\[?\\d{1,2}:\\d{2}(:\\d{2})?]?\\s");

	/**
	 * Строка уже начинается со времени? Тогда своё не дописываем: время мог
	 * поставить сам сервер, или сообщение уже прошло через мод.
	 */
	public static boolean startsWithTime(String text) {
		return text != null && text.length() >= 6 && ANY_TIME.matcher(text).find();
	}

	private static int color() {
		PunishConfig cfg = PunishClient.CONFIG;
		if (cfg == null || !cfg.chatColorTime || cfg.chatColorTimeHex == null) return GRAY;
		String h = cfg.chatColorTimeHex.trim();
		if (h.startsWith("#")) h = h.substring(1);
		if (h.length() != 6) return GRAY;
		try {
			return Integer.parseInt(h, 16);
		} catch (NumberFormatException e) {
			return GRAY;
		}
	}
}
