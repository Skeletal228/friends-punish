package audit;

import net.favouritefriends.punish.ChatLog;
import net.favouritefriends.punish.LogLine;
import net.favouritefriends.punish.PunishChat;
import net.favouritefriends.punish.PunishClient;
import net.favouritefriends.punish.PunishConfig;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static audit.Harness.check;

/** Логи чата: оригинальный ник автора; кнопок мода ([Выдать], [Пощадить], [Раненный]) в логах нет. */
final class Logs {

    static void run() throws Exception {
        System.out.println("L: логи чата — оригинальный ник, без кнопок мода");

        // ---------- как строка записывается ----------
        String[][] write = {
                // строка чата, ник с кнопки мода, что должно попасть в лог
                {"[G] [Блейз] ~~Elya → нужен блейз", "ElyaReal_1", "[G] [Блейз] ~~Elya (ElyaReal_1) → нужен блейз"},
                {"[L] Friends [Хелпер] ~~Саня → s", "sasha_SasHa_3089", "[L] Friends [Хелпер] ~~Саня (sasha_SasHa_3089) → s"},
                {"[G] [Игрок] FrostStriker82 → кто дом сетнул", "FrostStriker82", "[G] [Игрок] FrostStriker82 → кто дом сетнул"},
                {"[G] [Игрок] FrostStriker82 → кто дом сетнул", "froststriker82", "[G] [Игрок] FrostStriker82 → кто дом сетнул"},
                {"| [SS] | [Komrakov_Vany -> Platon0309PRO] тп посмотри я дракона сделал", "Komrakov_Vany", "| [SS] | [Komrakov_Vany -> Platon0309PRO] тп посмотри я дракона сделал"},
                {"| [SS] | [~~Elya -> Platon0309PRO] привет", "ElyaReal_1", "| [SS] | [~~Elya (ElyaReal_1) -> Platon0309PRO] привет"},
                {"| [SS] | [~~Elya -> Platon0309PRO] привет", null, "| [SS] | [~~Elya -> Platon0309PRO] привет"},
                {"[G] [Блейз] ~~Elya → нужен блейз", null, "[G] [Блейз] ~~Elya → нужен блейз"},
                {"[*] Администратор Console замутил zzz_44 на срок 20 мин. с причиной: 'Повторение однотипных сообщений'", "Console", "[*] Администратор Console замутил zzz_44 на срок 20 мин. с причиной: 'Повторение однотипных сообщений'"},
                {"| Игрок pupusika135 покинул игру во время PvP и был убит", "pupusika135", "| Игрок pupusika135 покинул игру во время PvP и был убит"},
                {"Игрок ~~Elya вышел из игры", "ElyaReal_1", "Игрок ~~Elya вышел из игры"},
                {"[G] [Блейз] ~~Elya → не тот ник: плохой ник!", "bad nick!", "[G] [Блейз] ~~Elya → не тот ник: плохой ник!"},
        };
        StringBuilder bad = new StringBuilder();
        for (String[] c : write) {
            String got = LogLine.withOriginal(c[0], c[1]);
            if (!c[2].equals(got)) bad.append("«").append(c[0]).append("» + ").append(c[1]).append(" → «").append(got).append("»; ");
        }
        check("запись: свой ник (~~) получает настоящий в скобках; обычный чат и личные сообщения — как есть", bad.isEmpty(), bad.isEmpty() ? LogLine.withOriginal(write[0][0], write[0][1]) + "  |  " + LogLine.withOriginal(write[5][0], write[5][1]) : bad.toString());

        // ---------- подписи кнопок мода в начале строки убираются, остальной текст цел ----------
        PunishClient.CONFIG = Buttons.user(); // как у игрока: «Наказать» = красная [Выдать], жертва = [Раненный]
        String hist = "- Vasya_Pupkin замучен модератором Moder_One 27.11.2026 12:30 [4.6] 1h";
        String[][] strip = {
                // строка с подписями кнопок → что должно остаться
                {"[Выдать][Пощадить][Раненный] " + hist, hist},
                {"[Выдать] [По попе] [Пощадить] " + hist, hist},
                {"[Выдать][По попе][Пощадить][Раненый] " + hist, hist},
                {"[Раненный] [Выдать] Vasya_Pupkin был разбанен Moder_One", "Vasya_Pupkin был разбанен Moder_One"},
                {"[Выдать] [G] [Игрок] FrostStriker82 → кто дом сетнул", "[G] [Игрок] FrostStriker82 → кто дом сетнул"},
                {"[Выдать] [Зовут] | [SS] | [~~Elya -> Platon0309PRO] привет", "| [SS] | [~~Elya -> Platon0309PRO] привет"},
                {"[Выдать][Пощадить][Раненный] [*] Администратор Console замутил zzz_44 на срок 20 мин.", "[*] Администратор Console замутил zzz_44 на срок 20 мин."},
                // а это — обычный текст, его трогать нельзя
                {"[G] [Игрок] FrostStriker82 → [Выдать] мне кит", null},
                {"[G] [Игрок] Vasya_2010 → выдать пощадить раненный", null},
                {"Выдать кит всем", null},
                {"[Выдать]", null},
                {"[Выдать] ", null},
                {"[→] /mute zzz_44 20m спам", null},
                {"[*] Администратор Console замутил zzz_44 на срок 20 мин.", null},
                {"[G] [Блейз] ~~Elya (ElyaReal_1) → нужен блейз", null},
                {"[Выдатьs] не подпись", null},
                {"", null},
        };
        bad = new StringBuilder();
        for (String[] c : strip) {
            String want = c[1] == null ? c[0] : c[1];
            String got = LogLine.withoutButtons(c[0]);
            if (!want.equals(got)) bad.append("«").append(c[0]).append("» → «").append(got).append("», надо «").append(want).append("»; ");
        }
        check("подписи кнопок мода в начале строки лога убираются; те же слова в самом сообщении остаются", bad.isEmpty(),
                bad.isEmpty() ? "«" + strip[0][0] + "» → «" + LogLine.withoutButtons(strip[0][0]) + "»" : bad.toString());

        // подписи поменяли в настройках — убираются и новые, и прежние
        PunishConfig custom = PunishConfig.createDefault();
        custom.giveButtonLabel = "&a&l[Наказать]";
        custom.prefixPunish = "&#FF5555[Кто выдал]";
        custom.prefixPardon = "§b[Снять]";
        custom.prefixVictim = "&eЖертва"; // без скобок — такое слово может быть началом сообщения, его не трогаем
        PunishClient.CONFIG = custom;
        String a1 = LogLine.withoutButtons("[Наказать][Кто выдал][Снять] " + hist);
        String a2 = LogLine.withoutButtons("[Выдать][Пощадить][Раненный] " + hist);
        String a3 = LogLine.withoutButtons("Жертва обмана пишет в чат");
        PunishClient.CONFIG = Buttons.user();
        String a4 = LogLine.withoutButtons("[Наказать] " + hist);
        check("свои подписи кнопок из настроек тоже убираются (и прежние — тоже); подпись без скобок за кнопку не считается",
                hist.equals(a1) && hist.equals(a2) && "Жертва обмана пишет в чат".equals(a3) && ("[Наказать] " + hist).equals(a4),
                "«" + a1 + "» / «" + a3 + "»");

        // ---------- целиком: сообщение пришло → кнопка в чате → строка в логе ----------
        Path dir = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("mb-chatlog");
        Files.createDirectories(dir);
        Path today = dir.resolve(LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) + ".log");
        Files.deleteIfExists(today);
        ChatLog.init(31, 0);
        PunishClient.CONFIG = PunishConfig.createDefault();
        Method onGame = PunishClient.class.getDeclaredMethod("onGameMessage", Component.class);
        onGame.setAccessible(true);

