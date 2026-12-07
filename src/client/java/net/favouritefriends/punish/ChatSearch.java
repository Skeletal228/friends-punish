package net.favouritefriends.punish;

import net.favouritefriends.punish.mixin.ChatComponentAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/**
 * Поиск по чату и размер истории.
 *
 * Пока в поле поиска что-то набрано, в чате видны только сообщения с этим
 * текстом (регистр не важен), а само совпадение подсвечено жёлтым и
 * подчёркнуто. Сами сообщения никуда не деваются: стоит очистить поле или
 * закрыть чат — и весь чат снова на месте.
 */
public final class ChatSearch {

	/** Сколько последних сообщений хранит чат. В обычной игре — всего 100. */
	public static final int MAX_MESSAGES = 16384;

	/** Цвет найденного текста. */
	private static final int HIT_COLOR = 0xFFFF55;

	/** Запрос как его набрали. */
	private static String query = "";
	/** Запрос в нижнем регистре — по нему идёт сравнение. */
	private static String folded = "";
	private static int[] foldedPoints = new int[0];

	private ChatSearch() {}

	public static String get() {
		return query;
	}

	/** Идёт ли сейчас поиск. Запрос из одних пробелов поиском не считается. */
	public static boolean isActive() {
		return foldedPoints.length > 0;
	}

	/** Запомнить запрос, чат не перестраивать. */
	public static void set(String q) {
		query = q == null ? "" : q;
		String f = fold(query);
		if (f.isBlank()) f = "";
		folded = f;
		foldedPoints = f.codePoints().toArray();
	}

	/** Новый запрос из поля поиска: перестроить чат и показать самые свежие совпадения. */
	public static void apply(String q) {
		String v = q == null ? "" : q;
		if (v.equals(query)) return;
		set(v);
		ChatComponent chat = ChatBridge.chat();
		if (chat == null) return;
		try {
			((ChatComponentAccessor) chat).friendsPunish$refreshTrimmedMessages();
		} catch (Throwable ignored) {}
		try {
			chat.resetChatScroll();
		} catch (Throwable ignored) {}
	}

	/** Страховка: чат закрыт, а запрос остался — сбрасываем, чтобы сообщения не прятались. */
	public static void tick(Minecraft client) {
		if (query.isEmpty() || client == null || client.gui == null) return;
		if (!(client.gui.screen() instanceof ChatScreen)) apply("");
	}

	/** Нижний регистр посимвольно: длина строки не меняется, позиции совпадают. */
	public static String fold(String s) {
		if (s == null || s.isEmpty()) return "";
		StringBuilder sb = new StringBuilder(s.length());
		for (int i = 0; i < s.length(); ) {
			int cp = s.codePointAt(i);
			i += Character.charCount(cp);
			sb.appendCodePoint(Character.toLowerCase(cp));
		}
		return sb.toString();
	}

	/** Текст сообщения для поиска: без цветовых кодов и в нижнем регистре. */
	public static String textOf(GuiMessage message) {
		if (message == null || message.content() == null) return "";
		String raw = message.content().getString();
		if (raw == null) return "";
		String clean = ChatFormatting.stripFormatting(raw);
		return fold(clean == null ? raw : clean);
	}

	/** Подходит ли уже подготовленный текст (см. textOf) под запрос. */
	public static boolean matchesText(String text) {
		return !isActive() || (text != null && text.contains(folded));
	}

	public static boolean matches(GuiMessage message) {
		return !isActive() || textOf(message).contains(folded);
	}

	/** Строка чата с подсвеченным совпадением. Нет совпадения — та же самая строка. */
	public static GuiMessage.Line highlight(GuiMessage.Line line) {
		if (line == null) return null;
		FormattedCharSequence shown = highlight(line.content());
		return shown == line.content() ? line : new GuiMessage.Line(line.parent(), shown, line.endOfEntry());
	}

	public static FormattedCharSequence highlight(FormattedCharSequence original) {
		final int[] q = foldedPoints;
		if (q.length == 0 || original == null) return original;

		// Собираем символы строки в нижнем регистре.
		final int[][] buf = {new int[64]};
		final int[] count = {0};
		original.accept((index, style, codePoint) -> {
			if (count[0] == buf[0].length) buf[0] = java.util.Arrays.copyOf(buf[0], buf[0].length * 2);
			buf[0][count[0]++] = Character.toLowerCase(codePoint);
			return true;
		});
		final int n = count[0];
		if (n < q.length) return original;

		// Отмечаем все места, где встречается запрос.
		final int[] text = buf[0];
		final boolean[] hit = new boolean[n];
		boolean any = false;
		for (int i = 0; i + q.length <= n; i++) {
			boolean same = true;
			for (int j = 0; j < q.length; j++) {
				if (text[i + j] != q[j]) {
					same = false;
					break;
				}
			}
			if (!same) continue;
			for (int j = 0; j < q.length; j++) hit[i + j] = true;
			any = true;
		}
		if (!any) return original;

		return sink -> {
			final int[] at = {0};
			return original.accept((index, style, codePoint) -> {
				int i = at[0]++;
				Style shown = i < n && hit[i] ? style.withColor(HIT_COLOR).withUnderlined(true) : style;
				return sink.accept(index, shown, codePoint);
			});
		};
	}
}
