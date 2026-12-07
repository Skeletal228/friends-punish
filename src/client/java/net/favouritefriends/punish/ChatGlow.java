package net.favouritefriends.punish;

import net.minecraft.ChatFormatting;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.List;

/**
 * Красная подсветка нарушения прямо в чате — так же заметно, как раньше
 * краснел весь экран, но без заливки экрана.
 *
 * Строка оборачивается в две красные полосы сверху и снизу, текст становится
 * красным и жирным, перед ним появляется маркер ▶.
 * Кнопки [4.x] при этом остаются рабочими: перекраска сохраняет клики.
 */
public final class ChatGlow {
	private ChatGlow() {}

	/** Включена ли подсветка (галочка «Красная подсветка нарушения в чате»). */
	public static boolean enabled() {
		PunishConfig cfg = PunishClient.CONFIG;
		return cfg != null && cfg.alertFlash;
	}

	/** Перекрасить сообщение в красный. Если что-то пойдёт не так — вернём как было. */
	public static Component red(Component src) {
		if (src == null || !enabled()) return src;
		try {
			List<Component> parts = src.toFlatList();
			if (parts == null || parts.isEmpty()) return src;

			MutableComponent out = Component.empty();
			for (Component p : parts) {
				if (p == null) continue;
				String text = p.getString();
				if (text == null || text.isEmpty()) continue;
				Style st = p.getStyle();
				Style red = st.withColor(ChatFormatting.RED).withBold(true);
				out.append(Component.literal(text).setStyle(red));
			}
			if (out.getString().isEmpty()) return src;
			return out;
		} catch (Throwable e) {
			return src;
		}
	}

	/** Маркер перед строкой нарушения. */
	public static Component marker() {
		return Component.literal("\u25B6 ").setStyle(Style.EMPTY
				.withColor(ChatFormatting.DARK_RED).withBold(true));
	}
}
