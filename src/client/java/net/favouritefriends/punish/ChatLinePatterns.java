package net.favouritefriends.punish;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Чистые парсеры форматов системного чата. Не зависят от Minecraft API,
 * поэтому их можно проверять отдельно обычным javac.
 */
public final class ChatLinePatterns {
    private ChatLinePatterns() {}

    private static final String NICK = "[A-Za-z0-9_]{3,16}";
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;
    private static final Pattern META = Pattern.compile("^\\s*\\[\\d{1,2}:\\d{2}(?::\\d{2})?]\\s*");
    private static final Pattern COLOR_CODES = Pattern.compile("(?i)§[0-9A-FK-OR]");
    private static final Pattern LEADING_PIPE = Pattern.compile("^\\s*\\|\\s*");
    private static final Pattern PROMO = Pattern.compile(
            "^\\s*[•*]?\\s*Игрок\\s+(" + NICK + ")\\s+пыта(?:е|и)тся\\s+пиариться\\s*:", FLAGS);
    private static final Pattern CUSTOM_JOIN = Pattern.compile(
            "^\\s*[•*]?\\s*Игрок\\s+\\[([^]\\r\\n]{1,80})]\\s*(" + NICK + ")\\s+(.+)$", FLAGS);
    private static final Pattern STANDARD_JOIN = Pattern.compile(
            "^\\s*[•*]?\\s*Игрок(?:а|у|ом)?\\s+(?:\\[([^]\\r\\n]{1,80})]\\s*)?(" + NICK
                    + ")\\s+(.+)$", FLAGS);
    private static final Pattern JOIN_WORD = Pattern.compile(
            "(?:заш[её]л|зашла|зашло|вступил|вступила|присоединил(?:ся|ась|ось)?|подключил(?:ся|ась|ось)?|joined the (?:game|server))",
            FLAGS);
    private static final Pattern ECONOMY_CONSOLE = Pattern.compile(
            "^\\s*(?:Экономика|Economy)\\s*[▸»>:—-]\\s*.*\\bигроком\\s+CONSOLE\\b.*$", FLAGS);

    private static String withoutTimestamp(String raw) {
        if (raw == null) return "";
        String s = COLOR_CODES.matcher(raw).replaceAll("");
        s = META.matcher(s).replaceFirst("");
        return LEADING_PIPE.matcher(s).replaceFirst("");
    }

    /** Ник из строки анти-пиар фильтра, если это именно такой формат. */
    public static String promoNick(String raw) {
        Matcher m = PROMO.matcher(withoutTimestamp(raw));
        return m.find() ? m.group(1) : null;
    }

    /** Ник из стандартного или кастомного сообщения о входе. */
    public static String joinNick(String raw) {
        String s = withoutTimestamp(raw);
        Matcher m = CUSTOM_JOIN.matcher(s);
        if (m.find() && JOIN_WORD.matcher(m.group(3)).find()) return m.group(2);
        m = STANDARD_JOIN.matcher(s);
        if (m.find() && JOIN_WORD.matcher(m.group(3)).find()) return m.group(2);
        return null;
    }

    /** Префикс/ранг из сообщения входа, если сервер передал его в квадратных скобках. */
    public static String joinPrefix(String raw) {
        String s = withoutTimestamp(raw);
        Matcher m = CUSTOM_JOIN.matcher(s);
        if (m.find() && JOIN_WORD.matcher(m.group(3)).find()) return m.group(1).trim();
        m = STANDARD_JOIN.matcher(s);
        if (m.find() && JOIN_WORD.matcher(m.group(3)).find()) {
            String prefix = m.group(1);
            return prefix == null ? null : prefix.trim();
        }
        return null;
    }

    /** Экономическое уведомление, где CONSOLE ошибочно принимался за игрока. */
    public static boolean isEconomyConsoleLine(String raw) {
        return ECONOMY_CONSOLE.matcher(withoutTimestamp(raw)).matches();
    }
}
