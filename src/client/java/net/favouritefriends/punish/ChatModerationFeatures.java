package net.favouritefriends.punish;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/** Клиентские фильтры, наблюдение за входами и быстрые ответы модератора. */
public final class ChatModerationFeatures {
    private ChatModerationFeatures() {}

    private record RepeatState(String text, long firstAt, int count, boolean warned) {}
    private static final Map<String, RepeatState> repeats = new LinkedHashMap<>();
    private static final Map<String, Long> bannedRecently = new LinkedHashMap<>();
    private static final Map<String, Integer> violationCounts = new LinkedHashMap<>();
    private static final Map<String, String> violationReasons = new LinkedHashMap<>();
    private static final Set<String> violationAlerted = new HashSet<>();
    private static final Map<String, Long> lastLinkAlerts = new LinkedHashMap<>();
    private static final Map<String, Long> recentJoinNicks = new LinkedHashMap<>();
    private static final Deque<Long> recentJoinTimes = new ArrayDeque<>();
    private static final Pattern SUSPICIOUS_LINK = Pattern.compile("(?iu)(?:https?://|www\\.|discord\\.gg/|discord(?:app)?\\.com/invite/|t\\.me/)\\S+");
    private static final Pattern BAN_BROADCAST = Pattern.compile(
            "(?iu)(?:(?:Игрок|Player)\\s+)?\\[?(?:донатер(?:ом)?|модератор(?:ом)?|хелпер(?:ом)?|администратор(?:ом)?|помощник(?:ом)?|модер(?:ом)?|staff|admin)\\]?\\s*(?:\\[[^]\\r\\n]{1,60}]\\s*)?([A-Za-z0-9_]{3,16})\\s+(?:забанил(?:а)?|баннул(?:а)?)\\s+(?:игрока\\s+)?([A-Za-z0-9_]{3,16})");
    private static final Pattern TIMESTAMP_PREFIX = Pattern.compile("^\\s*\\[\\d{1,2}:\\d{2}(?::\\d{2})?]\\s*");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static volatile Pattern cachedStaffPattern;
    private static volatile String cachedStaffSource;
    private static volatile Pattern cachedBadNickPattern;
    private static volatile String cachedBadNickSource;

    /** Преобразует сообщение до добавления в чат; все отключаемые фильтры читают свои toggles. */
    public static Component process(Component input, String senderNick) {
        if (input == null) return null;
        String raw = input.getString();
        if (raw == null || raw.isBlank()) return input;
        PunishmentSafety.observeChat(raw);
        observeBanBroadcast(raw);

        String joinNick = ChatLinePatterns.joinNick(raw);
        String promoNick = ChatLinePatterns.promoNick(raw);
        if (joinNick != null) observeJoinWave(joinNick);

        String actor = senderNick;
        if ((actor == null || actor.isBlank()) && joinNick != null) actor = joinNick;
        if ((actor == null || actor.isBlank()) && promoNick != null) actor = promoNick;
        // Тяжёлый fallback-парсер нужен только анти-флуду и только для строк, похожих на сообщения игроков.
        if ((actor == null || actor.isBlank()) && antiSpamEnabled() && raw.length() <= 320 && raw.indexOf(':') > 0) {
            try { actor = PunishChat.resolveQuickActionNick(input); } catch (Throwable ignored) {}
        }

        if (actor != null && !actor.isBlank()) checkRepeated(actor, raw);
        boolean badJoinNick = joinNick != null && checkBadNickname(joinNick);
        if (joinNick != null) checkAlt(joinNick);
        boolean caps = antiCapsEnabled() && isCaps(raw);
        boolean link = linkDetectorEnabled() && SUSPICIOUS_LINK.matcher(raw).find();

        if (actor != null && !actor.isBlank()) {
            if (badJoinNick) recordViolation(actor, "подозрительный ник");
            if (caps) recordViolation(actor, "капс");
            if (link) handleLink(actor);
        }

        Component out = input;
        if (badJoinNick) out = recolor(out, parseColor(value(() -> PunishClient.OWO_CONFIG.badNicknameColor(), "#FF5555")), true);
        // Капс по-прежнему учитывается в анализе нарушений, но не меняет цвет
        // сообщения. Пользователь просил полностью отключить жёлтую подсветку капса.
        if (link) out = recolor(out, parseColor(value(() -> PunishClient.OWO_CONFIG.linkDetectorColor(), "#FF8C42")), true);
        if (staffHighlightEnabled() && isStaffMessage(raw)) out = recolor(out, parseColor(value(() -> PunishClient.OWO_CONFIG.staffChatColor(), "#66CCFF")), true);
        return out;
    }


