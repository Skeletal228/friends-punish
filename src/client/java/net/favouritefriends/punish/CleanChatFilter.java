package net.favouritefriends.punish;

import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

/** Фильтрует типовые системные строки входа, выхода и смерти. */
public final class CleanChatFilter {
    private CleanChatFilter() {}

    private static final List<String> JOIN = List.of(
            " joined the game", " joined the server", " присоединился к игре", " присоединилась к игре",
            " присоединился к серверу", " присоединилась к серверу", " зашёл на сервер", " зашел на сервер",
            " подключился к серверу", " подключилась к серверу",
            " вступил в наши ряды", " вступила в наши ряды", " joined our ranks");
    private static final List<String> LEAVE = List.of(
            " left the game", " left the server", " покинул игру", " покинула игру", " вышел с сервера",
            " вышла с сервера", " отключился", " отключилась");
    private static final List<String> DEATH = List.of(
            " was slain by ", " was shot by ", " was killed by ", " fell from ", " died", " drowned",
            " burned to death", " blew up", " hit the ground too hard", " suffocated",
            " погиб", " погибла", " был убит", " была убита", " умер", " умерла", " утонул",
            " утонула", " сгорел", " сгорела", " взорвался", " взорвалась", " разбился", " разбилась");

    public static boolean shouldHide(Component message) {
        try {
            if (message == null || PunishClient.OWO_CONFIG == null) return false;
            boolean standard = PunishClient.OWO_CONFIG.cleanChatEnabled();
            boolean customEnabled = PunishClient.OWO_CONFIG.customChatFilterEnabled();
            if (!standard && !customEnabled) return false;
            String text = message.getString();
            if (text == null || text.isBlank()) return false;
            String lower = text.toLowerCase(Locale.ROOT);
            if (standard && (containsAny(lower, JOIN) || containsAny(lower, LEAVE) || containsAny(lower, DEATH))) return true;
            if (customEnabled) {
                String custom = PunishClient.OWO_CONFIG.customHiddenLines();
                if (custom != null) for (String line : custom.split("[,;\\n\\r]+")) {
                    String token = line.trim().toLowerCase(Locale.ROOT);
                    if (!token.isEmpty() && lower.contains(token)) return true;
                }
            }
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean containsAny(String text, List<String> phrases) {
        for (String phrase : phrases) if (text.contains(phrase)) return true;
        return false;
    }
}
