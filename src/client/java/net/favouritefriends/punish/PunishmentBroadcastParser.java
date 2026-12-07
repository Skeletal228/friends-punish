package net.favouritefriends.punish;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Парсеры системных объявлений сервера, в которых имя источника события не является целью наказания.
 */
public final class PunishmentBroadcastParser {
    private PunishmentBroadcastParser() {}

    private static final Pattern ANTICHEAT_KICK = Pattern.compile(
            "(?iu)(?<![\\p{L}0-9_])(?:анти[\\s_-]?чит|anti[\\s_-]?cheat)"
                    + "\\s*(?:[▸➜→»|:–—>-]+)\\s*(?:игрок|player)\\s+"
                    + "([A-Za-z0-9_А-Яа-яЁёІіЇїЄєҐґ]{3,16})\\s+(?:кикнут(?:а|о)?|kicked)(?![\\p{L}])");

    /**
     * Возвращает именно игрока, которого кикнул античит, а не имя AntiCheat.
     * Поддерживает варианты «АнтиЧит ▸ Игрок Nick кикнут» и «AntiCheat -> Player Nick kicked».
     */
    public static String antiCheatKickTarget(String raw) {
        if (raw == null || raw.isBlank()) return null;
        Matcher matcher = ANTICHEAT_KICK.matcher(raw);
        return matcher.find() ? matcher.group(1) : null;
    }
}