    /** Служебная строка была скрыта Clean Chat до обычной стадии обработки.
     * Всё равно учитываем входы/баны, чтобы работали Alt-Detector и защита рангов. */
    public static void observeSuppressedMessage(Component input) {
        if (input == null) return;
        String raw = input.getString();
        if (raw == null || raw.isBlank()) return;
        PunishmentSafety.observeChat(raw);
        observeBanBroadcast(raw);
        String nick = ChatLinePatterns.joinNick(raw);
        if (nick != null) {
            if (checkBadNickname(nick)) recordViolation(nick, "подозрительный ник");
            checkAlt(nick);
            observeJoinWave(nick);
        }
    }

    private static void checkRepeated(String nick, String raw) {
        if (!antiSpamEnabled()) return;
        String text = normalize(raw);
        if (text.isEmpty()) return;
        int limit = intValue(() -> PunishClient.OWO_CONFIG.antiSpamRepeatCount(), 3, 2, 20);
        long window = intValue(() -> PunishClient.OWO_CONFIG.antiSpamWindowSeconds(), 5, 1, 120) * 1_000_000_000L;
        long now = System.nanoTime();
        String key = nick.toLowerCase(Locale.ROOT);
        boolean alert = false;
        synchronized (repeats) {
            RepeatState old = repeats.get(key);
            if (old == null || now - old.firstAt() > window || !old.text().equals(text)) {
                repeats.put(key, new RepeatState(text, now, 1, false));
            } else {
                int count = old.count() + 1;
                boolean warned = old.warned() || count >= limit;
                repeats.put(key, new RepeatState(text, old.firstAt(), count, warned));
                alert = count >= limit && !old.warned();
            }
            while (repeats.size() > 400) repeats.remove(repeats.keySet().iterator().next());
        }
        if (alert) {
            recordViolation(nick, "повторяющийся флуд");
            notify("Повторяющийся спам от " + nick + " (" + limit + "+ сообщений)");
        }
    }

    private static boolean checkBadNickname(String nick) {
        if (!badNicknameEnabled() || nick == null) return false;
        Pattern p = badNickPattern();
        if (p != null && p.matcher(nick).find()) {
            notify("Подозрительный ник при входе: " + nick);
            return true;
        }
        return false;
    }

    private static void checkAlt(String nick) {
        if (!altDetectorEnabled() || nick == null) return;
        long now = System.nanoTime();
        long window = intValue(() -> PunishClient.OWO_CONFIG.altDetectorWindowSeconds(), 120, 10, 3600) * 1_000_000_000L;
        int threshold = intValue(() -> PunishClient.OWO_CONFIG.altSimilarityPercent(), 80, 50, 100);
        String match = null;
        synchronized (bannedRecently) {
            bannedRecently.entrySet().removeIf(e -> now - e.getValue() > window);
            for (String banned : bannedRecently.keySet()) {
                if (similarity(nick, banned) >= threshold) { match = banned; break; }
            }
        }
        if (match != null && !match.equalsIgnoreCase(nick)) notify("Возможный твинк: " + nick + " похож на недавно забаненного " + match);
    }

