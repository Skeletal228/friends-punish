package net.favouritefriends.punish;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Строка лога чата: что в неё попадает, кроме самого текста сообщения.
 *
 * 1. Оригинальный ник. У игрока может быть свой ник («~~Elya»), и в чате виден
 *    только он. Кнопка мода в чате при этом открывает настоящий аккаунт. В лог
 *    пишется тот же настоящий ник — в скобках сразу после видимого:
 *      [G] [Блейз] ~~Elya (ElyaReal) → нужен блейз
 *    По нему строку можно найти поиском. Если настоящий ник и так виден в строке
 *    (обычный чат без своего ника, личные сообщения), строка остаётся как есть.
 *
 * 2. Кнопок мода в логах нет. В чате перед сообщением стоят [По попе], [Пощадить],
 *    [Раненный] и другие — в лог идёт только то, что прислал сервер. Если такая
 *    подпись всё же оказалась в начале строки, она убирается и при записи, и при показе.
 */
public final class LogLine {
	private LogLine() {}

	/** Личное сообщение, которое видит персонал: «| [SS] | [кто -> кому] текст». После «кто» может стоять оригинал в скобках. */
	private static final Pattern SPY = Pattern.compile(
			"\\[SS]\\s*\\|\\s*\\[\\s*([^\\s\\]]{1,24})(?:\\s*\\(([A-Za-z0-9_]{3,16})\\))?\\s*-+>");
	/** Стрелка между ником и текстом в обычном чате. */
	private static final Pattern ARROW = Pattern.compile("[→➜➔➡»⇒]");
	/** Так выглядит ник аккаунта. */
	private static final Pattern ACCOUNT = Pattern.compile("[A-Za-z0-9_]{3,16}");
	/** Коды цвета в подписи кнопки: «&c», «§l», «&#FF5555». */
	private static final Pattern COLOR = Pattern.compile("&#[0-9A-Fa-f]{6}|[§&][0-9A-FK-ORa-fk-orx]");
	private static final Pattern CHAT_TIMESTAMP = Pattern.compile("^\\s*\\[\\d{1,2}:\\d{2}(?::\\d{2})?]\\s*");

	/** Подписи оставшихся кнопок мода — для строк, записанных с другими настройками. */
	private static final String[] USUAL_BUTTONS = {"[По попе]", "[Пощадить]", "[Раненый]", "[Раненный]", "[Зовут]"};
	/** Подписи из настроек, по которым собран список buttons (чтобы не собирать его на каждой строке). */
	private static String[] buttonsFrom = new String[0];
	private static String[] buttons = USUAL_BUTTONS;

	/**
	 * Строка для записи в лог: если у автора свой ник, а мод знает настоящий
	 * (тот, на который в чате нажимается кнопка), настоящий дописывается в скобках.
	 *
	 * @param original ник, который открывает кнопка мода в этой строке чата; null — кнопки нет
	 */
	public static String withOriginal(String text, String original) {
		if (text == null || original == null || text.startsWith("[→]")) return text;
		String orig = original.trim();
		if (!ACCOUNT.matcher(orig).matches()) return text;
		// Настоящий ник уже виден в строке — дописывать нечего.
		if (hasToken(text, orig)) return text;
		Matcher spy = SPY.matcher(text);
		if (spy.find()) {
			if (spy.group(2) != null) return text;
			int at = spy.end(1);
			return text.substring(0, at) + " (" + orig + ")" + text.substring(at);
		}
		Matcher arrow = ARROW.matcher(text);
		if (arrow.find()) {
			int end = arrow.start();
			while (end > 0 && Character.isWhitespace(text.charAt(end - 1))) end--;
			if (end == 0) return text;
			return text.substring(0, end) + " (" + orig + ")" + text.substring(end);
		}
		return text;
	}

	/**
	 * Строка лога без подписей кнопок мода в начале:
	 * «[По попе][Пощадить][Раненный] - Vasya замучен…» → «- Vasya замучен…».
	 *
	 * Убираются только подписи в квадратных скобках и только в самом начале строки —
	 * там их ставит мод. Те же слова в тексте сообщения остаются.
	 */
	public static String withoutButtons(String text) {
		if (text == null || text.isEmpty() || text.charAt(0) != '[') return text;
		String[] known = buttons();
		int n = text.length();
		int at = 0;
		while (at < n) {
			int next = -1;
			for (String label : known) {
				if (text.startsWith(label, at)) {
					next = at + label.length();
					break;
				}
			}
			if (next < 0) break;
			at = next;
			while (at < n && text.charAt(at) == ' ') at++;
		}
		// Кроме подписей в строке ничего нет — оставляем как есть, пустых строк в логе не бывает.
		return at == 0 || at >= n ? text : text.substring(at);
	}

	/** Подписи кнопок мода: из настроек и обычные. Список пересобирается, только когда подписи в настройках поменяли. */
	private static String[] buttons() {
		PunishConfig cfg = PunishClient.CONFIG;
		if (cfg == null) return USUAL_BUTTONS;
		String[] from = {cfg.prefixPunish, cfg.prefixPardon, cfg.prefixVictim, cfg.prefixRealname};
		String[] was = buttonsFrom;
		boolean same = was.length == from.length;
		for (int i = 0; same && i < from.length; i++) same = java.util.Objects.equals(was[i], from[i]);
		if (same) return buttons;
		List<String> out = new ArrayList<>();
		for (String raw : from) {
			if (raw == null) continue;
			String label = COLOR.matcher(raw).replaceAll("").trim();
			// Только подписи в скобках: обычное слово в начале строки может быть частью сообщения.
			if (label.length() >= 3 && label.startsWith("[") && label.endsWith("]") && !out.contains(label)) out.add(label);
		}
		for (String label : USUAL_BUTTONS) if (!out.contains(label)) out.add(label);
		String[] ready = out.toArray(new String[0]);
		buttons = ready;
		buttonsFrom = from;
		return ready;
	}

	/**
	 * Проверяет ник только в части автора до разделителя сообщения.
	 * Совпадение в тексте реплики не превращает чужую реплику в историю этого игрока.
	 */
	public static boolean isFromPlayer(String text, String nick) {
		if (text == null || nick == null || nick.isBlank()) return false;
		// Серверный таймкод может быть частью исходной строки; не принимаем его двоеточия за разделитель автора.
		text = CHAT_TIMESTAMP.matcher(text).replaceFirst("");
		int end = text.length();
		for (String separator : new String[]{"→", "➜", "➔", "➡", "⇒", "->", "»", ":"}) {
			int at = text.indexOf(separator);
			if (at >= 0 && at < end) end = at;
		}
		if (end == text.length()) return false;
		return hasToken(text.substring(0, end), nick);
	}

	/** Есть ли в строке такой ник отдельным словом (регистр не важен). */
	private static boolean hasToken(String text, String nick) {
		return Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(nick) + "(?![A-Za-z0-9_])",
				Pattern.CASE_INSENSITIVE).matcher(text).find();
	}
}