        // как присылает сервер: в чате виден свой ник «~~Elya», а настоящий спрятан в самом
        // сообщении — клик по нику подставляет «/msg ElyaReal_1». Отсюда же его берёт кнопка мода.
        Component fromServer = Component.empty()
                .append(Component.literal("[G] ").withStyle(net.minecraft.ChatFormatting.GREEN))
                .append(Component.literal("[Блейз] ").withStyle(net.minecraft.ChatFormatting.RED))
                .append(Component.literal("~~Elya").withStyle(st -> st
                        .withClickEvent(new net.minecraft.network.chat.ClickEvent.SuggestCommand("/msg ElyaReal_1 "))
                        .withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(Component.literal("Нажмите, чтобы написать ElyaReal_1")))))
                .append(Component.literal(" → нужен блейз"));
        Component shown = (Component) onGame.invoke(null, fromServer);
        String button = PunishChat.buttonNick(shown);
        onGame.invoke(null, Component.literal("[G] [Игрок] FrostStriker82 → кто дом сетнул"));
        onGame.invoke(null, Component.literal("| [SS] | [Komrakov_Vany -> Platon0309PRO] тп посмотри я дракона сделал"));
        onGame.invoke(null, Component.literal("[G] [Блейз] ~~Neizvestny → меня никто не знает"));
        onGame.invoke(null, Component.literal("[*] Администратор Console замутил zzz_44 на срок 20 мин. с причиной: 'Повторение однотипных сообщений'"));
        // строки, на которые мод ставит [Выдать][Пощадить][Раненный] и другие кнопки
        PunishClient.CONFIG = Buttons.user();
        String[] punish = {
                "- Vasya_Pupkin замучен модератором Moder_One 27.11.2026 12:30 [4.6] 1h",
                "- Vasya_Pupkin забанен хелпером Moder_One: [4.1] 3d",
                "Vasya_Pupkin был разбанен Moder_One",
                "Модератор Moder_One забанил Vasya_Pupkin на 3 дня",
                "0.70/m ago - Vasya_Pupkin: привет всем",
                "История наказаний Vasya_Pupkin [2/9]",
        };
        StringBuilder inChat = new StringBuilder();
        int withButtons = 0;
        for (String line : punish) {
            Component out = (Component) onGame.invoke(null, Component.literal(line));
            String chat = out.getString();
            if (!chat.equals(line) && chat.endsWith(line)) withButtons++;
            inChat.append("«").append(chat).append("» ");
        }
        PunishClient.CONFIG = PunishConfig.createDefault();
        List<String> lines = List.of();
        for (int i = 0; i < 150; i++) {
            if (Files.exists(today)) {
                lines = Files.readAllLines(today, StandardCharsets.UTF_8);
                if (lines.size() >= 5 + punish.length) break;
            }
            Thread.sleep(20);
        }
        List<String> body = lines.stream().map(l -> l.length() > 9 ? l.substring(9) : l).toList();
        check("кнопка в чате у «~~Elya» открывает настоящий ник", "ElyaReal_1".equals(button), "кнопка → " + button);
        check("и в лог эта строка записана с тем же настоящим ником", body.contains("[G] [Блейз] ~~Elya (ElyaReal_1) → нужен блейз"), body.isEmpty() ? "лог пуст" : body.get(0));
        check("обычный чат и личное сообщение записаны как есть (ник там и так настоящий)", body.contains("[G] [Игрок] FrostStriker82 → кто дом сетнул") && body.contains("| [SS] | [Komrakov_Vany -> Platon0309PRO] тп посмотри я дракона сделал"), "");
        check("свой ник, настоящий которого мод ещё не знает, — записан как виден; объявление о наказании — как есть", body.contains("[G] [Блейз] ~~Neizvestny → меня никто не знает")
                && body.contains("[*] Администратор Console замутил zzz_44 на срок 20 мин. с причиной: 'Повторение однотипных сообщений'"), body.toString());
        // в чате кнопки есть, в логе — только то, что прислал сервер
        boolean clean = true;
        for (String line : punish) if (!body.contains(line)) clean = false;
        StringBuilder dirty = new StringBuilder();
        for (String l : body) {
            String low = l.toLowerCase(java.util.Locale.ROOT);
            if (low.contains("[выдать]") || low.contains("[пощадить]") || low.contains("[раненный]") || low.contains("[раненый]") || low.contains("[по попе]")
                    || low.contains("&9") || low.contains("<<")) dirty.append("«").append(l).append("» ");
        }
        check("в чате у строк наказаний кнопки мода стоят, как и раньше", withButtons == punish.length, inChat.toString());
        check("а в лог эти строки записаны без кнопок — ровно так, как их прислал сервер", clean && dirty.isEmpty() && body.size() == 5 + punish.length,
                dirty.isEmpty() ? "строк в логе " + body.size() + ", например «" + (body.size() > 5 ? body.get(5) : "") + "»" : "с кнопками: " + dirty);

        // ---------- старые записи, куда подписи кнопок уже попали, показываются без них ----------
        String yesterday = LocalDate.now().minusDays(1).format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        Path oldDay = dir.resolve(yesterday + ".log");
        Files.write(oldDay, List.of(
                "12:00:00 [Выдать][Пощадить][Раненный] - Vasya_Pupkin замучен модератором Moder_One 27.11.2026 12:30 [4.6] 1h",
                "12:00:01 [Выдать] [G] [Игрок] FrostStriker82 → кто дом сетнул",
                "12:00:02 [G] [Игрок] Vasya_2010 → нажми [Выдать] слева",
                "12:00:03 [→] /mute zzz_44 20m спам"), StandardCharsets.UTF_8);
        List<ChatLog.Entry> oldAll = ChatLog.search("", yesterday, 50, () -> false);
        List<String> oldShown = oldAll.stream().map(ChatLog.Entry::display).toList();
        String d = yesterday.substring(5);
        List<ChatLog.Entry> byButton = ChatLog.search("выдать", yesterday, 50, () -> false);
        List<ChatLog.Entry> byNick = ChatLog.search("vasya_pupkin", yesterday, 50, () -> false);
        check("старые записи с кнопками в начале показываются в окне логов без них; текст сообщений цел",
                oldShown.equals(List.of(
                        "[" + d + " 12:00:03] [→] /mute zzz_44 20m спам",
                        "[" + d + " 12:00:02] [G] [Игрок] Vasya_2010 → нажми [Выдать] слева",
                        "[" + d + " 12:00:01] [G] [Игрок] FrostStriker82 → кто дом сетнул",
                        "[" + d + " 12:00:00] - Vasya_Pupkin замучен модератором Moder_One 27.11.2026 12:30 [4.6] 1h")),
                oldShown.toString());
        check("поиск по слову «выдать» находит только сообщение, где оно написано игроком, а не строки с бывшей кнопкой; по нику строка находится",
                byButton.size() == 1 && byButton.get(0).text.contains("нажми [Выдать] слева") && byNick.size() == 1 && byNick.get(0).text.startsWith("- Vasya_Pupkin"),
                "по «выдать»: " + byButton.size() + ", по нику: " + byNick.size());

        // ---------- окно логов: у строки нет кнопки «Выдать», только текст ----------
        Harness.chat(); // шрифт для надписей
        net.favouritefriends.punish.ChatLogScreen window = Harness.alloc(net.favouritefriends.punish.ChatLogScreen.class);
        Method row = Harness.method(net.favouritefriends.punish.ChatLogScreen.class, "row", ChatLog.Entry.class);
        StringBuilder rows = new StringBuilder();
        boolean plain = !oldAll.isEmpty();
        for (ChatLog.Entry e : oldAll) {
            Object ui = row.invoke(window, e);
            boolean label = ui instanceof io.wispforest.owo.ui.component.LabelComponent l && l.text().getString().equals(e.display());
            if (!label || ui instanceof io.wispforest.owo.ui.core.ParentUIComponent) plain = false;
            rows.append(ui.getClass().getSimpleName()).append(' ');
        }
        String code;
        try (java.io.InputStream in = net.favouritefriends.punish.ChatLogScreen.class.getResourceAsStream("ChatLogScreen.class")) {
            code = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        boolean noButtonCode = !code.contains("Выдать") && !code.contains("Наказания для") && !code.contains("net/favouritefriends/punish/PunishScreen");
        check("окно логов: строка — только текст, кнопки «Выдать» у неё нет (и в подсказке окна про неё больше не написано)",
                plain && noButtonCode, "строки: " + rows.toString().trim() + "; код кнопки убран: " + noButtonCode);
        Files.deleteIfExists(oldDay);

        List<ChatLog.Entry> found = ChatLog.search("ElyaReal_1", null, 10, () -> false);
        check("поиск в логах по настоящему нику находит строку игрока со своим ником", found.size() == 1 && found.get(0).text.contains("~~Elya (ElyaReal_1)"), found.isEmpty() ? "не найдено" : found.get(0).text);

        // ---------- полной яркости больше нет ----------
        boolean gone;
        try {
            Class.forName("net.favouritefriends.punish.Fullbright");
            gone = false;
        } catch (ClassNotFoundException e) {
            gone = true;
        }
        boolean noSetting = true;
        for (java.lang.reflect.Field f : PunishConfig.class.getFields()) if (f.getName().toLowerCase().contains("fullbright")) noSetting = false;
        Path cfgFile = dir.resolveSibling("old-config.json");
        Files.writeString(cfgFile, "{\"data\":4,\"fullbright\":true,\"keyFullbright\":70,\"prefixPunish\":\"&c&l[Выдать]\",\"rules\":[{\"id\":\"4.6\",\"title\":\"мат\",\"description\":\"мат\",\"actions\":[]}]}");
        PunishConfig old = PunishConfig.load(cfgFile);
        Files.deleteIfExists(cfgFile);
        check("полная яркость убрана из мода; старый файл настроек, где она была включена, читается без ошибок", gone && noSetting && old.prefixPunish.equals("&c&l[Выдать]"), "");
        PunishClient.CONFIG = null;
        Files.deleteIfExists(today);
    }
}
