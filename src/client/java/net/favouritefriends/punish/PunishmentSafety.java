package net.favouritefriends.punish;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Двухшаговая защита от повторного наказания игрока другим модератором. */
public final class PunishmentSafety {
    private PunishmentSafety() {}
    private static final Pattern STAFF_ACTION = Pattern.compile(
            "(?iu)(?:(?:Игрок|Player)\\s+)?\\[?(?:донатер(?:ом)?|модератор(?:ом)?|хелпер(?:ом)?|администратор(?:ом)?|помощник(?:ом)?|модер(?:ом)?|staff|admin)\\]?\\s*(?:\\[[^]\\r\\n]{1,60}]\\s*)?([A-Za-z0-9_]{3,16})\\s+(?:забанил(?:а)?|замутил(?:а)?|выдал(?:а)?\\s+предупреждение|кикнул(?:а)?|бан(?:нул)?|мутнул(?:а)?)\\s+(?:игрока\\s+)?([A-Za-z0-9_]{3,16})");
    private static final Pattern TIMESTAMP_PREFIX = Pattern.compile("^\\s*\\[\\d{1,2}:\\d{2}(?::\\d{2})?]\\s*");
    private static final Map<String, Long> recentlyPunishedByOthers = new HashMap<>();
    private static String pendingKey = "";
    private static long pendingUntil;

    /** Сбрасывает сведения о текущем сервере при разрыве соединения. */
    public static void resetSession() {
        synchronized (recentlyPunishedByOthers) { recentlyPunishedByOthers.clear(); }
        synchronized (PunishmentSafety.class) { pendingKey = ""; pendingUntil = 0L; }
    }

    /** Фиксирует серверное сообщение о наказании, если его выполнил другой модератор. */
    public static void observeChat(String raw) {
        if (!repeatGuardEnabled() || raw == null) return;
        Matcher m = STAFF_ACTION.matcher(TIMESTAMP_PREFIX.matcher(raw).replaceFirst(""));
        if (!m.find()) return;
        String actor = m.group(1), target = m.group(2);
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.player != null && actor.equalsIgnoreCase(mc.player.getGameProfile().name())) return;
        } catch (Throwable ignored) {}
        synchronized (recentlyPunishedByOthers) {
            long now = System.nanoTime();
            recentlyPunishedByOthers.put(target.toLowerCase(Locale.ROOT), now + guardWindowNanos());
            recentlyPunishedByOthers.entrySet().removeIf(e -> e.getValue() < now);
        }
    }

    /** @return true, когда команду следует отправить сейчас. false — нужно ещё одно нажатие. */
    public static boolean request(Minecraft mc, String nick, String command) {
        if (mc == null || mc.player == null || command == null || command.isBlank()) return false;
        if (!isPunishmentCommand(command)) {
            PunishClient.sendServerCommand(mc, command);
            return true;
        }
        long now = System.nanoTime();
        // Подтверждение сурового наказания удалено. Единственная оставшаяся
        // двухшаговая защита — повторное наказание, недавно выданное другим модератором.
        boolean recentOther = wasRecentlyPunishedByOther(nick, now);
        if (!recentOther) {
            send(mc, nick, command);
            return true;
        }
        String key = (nick == null ? "" : nick.toLowerCase(Locale.ROOT)) + "|" + command.toLowerCase(Locale.ROOT);
        boolean confirmed = false;
        synchronized (PunishmentSafety.class) {
            if (key.equals(pendingKey) && now <= pendingUntil) {
                pendingKey = "";
                pendingUntil = 0L;
                confirmed = true;
            } else {
                pendingKey = key;
                pendingUntil = now + guardWindowNanos();
            }
        }
        if (confirmed) {
            send(mc, nick, command);
            return true;
        }
        String reason = "Другой модератор недавно наказал этого игрока. Нажмите ещё раз для подтверждения.";
        try { mc.gui.hud.setOverlayMessage(Component.literal("⚠ " + reason), false); } catch (Throwable ignored) {}
        if (recentOther) {
            Component notice = Component.literal("Мод спас вас от повторного наказания. Для подтверждения выдачи нажмите повторно")
                    .withStyle(style -> style.withColor(TextColor.fromRgb(0x00FFF8)));
            ChatBridge.addMessage(notice);
        }
        return false;
    }

    private static void send(Minecraft mc, String nick, String command) {
        PunishClient.sendServerCommand(mc, command);
        PunishScreenshot.capture(nick, command);
        synchronized (recentlyPunishedByOthers) {
            if (nick != null) recentlyPunishedByOthers.remove(nick.toLowerCase(Locale.ROOT));
        }
    }

    private static boolean wasRecentlyPunishedByOther(String nick, long now) {
        if (!repeatGuardEnabled() || nick == null || nick.isBlank()) return false;
        synchronized (recentlyPunishedByOthers) {
            Long until = recentlyPunishedByOthers.get(nick.toLowerCase(Locale.ROOT));
            if (until == null) return false;
            if (until < now) { recentlyPunishedByOthers.remove(nick.toLowerCase(Locale.ROOT)); return false; }
            return true;
        }
    }

    private static String commandVerb(String command) {
        String first = command.trim().replaceFirst("^/", "").split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        int namespace = first.lastIndexOf(':');
        return namespace >= 0 ? first.substring(namespace + 1) : first;
    }

    private static boolean isPunishmentCommand(String command) {
        String verb = commandVerb(command);
        return verb.matches("(?:ban|tempban|permban|permaban|banip|mute|tempmute|warn|kick|jail|бан|мут|варн|кик)");
    }

    private static long guardWindowNanos() {
        int seconds = 5;
        try { if (PunishClient.OWO_CONFIG != null) seconds = Math.max(1, Math.min(30, PunishClient.OWO_CONFIG.repeatPunishmentWindowSeconds())); }
        catch (Throwable ignored) {}
        return seconds * 1_000_000_000L;
    }
    private static boolean repeatGuardEnabled() {
        try { return PunishClient.OWO_CONFIG != null && PunishClient.OWO_CONFIG.repeatPunishmentGuardEnabled(); }
        catch (Throwable ignored) { return false; }
    }
}
