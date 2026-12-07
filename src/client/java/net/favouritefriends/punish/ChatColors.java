package net.favouritefriends.punish;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.util.Locale;

/**
 * Цвета чата (как в ChatPatches): ник игрока и время [ЧЧ:ММ:СС].
 *
 * Работает только когда в настройках включена соответствующая галочка.
 * Ничего не ломает: копирование, кнопки и клики остаются на месте,
 * меняется только цвет. Команды, системные строки и ответы сервера
 * не перекрашиваются.
 */
public final class ChatColors {
	private ChatColors() {}

	/** Перекрасить время в начале строки, если включено. */
	public static Component time(Component message) {
		PunishConfig cfg = PunishClient.CONFIG;
		if (cfg == null || !cfg.chatColorTime || message == null) return message;
		Integer rgb = parseHex(cfg.chatColorTimeHex);
		if (rgb == null) return message;
		String plain = message.getString();
		// Время ChatPatches: «[18:41:39] » или «|18:41| ».
		int open = plain.indexOf('[');
		int close = plain.indexOf(']');
		if (open != 0 || close < 4 || close > 12) return message;
		String inside = plain.substring(1, close);
		if (!inside.matches("\\d{1,2}:\\d{2}(:\\d{2})?")) return message;
		// Простейший путь: заменяем цвет у первых символов.
		return new Painter(message, rgb, 0, close + 1).result();
	}

	private static Integer parseHex(String hex) {
		if (hex == null) return null;
		String h = hex.trim();
		if (h.startsWith("#")) h = h.substring(1);
		if (h.length() != 6) return null;
		try {
			return Integer.parseInt(h, 16);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** Перекраска уже готовой строки (см. PunishChat.paintNick в decorate). */
	static Component paintRange(Component message, int rgb, int start, int end) {
		return new Painter(message, rgb, start, end).result();
	}

	/**
	 * Копирует компонент, меняя цвет у символов в диапазоне [start; end)
	 * по уже собранному plain-тексту.
	 */
	private static final class Painter {
		private final Component src;
		private final int rgb;
		private final int start;
		private final int end;
		private final MutableComponent out = Component.empty();
		private int pos = 0;
		private boolean done = false;

		Painter(Component src, int rgb, int start, int end) {
			this.src = src;
			this.rgb = rgb;
			this.start = start;
			this.end = end;
		}

		Component result() {
			src.visit((style, text) -> {
				int len = text.length();
				int from = Math.max(start, pos);
				int to = Math.min(end, pos + len);
				if (from < to) {
					int a = from - pos;
					int b = to - pos;
					if (a > 0) out.append(Component.literal(text.substring(0, a)).withStyle(style));
					Style col = style.withColor(TextColor.fromRgb(rgb));
					out.append(Component.literal(text.substring(a, b)).withStyle(col));
					if (b < len) out.append(Component.literal(text.substring(b)).withStyle(style));
					done = true;
				} else {
					out.append(Component.literal(text).withStyle(style));
				}
				pos += len;
				return java.util.Optional.empty();
			}, Style.EMPTY);
			return done ? out : src;
		}
	}

	static String lower(String s) {
		return s == null ? "" : s.toLowerCase(Locale.ROOT);
	}
}