    private static void observeBanBroadcast(String raw) {
        if (!altDetectorEnabled()) return;
        String s = TIMESTAMP_PREFIX.matcher(raw).replaceFirst("");
        java.util.regex.Matcher m = BAN_BROADCAST.matcher(s);
        if (!m.find()) return;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.player != null && mc.player.getGameProfile().name().equalsIgnoreCase(m.group(1))) return;
        } catch (Throwable ignored) {}
        synchronized (bannedRecently) {
            bannedRecently.put(m.group(2), System.nanoTime());
            while (bannedRecently.size() > 50) bannedRecently.remove(bannedRecently.keySet().iterator().next());
        }
    }

    private static boolean isCaps(String text) {
        int letters = 0, upper = 0;
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (!Character.isLetter(cp)) continue;
            letters++;
            if (Character.isUpperCase(cp)) upper++;
        }
        int min = intValue(() -> PunishClient.OWO_CONFIG.antiCapsMinLetters(), 5, 1, 100);
        int threshold = intValue(() -> PunishClient.OWO_CONFIG.antiCapsThreshold(), 50, 1, 100);
        return letters >= min && upper * 100.0 / letters > threshold;
    }

    private static Component recolor(Component input, int rgb, boolean bold) {
        try {
            MutableComponent result = Component.empty();
            input.visit((style, part) -> {
                if (part != null && !part.isEmpty()) {
                    Style next = style.withColor(TextColor.fromRgb(rgb));
                    if (bold) next = next.withBold(true);
                    result.append(Component.literal(part).setStyle(next));
                }
                return Optional.empty();
            }, Style.EMPTY);
            return result.getString().isEmpty() ? input : result;
        } catch (Throwable ignored) { return input; }
    }

    private static boolean isStaffMessage(String raw) {
        Pattern p = staffPattern();
        return p != null && p.matcher(raw).find();
    }

    private static Pattern staffPattern() {
        String source = value(() -> PunishClient.OWO_CONFIG.staffChatKeywords(), "[Админ-Чат],[Staff],[Модератор]");
        if (source.equals(cachedStaffSource)) return cachedStaffPattern;
        List<String> words = split(source);
        if (words.isEmpty()) { cachedStaffSource = source; cachedStaffPattern = null; return null; }
        String alts = words.stream().map(Pattern::quote).reduce((a,b) -> a + "|" + b).orElse("");
        cachedStaffPattern = Pattern.compile("(?:" + alts + ")", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        cachedStaffSource = source;
        return cachedStaffPattern;
    }

    private static Pattern badNickPattern() {
        String source = value(() -> PunishClient.OWO_CONFIG.badNicknameRoots(), "");
        if (source.equals(cachedBadNickSource)) return cachedBadNickPattern;
        List<String> words = split(source);
        if (words.isEmpty()) { cachedBadNickSource = source; cachedBadNickPattern = null; return null; }
        String alts = words.stream().map(Pattern::quote).reduce((a,b) -> a + "|" + b).orElse("");
        cachedBadNickPattern = Pattern.compile("(?:" + alts + ")", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        cachedBadNickSource = source;
        return cachedBadNickPattern;
    }

    private static List<String> split(String source) {
        List<String> values = new ArrayList<>();
        if (source != null) for (String s : source.split("[,;\\n\\r]+")) if (!s.isBlank()) values.add(s.trim());
        return values;
    }

    public static List<String[]> quickReplies() {
        List<String[]> out = new ArrayList<>();
        if (!quickRepliesEnabled()) return out;
        String raw = value(() -> PunishClient.OWO_CONFIG.quickReplies(), "");
        for (String line : raw.split("\\R")) {
            int sep = line.indexOf('|');
            if (sep <= 0 || sep == line.length() - 1) continue;
            String label = line.substring(0, sep).trim();
            String text = line.substring(sep + 1).trim();
            if (!label.isEmpty() && !text.isEmpty()) out.add(new String[]{label, text});
            if (out.size() >= 8) break;
        }
        return out;
    }

    public static void insertReply(String reply) {
        if (reply == null || reply.isBlank()) return;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.gui == null) return;
            Class<?> type = Class.forName("net.minecraft.client.gui.screens.ChatScreen");
            for (var ctor : type.getDeclaredConstructors()) {
                Class<?>[] params = ctor.getParameterTypes();
                ctor.setAccessible(true);
                if (params.length == 1 && params[0] == String.class) {
                    mc.gui.setScreen((net.minecraft.client.gui.screens.Screen) ctor.newInstance(reply));
                    return;
                }
                if (params.length == 2 && params[0] == String.class && params[1] == boolean.class) {
                    mc.gui.setScreen((net.minecraft.client.gui.screens.Screen) ctor.newInstance(reply, false));
                    return;
                }
            }
            throw new NoSuchMethodException("ChatScreen(String[, boolean]) not found");
        } catch (Throwable error) {
            notify("Не удалось открыть строку ответа: " + error.getClass().getSimpleName());
        }
    }

    public static void resetSession() {
        synchronized (repeats) { repeats.clear(); }
        synchronized (bannedRecently) { bannedRecently.clear(); }
        synchronized (violationCounts) { violationCounts.clear(); violationReasons.clear(); violationAlerted.clear(); }
        synchronized (recentJoinTimes) { recentJoinTimes.clear(); recentJoinNicks.clear(); }
        synchronized (lastLinkAlerts) { lastLinkAlerts.clear(); }
    }

    private static void handleLink(String nick) {
        recordViolation(nick, "ссылка/приглашение");
        boolean enabled;
        try { enabled = PunishClient.OWO_CONFIG != null && PunishClient.OWO_CONFIG.linkDetectorNotify(); }
        catch (Throwable ignored) { enabled = false; }
        if (!enabled) return;
        long now = System.nanoTime();
        int cooldown = intValue(() -> PunishClient.OWO_CONFIG.linkAlertCooldownSeconds(), 8, 1, 120);
        String key = nick.toLowerCase(Locale.ROOT);
        synchronized (lastLinkAlerts) {
            long last = lastLinkAlerts.getOrDefault(key, 0L);
            if (now - last < cooldown * 1_000_000_000L) return;
            lastLinkAlerts.put(key, now);
            while (lastLinkAlerts.size() > 300) lastLinkAlerts.remove(lastLinkAlerts.keySet().iterator().next());
        }
        notify("Ссылка/приглашение в сообщении " + nick + " — проверь вручную");
    }

    private static boolean linkDetectorEnabled() {
        try { return PunishClient.OWO_CONFIG != null && PunishClient.OWO_CONFIG.linkDetectorEnabled(); }
        catch (Throwable ignored) { return false; }
    }

    private static void observeJoinWave(String nick) {
        boolean enabled;
        try { enabled = PunishClient.OWO_CONFIG != null && PunishClient.OWO_CONFIG.joinRaidDetectorEnabled(); }
        catch (Throwable ignored) { enabled = false; }
        if (!enabled || nick == null || nick.isBlank()) return;
        int threshold = intValue(() -> PunishClient.OWO_CONFIG.joinRaidThreshold(), 5, 2, 30);
        int seconds = intValue(() -> PunishClient.OWO_CONFIG.joinRaidWindowSeconds(), 10, 2, 120);
        long now = System.nanoTime();
        int joined = 0;
        synchronized (recentJoinTimes) {
            long window = seconds * 1_000_000_000L;
            recentJoinNicks.entrySet().removeIf(e -> now - e.getValue() > window);
            recentJoinTimes.removeIf(t -> now - t > window);
            String key = nick.toLowerCase(Locale.ROOT);
            if (!recentJoinNicks.containsKey(key)) {
                recentJoinNicks.put(key, now);
                recentJoinTimes.addLast(now);
            }
            if (recentJoinTimes.size() >= threshold) {
                joined = recentJoinTimes.size();
                recentJoinTimes.clear();
                recentJoinNicks.clear();
            }
        }
        if (joined >= threshold) notify("Возможная волна входов: " + joined + " игроков за " + seconds + " сек. Проверь чат и список игроков");
    }

    private static void recordViolation(String nick, String reason) {
        boolean enabled;
        try { enabled = PunishClient.OWO_CONFIG != null && PunishClient.OWO_CONFIG.violationScoreEnabled(); }
        catch (Throwable ignored) { enabled = false; }
        if (!enabled || nick == null || nick.isBlank()) return;
        String key = nick.toLowerCase(Locale.ROOT);
        int count;
        boolean alert = false;
        int threshold = intValue(() -> PunishClient.OWO_CONFIG.violationAlertThreshold(), 3, 2, 20);
        synchronized (violationCounts) {
            count = violationCounts.getOrDefault(key, 0) + 1;
            violationCounts.put(key, count);
            String old = violationReasons.getOrDefault(key, "");
            String next = old.isEmpty() ? reason : old.contains(reason) ? old : old + ", " + reason;
            violationReasons.put(key, next);
            while (violationCounts.size() > 400) {
                String first = violationCounts.keySet().iterator().next();
                violationCounts.remove(first); violationReasons.remove(first); violationAlerted.remove(first);
            }
            alert = count >= threshold && violationAlerted.add(key);
        }
        if (alert) notify("Накоплено " + count + " признаков нарушений у " + nick + " — /mbstrikes " + nick);
    }

    public static String violationSummary(String nick) {
        if (nick == null || nick.isBlank()) return "Укажи ник игрока";
        String key = nick.toLowerCase(Locale.ROOT);
        synchronized (violationCounts) {
            int count = violationCounts.getOrDefault(key, 0);
            String reasons = violationReasons.getOrDefault(key, "нет записей");
            return "Признаки за текущую сессию для " + nick + ": " + count + ". Причины: " + reasons;
        }
    }

    private static int similarity(String a, String b) {
        String x = a.toLowerCase(Locale.ROOT), y = b.toLowerCase(Locale.ROOT);
        if (x.equals(y)) return 100;
        int[][] d = new int[x.length() + 1][y.length() + 1];
        for (int i = 0; i <= x.length(); i++) d[i][0] = i;
        for (int j = 0; j <= y.length(); j++) d[0][j] = j;
        for (int i = 1; i <= x.length(); i++) for (int j = 1; j <= y.length(); j++) {
            int cost = x.charAt(i - 1) == y.charAt(j - 1) ? 0 : 1;
            d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
        }
        int max = Math.max(x.length(), y.length());
        return max == 0 ? 100 : (int)Math.round(100.0 * (max - d[x.length()][y.length()]) / max);
    }

    private static String normalize(String s) {
        if (s == null) return "";
        return WHITESPACE.matcher(TIMESTAMP_PREFIX.matcher(s).replaceFirst("").trim()).replaceAll(" ").toLowerCase(Locale.ROOT);
    }

    private static void notify(String text) {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.gui != null) mc.gui.hud.setOverlayMessage(Component.literal("⚑ " + text), false);
            ModeratorAudio.playBell();
        } catch (Throwable ignored) {}
    }

    private interface Supplier<T> { T get(); }
    private static String value(Supplier<String> supplier, String fallback) { try { String s = supplier.get(); return s == null ? fallback : s; } catch (Throwable ignored) { return fallback; } }
    private static int intValue(Supplier<Integer> supplier, int fallback, int min, int max) { try { return Math.max(min, Math.min(max, supplier.get())); } catch (Throwable ignored) { return fallback; } }
    private static int parseColor(String hex) { try { String s = hex.startsWith("#") ? hex.substring(1) : hex; return Integer.parseInt(s, 16) & 0xFFFFFF; } catch (Throwable ignored) { return 0xFFAA33; } }

    private static boolean antiCapsEnabled() { try { return PunishClient.OWO_CONFIG != null && PunishClient.OWO_CONFIG.antiCapsEnabled(); } catch (Throwable ignored) { return false; } }
    private static boolean antiSpamEnabled() { try { return PunishClient.OWO_CONFIG != null && PunishClient.OWO_CONFIG.antiSpamEnabled(); } catch (Throwable ignored) { return false; } }
    private static boolean altDetectorEnabled() { try { return PunishClient.OWO_CONFIG != null && PunishClient.OWO_CONFIG.altDetectorEnabled(); } catch (Throwable ignored) { return false; } }
    private static boolean badNicknameEnabled() { try { return PunishClient.OWO_CONFIG != null && PunishClient.OWO_CONFIG.badNicknameEnabled(); } catch (Throwable ignored) { return false; } }
    private static boolean staffHighlightEnabled() { try { return PunishClient.OWO_CONFIG != null && PunishClient.OWO_CONFIG.staffChatHighlightEnabled(); } catch (Throwable ignored) { return false; } }
    private static boolean quickRepliesEnabled() { try { return PunishClient.OWO_CONFIG != null && PunishClient.OWO_CONFIG.quickRepliesEnabled(); } catch (Throwable ignored) { return false; } }
}
