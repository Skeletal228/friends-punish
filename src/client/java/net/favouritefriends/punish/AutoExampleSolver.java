package net.favouritefriends.punish;

import net.minecraft.client.Minecraft;

import java.math.BigInteger;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Автоматическое решение только явных арифметических заданий Chat Game. */
public final class AutoExampleSolver {
    private AutoExampleSolver() {}

    private static final Pattern CHAT_GAME_HEADER = Pattern.compile(
            "(?iu)^\\s*(?:\\[\\d{1,2}:\\d{2}(?::\\d{2})?\\]\\s*)?(?:\\[[^\\]]{1,12}]\\s*)?chat\\s*game\\b");
    private static final Pattern EXPRESSION = Pattern.compile(
            "(?iu)(?:решите|реши)\\s+пример\\s*[:：]?\\s*(-?\\d+)\\s*([+\\-–—*×xх/÷])\\s*(-?\\d+)");
    private static String lastChallenge = "";
    private static long lastSentAt;

    public static void observe(String raw) {
        PunishConfig cfg = PunishClient.CONFIG;
        if (cfg == null || !cfg.autoSolveExamples || raw == null || raw.isBlank()) return;
        String plain = raw.replaceAll("(?i)\\u00A7[0-9A-FK-OR]", "");
        String low = plain.toLowerCase(Locale.ROOT);
        if (!CHAT_GAME_HEADER.matcher(low).find()) return;
        if (!low.contains("решите пример") && !low.contains("реши пример")) return;
        if (!low.contains("ответ") || !low.contains("чат")) return;

        Matcher matcher = EXPRESSION.matcher(plain);
        if (!matcher.find()) return;
        String answer = calculate(matcher.group(1), matcher.group(2), matcher.group(3));
        if (answer == null || answer.length() > 12) return;

        String key = low.replaceAll("\\s+", " ").trim();
        long now = System.nanoTime();
        synchronized (AutoExampleSolver.class) {
            // Подписанные и системные пути приёма одного пакета могут вызвать обработчик дважды.
            if (key.equals(lastChallenge) && now - lastSentAt < 12_000_000_000L) return;
            lastChallenge = key;
            lastSentAt = now;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        mc.execute(() -> {
            if (mc.player == null || mc.player.connection == null) return;
            try { mc.player.connection.sendChat(answer); }
            catch (Throwable error) {
                System.err.println("[FriendsPunish] Не удалось отправить ответ Chat Game: " + error.getMessage());
            }
        });
    }

    private static String calculate(String left, String operator, String right) {
        try {
            BigInteger a = new BigInteger(left);
            BigInteger b = new BigInteger(right);
            BigInteger result;
            switch (operator) {
                case "+" -> result = a.add(b);
                case "-", "–", "—" -> result = a.subtract(b);
                case "*", "×", "x", "х" -> result = a.multiply(b);
                case "/", "÷" -> {
                    if (b.signum() == 0) return null;
                    BigInteger[] division = a.divideAndRemainder(b);
                    if (division[1].signum() != 0) return null;
                    result = division[0];
                }
                default -> { return null; }
            }
            // Защита от некорректных/непреднамеренно огромных ответов.
            if (result.abs().compareTo(BigInteger.valueOf(1_000_000_000L)) > 0) return null;
            return result.toString();
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static synchronized void reset() {
        lastChallenge = "";
        lastSentAt = 0L;
    }
}
