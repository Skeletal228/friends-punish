package audit;

import net.favouritefriends.punish.ChatPatches;
import net.favouritefriends.punish.ChatStore;
import net.favouritefriends.punish.PunishClient;
import net.favouritefriends.punish.PunishConfig;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static audit.Harness.check;
import static audit.Harness.messages;
import static audit.Harness.say;
import static audit.Harness.text;

/**
 * Сохранённый чат (config/mb-chatlog/chat-history.jsonl) при запуске игры.
 * Один запуск стенда = один запуск игры с одним вариантом настроек:
 *   off  — «Функции ChatPatches» выключены (так по умолчанию);
 *   keep — функции включены, «Сохранять чат между запусками» включено;
 *   wipe — функции включены, сохранение выключено.
 */
final class Store {

    private static Path file;

    /** Строка файла в том виде, как её пишет сам мод. */
    private static String line(long time, String text) throws Exception {
        Class<?> item = Class.forName("net.favouritefriends.punish.ChatStore$Item");
        Constructor<?> make = item.getDeclaredConstructors()[0];
        make.setAccessible(true);
        Object it = make.newInstance(time, 1, 0L, GuiMessageSource.SYSTEM_SERVER, null, Component.literal(text), null);
        Method toLine = ChatStore.class.getDeclaredMethod("toLine", item);
        toLine.setAccessible(true);
        return (String) toLine.invoke(null, it);
    }

    /** Игра идёт: тики клиента, пока не выполнится условие (или не выйдет время). */
    private static boolean ticks(int millis, java.util.concurrent.Callable<Boolean> done) throws Exception {
        long end = System.currentTimeMillis() + millis;
        while (System.currentTimeMillis() < end) {
            ChatStore.tick(Harness.mc);
            if (done != null && done.call()) return true;
            Thread.sleep(10);
        }
        return done == null;
    }

    private static List<String> fileLines() throws Exception {
        return Files.exists(file) ? Files.readAllLines(file, StandardCharsets.UTF_8) : List.of();
    }

    private static List<String> chatTexts() throws Exception {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < messages().size(); i++) out.add(text(i));
        return out;
    }

    static void run(String mode) throws Exception {
        System.out.println("S: сохранённый чат при запуске игры — " + switch (mode) {
            case "off" -> "«Функции ChatPatches» выключены";
            case "keep" -> "функции включены, чат сохраняется между запусками";
            default -> "функции включены, сохранение между запусками выключено";
        });
        ChatComponent chat = Harness.chat();
        Path dir = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("mb-chatlog");
        Files.createDirectories(dir);
        file = dir.resolve("chat-history.jsonl");

        // чат, сохранённый прошлым запуском игры (час назад)
        long hourAgo = System.currentTimeMillis() - 3_600_000L;
        List<String> saved = List.of(
                line(hourAgo, "[G] [Игрок] FrostStriker82 → кто дом сетнул"),
                line(hourAgo + 1000, "[G] [Блейз] ~~Elya → нужен блейз"),
                line(hourAgo + 2000, "[L] Friends [Хелпер] sasha_SasHa_3089 → s"));
        Files.write(file, saved, StandardCharsets.UTF_8);
        byte[] before = Files.readAllBytes(file);

        PunishConfig cfg = PunishConfig.createDefault();
        cfg.chatPatches = !mode.equals("off");
        cfg.chatKeep = !mode.equals("wipe");
        PunishClient.CONFIG = cfg;
        ChatStore.init(cfg); // так же, как при запуске мода

        switch (mode) {
            case "off" -> {
                ticks(1500, null);
                check("функции выключены: сохранённый чат в окно чата не возвращается", messages().isEmpty(), "сообщений в чате " + messages().size());
                for (int i = 1; i <= 5; i++) say("новое сообщение " + i);
                ticks(700, null);
                ChatStore.shutdown();
                boolean same = Arrays.equals(before, Files.exists(file) ? Files.readAllBytes(file) : new byte[0]);
                check("функции выключены: новые сообщения на диск не пишутся, файл сохранённого чата не тронут", same && messages().size() == 5,
                        "файл тот же=" + same + ", строк в файле " + fileLines().size());
                chat.clearMessages(false);
                ticks(700, null);
                ChatStore.shutdown();
                same = Arrays.equals(before, Files.exists(file) ? Files.readAllBytes(file) : new byte[0]);
                check("функции выключены: F3+D стирает чат на экране, а сохранённый файл не трогает", same && messages().isEmpty(), "файл тот же=" + same);

                // включили галочку прямо в игре
                cfg.chatPatches = true;
                ChatPatches.apply();
                say("после включения 1");
                say("после включения 2");
                ticks(700, null);
                ChatStore.shutdown();
                List<String> now = fileLines();
                check("включили в игре: чат снова сохраняется — новые сообщения дописаны к тому, что лежало в файле",
                        now.size() == 5 && now.subList(0, 3).equals(saved) && now.get(3).contains("после включения 1") && now.get(4).contains("после включения 2"),
                        "строк в файле " + now.size());
            }
            case "keep" -> {
                boolean back = ticks(4000, () -> messages().size() >= 5);
                List<String> texts = chatTexts();
                boolean all = texts.stream().anyMatch(t -> t.endsWith("] [G] [Игрок] FrostStriker82 → кто дом сетнул"))
                        && texts.stream().anyMatch(t -> t.endsWith("] [G] [Блейз] ~~Elya → нужен блейз"))
                        && texts.stream().anyMatch(t -> t.endsWith("] [L] Friends [Хелпер] sasha_SasHa_3089 → s"))
                        && texts.stream().anyMatch(t -> t.contains("выше сохранённый чат"));
                check("функции включены: сохранённый чат возвращается в окно чата, как и раньше", back && all, texts.toString());
                say("новое сообщение 1");
                say("новое сообщение 2");
                ticks(700, null);
                ChatStore.shutdown();
                List<String> now = fileLines();
                check("функции включены: новые сообщения дописываются в файл", now.size() == 5 && now.get(4).contains("новое сообщение 2"), "строк в файле " + now.size());

                // выключили галочку прямо в игре
                cfg.chatPatches = false;
                ChatPatches.apply();
                say("после выключения 1");
                say("после выключения 2");
                ticks(700, null);
                ChatStore.shutdown();
                List<String> later = fileLines();
                check("выключили в игре: сохранение остановилось, а уже сохранённый чат остался лежать в файле",
                        later.equals(now) && text(0).equals("после выключения 2"), "строк в файле " + later.size() + ", в чате сверху «" + text(0) + "»");
            }
            default -> {
                boolean gone = ticks(4000, () -> !Files.exists(file));
                check("сохранение выключено своей галочкой (функции включены): сохранённый чат стирается при запуске, как и раньше",
                        gone && messages().isEmpty(), "файл есть=" + Files.exists(file) + ", сообщений в чате " + messages().size());
                say("новое сообщение");
                ticks(700, null);
                ChatStore.shutdown();
                check("и новые сообщения на диск не пишутся", !Files.exists(file), "файл есть=" + Files.exists(file));
            }
        }
        chat.clearMessages(false);
        PunishClient.CONFIG = null;
        Files.deleteIfExists(file);
    }
}
