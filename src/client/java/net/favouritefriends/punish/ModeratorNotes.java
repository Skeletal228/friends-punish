package net.favouritefriends.punish;

import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Локальные заметки модератора по никам; никогда не отправляются на сервер. */
public final class ModeratorNotes {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("friends-punish-notes.json");
    private static final Type TYPE = new TypeToken<LinkedHashMap<String, String>>() {}.getType();
    private static final Map<String, String> NOTES = new LinkedHashMap<>();
    private static boolean loaded;

    private ModeratorNotes() {}

    public static synchronized void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (!Files.exists(FILE)) return;
            try (Reader reader = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
                Map<String, String> stored = PunishConfig.GSON.fromJson(reader, TYPE);
                if (stored != null) {
                    for (var entry : stored.entrySet()) {
                        if (entry.getKey() != null && entry.getValue() != null) {
                            NOTES.put(key(entry.getKey()), entry.getValue());
                        }
                    }
                }
            }
        } catch (Throwable error) {
            System.err.println("[Friends Punish] Не удалось загрузить заметки: " + error.getMessage());
        }
    }

    public static synchronized String get(String nick) {
        load();
        return NOTES.getOrDefault(key(nick), "");
    }

    public static synchronized boolean set(String nick, String note) {
        load();
        String k = key(nick);
        if (k.isBlank() || k.length() > 16 || note == null || note.isBlank() || note.length() > 500) return false;
        NOTES.put(k, note.trim());
        while (NOTES.size() > 300) NOTES.remove(NOTES.keySet().iterator().next());
        return save();
    }

    public static synchronized boolean remove(String nick) {
        load();
        NOTES.remove(key(nick));
        return save();
    }

    private static boolean save() {
        try {
            Files.createDirectories(FILE.getParent());
            try (Writer writer = Files.newBufferedWriter(FILE, StandardCharsets.UTF_8)) {
                PunishConfig.GSON.toJson(NOTES, TYPE, writer);
            }
            return true;
        } catch (Throwable error) {
            System.err.println("[Friends Punish] Не удалось сохранить заметки: " + error.getMessage());
            return false;
        }
    }

    private static String key(String nick) {
        return nick == null ? "" : nick.trim().toLowerCase(Locale.ROOT);
    }
}
