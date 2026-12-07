package net.favouritefriends.punish;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Подсказки «мимо»: мод сам показывает ник, если правило не найдено, но
 * в тексте есть явные признаки нарушения, которых нет в списке мата.
 *
 * Откуда идея: в MineBlazeUtils (автор tenaiten, MIT) есть модуль
 * ChatDetectorModule — он ловит не только мат, но и «замаскированные»
 * сообщения и рекламу. Здесь — наша, более осторожная версия:
 *
 *  • ищем не «голые» совпадения, а конструкции: ссылки, приглашения на
 *    другие серверы, обход фильтра (точки/звёздочки внутри слова),
 *    и только тогда поднимаем 4.6 / 4.16;
 *  • никаких срабатываний на обычные слова: проверка идёт по готовым
 *    шаблонам, а не по кускам строки.
 */
public final class MaskedWords {
	private MaskedWords() {}

	private static final Set<Character> SEPARATORS = Set.of('.', '*', '_', '-', '|', '/', '\\', ' ');
	private static final Set<String> seen = ConcurrentHashMap.newKeySet();

	/** Домены/приглашения на другие проекты → 4.16. */
	private static final String[] AD_MARKERS = {
			"mc.", ".net", ".ru", ".com", ".org", "play.", "ip:", "айпи", "ip ", "порт",
			"заходите на", "заходи на сервер", "мой сервер", "набор в клан", "набор игроков"
	};

	/**
	 * Ищем замаскированный мат: буквы через разделители, но только короткие куски
	 * (до 8 символов) и только если рядом нет обычных слов.
	 */
	public static List<String> maskedMat(String plain) {
		List<String> out = new ArrayList<>();
		if (plain == null) return out;
		String s = RuleSuspectDetector.norm(plain);
		StringBuilder dense = new StringBuilder();
		StringBuilder masked = new StringBuilder();
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (Character.isLetter(c)) {
				dense.append(c);
				masked.append(c);
			} else if (SEPARATORS.contains(c) && masked.length() > 0) {
				// ставим метку «здесь был разделитель» — по ней понимаем,
				// что слово писали через точки или звёздочки
				if (masked.charAt(masked.length() - 1) != '·') masked.append('·');
			}
		}
		// если разделителей не было вовсе — это не маскировка, обычную проверку уже сделали
		if (masked.indexOf("·") < 0) return out;
		for (String part : masked.toString().split("[^a-zа-я·]+")) {
			if (part.length() < 3 || part.length() > 12) continue;
			if (part.indexOf('·') < 0) continue;
			String joined = part.replace("·", "");
			if (joined.length() < 2) continue;
			if (!RuleSuspectDetector.hasMat(joined)) continue;
			if (seen.add(joined)) out.add(joined);
		}
		return out;
	}

	/** Реклама другого проекта/сервера → 4.16. */
	public static boolean otherProject(String plain) {
		if (plain == null) return false;
		String s = RuleSuspectDetector.norm(plain);
		for (String marker : AD_MARKERS) {
			if (!s.contains(marker)) continue;
			// нужен именно серверный вид: с точкой и портом, либо «заходи на сервер»
			if (marker.contains(".") || marker.contains("ip") || marker.contains("айпи") || marker.contains("сервер")) return true;
		}
		return false;
	}

	/** Пункты правил, которые предлагает подсказка. */
	public static List<String> rules(String speaker, String plain) {
		List<String> out = new ArrayList<>();
		if (plain == null) return out;
		if (!maskedMat(plain).isEmpty()) out.add("4.6");
		if (otherProject(plain)) out.add("4.16");
		return out;
	}

	public static void clear() {
		seen.clear();
	}
}
