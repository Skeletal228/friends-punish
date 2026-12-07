package audit;

import net.favouritefriends.punish.ChatHooks;
import net.favouritefriends.punish.ChatPatches;
import net.favouritefriends.punish.ChatSearch;
import net.favouritefriends.punish.PunishClient;
import net.favouritefriends.punish.PunishConfig;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static audit.Harness.cachedLines;
import static audit.Harness.check;
import static audit.Harness.clipboard;
import static audit.Harness.lines;
import static audit.Harness.messages;
import static audit.Harness.say;
import static audit.Harness.text;

/**
 * Выключатель «Функции ChatPatches». Чат здесь настоящий — класс игры с врезками мода;
 * сообщения приходят в него тем же путём, что и с сервера.
 */
final class Patches {
    private static final Pattern TIMED = Pattern.compile("^\\[\\d\\d:\\d\\d:\\d\\d] .*", Pattern.DOTALL);
    /** Высота экрана, под которую считаются клики мышью. */
    private static final int SCREEN_H = 240;

    static PunishConfig cfg(boolean on) {
        PunishConfig c = PunishConfig.createDefault();
        c.chatPatches = on;
        return c;
    }

    /** Переключить галочку так же, как это делает окно настроек. */
    static void turn(boolean on) {
        PunishClient.CONFIG.chatPatches = on;
        ChatPatches.apply();
    }

    /** Экран чата: настоящий класс игры с врезками мода, без окна и мира. */
    static ChatScreen screen() throws Exception {
        ChatScreen s = Harness.alloc(ChatScreen.class);
        Harness.set(s, Screen.class, "minecraft", Harness.mc);
        Harness.set(s, Screen.class, "font", Harness.get(Harness.mc, net.minecraft.client.Minecraft.class, "font"));
        Harness.set(s, Screen.class, "children", new ArrayList<>());
        Harness.set(s, Screen.class, "narratables", new ArrayList<>());
        Harness.set(s, Screen.class, "renderables", new ArrayList<>());
        s.width = 480;
        s.height = SCREEN_H;
        return s;
    }

    /** Экран чата открылся: отрабатывает врезка мода, которая ставит поле поиска. Возвращает это поле (или null). */
    static Object openSearch(ChatScreen s) throws Exception {
        Method add = Harness.methodLike(ChatScreen.class, "friendsPunish$addSearch");
        add.invoke(s, new CallbackInfo("init", false));
        Field box = Harness.fieldLike(ChatScreen.class, "friendsPunish$search");
        return box.get(s);
    }

    /** Правая кнопка мыши по нижней строке чата. true — мод забрал клик себе (скопировал сообщение). */
    static boolean rightClick(ChatScreen s) throws Exception {
        Method copy = Harness.methodLike(ChatScreen.class, "friendsPunish$copyMessage");
        CallbackInfoReturnable<Boolean> cir = new CallbackInfoReturnable<>("mouseClicked", true);
        // низ чата на 40 выше низа экрана; курсор — на самой нижней строке
        copy.invoke(s, new MouseButtonEvent(30.0, SCREEN_H - 40 - 3.0,
                new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT, 0)), false, cir);
        return cir.isCancelled();
    }

    static String flashNote = "";

    /**
     * Нарушение в чате загорелось красным и через секунду погасло, а чат в это время открыт и пролистан вверх.
     * true — строка вернулась к обычному виду, а чат остался пролистан туда же.
     */
    static boolean flash(ChatComponent chat) throws Exception {
        chat.clearMessages(false);
        PunishClient.CONFIG.alertFlashSeconds = 1;
        for (int i = 1; i <= 60; i++) say("строка " + i);
        net.minecraft.network.chat.Component plain = net.minecraft.network.chat.Component.literal("[G] [Игрок] Vasya_2010 → нарушение");
        net.minecraft.network.chat.Component red = net.minecraft.network.chat.Component.literal("[G] [Игрок] Vasya_2010 → нарушение")
                .withStyle(net.minecraft.ChatFormatting.RED);
        net.favouritefriends.punish.ChatHighlight.schedule(red, plain);
        chat.addServerSystemMessage(red);
        for (int i = 1; i <= 10; i++) say("после " + i);
        Harness.chatOpen(true);
        chat.scrollChat(20);
        int was = Harness.scrolled();
        int linesWas = lines().size();
        boolean redNow = net.favouritefriends.punish.ChatHighlight.plain(messages().get(10).content()) != messages().get(10).content();
        Thread.sleep(1150);
        net.favouritefriends.punish.ChatHighlight.tick();
        int now = Harness.scrolled();
        String shown = net.favouritefriends.punish.ChatCompact.withoutExtras(text(10));
        boolean calm = net.favouritefriends.punish.ChatHighlight.plain(messages().get(10).content()) == messages().get(10).content()
                && shown.equals("[G] [Игрок] Vasya_2010 → нарушение");
        Harness.chatOpen(false);
        chat.resetChatScroll();
        flashNote = "пролистан на " + was + " строк, после гашения на " + now + "; строк на экране " + linesWas + " → " + lines().size()
                + "; горела=" + redNow + ", погасла=" + calm;
        return was == 20 && now == 20 && linesWas == 71 && lines().size() == 71 && redNow && calm;
    }

    /** Строки боковой колонки настроек по порядку: галочки («[x] подпись») и кнопки. */
    static List<String> rows(io.wispforest.owo.ui.container.FlowLayout side) {
        List<String> out = new ArrayList<>();
        for (io.wispforest.owo.ui.core.UIComponent c : side.children()) {
            if (c instanceof io.wispforest.owo.ui.component.SmallCheckboxComponent cb) out.add((cb.checked() ? "[x] " : "[ ] ") + cb.label().getString());
            else if (c instanceof io.wispforest.owo.ui.component.ButtonComponent b) out.add("(кнопка) " + b.getMessage().getString());
        }
        return out;
    }

    static io.wispforest.owo.ui.component.SmallCheckboxComponent checkbox(io.wispforest.owo.ui.container.FlowLayout side, String label) {
        for (io.wispforest.owo.ui.core.UIComponent c : side.children()) {
            if (c instanceof io.wispforest.owo.ui.component.SmallCheckboxComponent cb && cb.label().getString().equals(label)) return cb;
        }
        return null;
    }

    static void run() throws Exception {
        System.out.println("P: выключатель «Функции ChatPatches»");
        ChatComponent chat = Harness.chat();
        List<String> why = new ArrayList<>();

        // ---------- по умолчанию выключено, в том числе у того, кто обновился ----------
        Path dir = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir();
        Files.createDirectories(dir);
        Path old = dir.resolve("old-settings.json");
        Files.writeString(old, "{\"data\":4,\"chatKeep\":true,\"chatKeepDays\":93,\"chatTime\":true,\"chatCompact\":true,"
                + "\"prefixPunish\":\"&c&l[Выдать]\",\"rules\":[{\"id\":\"4.6\",\"title\":\"мат\",\"description\":\"мат\",\"actions\":[]}]}");
        PunishConfig loaded = PunishConfig.load(old);
        boolean oldOff = !loaded.chatPatches && loaded.chatKeep && loaded.chatTime && loaded.chatCompact && loaded.chatKeepDays == 93
                && "&c&l[Выдать]".equals(loaded.prefixPunish);
        loaded.chatPatches = true;
        loaded.save(old);
        boolean remembered = PunishConfig.load(old).chatPatches;
        Files.deleteIfExists(old);
        check("по умолчанию выключено: и в новых настройках, и в старом файле настроек (остальные настройки в нём целы); включённая галочка запоминается",
                !new PunishConfig().chatPatches && !PunishConfig.createDefault().chatPatches && oldOff && remembered,
                "новые=" + PunishConfig.createDefault().chatPatches + " старый файл: выключено=" + oldOff + " после включения=" + remembered);
        PunishClient.CONFIG = null;
        check("настройки ещё не прочитаны — функции тоже выключены", !ChatPatches.on(), "");

        // =====================================================================
        //  ВЫКЛЮЧЕНО: чат как в игре без мода
        // =====================================================================
        PunishClient.CONFIG = cfg(false);
        ChatPatches.apply();
        chat.clearMessages(false);

        for (int i = 1; i <= 150; i++) say("строка " + i);
        check("выключено: чат хранит 100 последних сообщений, как в обычной игре (пришло 150)",
                messages().size() == 100 && lines().size() == 100 && text(0).equals("строка 150") && text(99).equals("строка 51"),
                "сообщений " + messages().size() + ", строк на экране " + lines().size() + ", новое «" + text(0) + "», самое старое «" + text(messages().size() - 1) + "»");
        check("выключено: мод не держит про запас строки чата", cachedLines() == 0, "в запасе " + cachedLines());

        say("одно и то же");
        say("одно и то же");
        say("одно и то же");
        check("выключено: перед сообщением нет времени, одинаковые сообщения не склеиваются в (x3)",
                text(0).equals("одно и то же") && text(1).equals("одно и то же") && text(2).equals("одно и то же") && text(3).equals("строка 150"),
                "«" + text(0) + "» / «" + text(1) + "» / «" + text(2) + "» / «" + text(3) + "»");

        // поле поиска и копирование правой кнопкой
        ChatScreen off = screen();
        Object offBox = openSearch(off);
        clipboard.clear();
        boolean took = rightClick(off);
        check("выключено: в окне чата нет поля поиска", offBox == null && off.children().isEmpty(), "поле=" + offBox + ", виджетов " + off.children().size());
        check("выключено: правая кнопка мыши по сообщению работает как в игре — мод её не перехватывает и ничего не копирует",
                !took && clipboard.isEmpty(), "перехватил=" + took + ", в буфере " + clipboard);

        // даже если запрос поиска откуда-то остался, сообщения не прячутся
        ChatSearch.set("нет такого текста");
        say("обычное сообщение");
        boolean top = text(0).equals("обычное сообщение") && lines().size() == 100
                && ((net.minecraft.client.multiplayer.chat.GuiMessage.Line) lines().get(0)).parent() == messages().get(0);
        ChatSearch.set("");
        check("выключено: поиск не работает и сообщения не прячет", top, "строк на экране " + lines().size() + ", сверху «" + text(0) + "»");

        // красная подсветка нарушения гаснет — чат, пролистанный вверх, остаётся на месте
        check("выключено: подсветка нарушения гаснет как раньше, пролистанный чат при этом не прыгает", flash(chat), flashNote);

        chat.clearMessages(true);
        check("выключено: при выходе с сервера чат стирается, как в обычной игре", messages().isEmpty() && lines().isEmpty(),
                "осталось сообщений " + messages().size());

        // =====================================================================
        //  ВКЛЮЧЕНО: всё как раньше
        // =====================================================================
        turn(true);
        for (int i = 1; i <= 150; i++) say("строка " + i);
        why.clear();
        for (int i = 0; i < messages().size(); i++) if (!TIMED.matcher(text(i)).matches()) why.add(text(i));
        check("включено: чат хранит больше 100 сообщений (пришло 150 — все на месте)",
                messages().size() == 150 && lines().size() == 150 && text(0).endsWith("] строка 150") && text(149).endsWith("] строка 1"),
                "сообщений " + messages().size() + ", строк на экране " + lines().size());
        check("включено: перед каждым сообщением стоит время [ЧЧ:ММ:СС]", why.isEmpty() && messages().size() == 150,
                why.isEmpty() ? text(0) : "без времени: " + why);

        say("одно и то же");
        say("одно и то же");
        say("одно и то же");
        check("включено: одинаковые сообщения подряд — одно со счётчиком (x3)",
                messages().size() == 151 && text(0).endsWith("] одно и то же (x3)") && text(1).endsWith("] строка 150"),
                "сообщений " + messages().size() + ", сверху «" + text(0) + "»");

        ChatScreen on = screen();
        Object onBox = openSearch(on);
        check("включено: в окне чата есть поле поиска", onBox != null && on.children().size() == 1 && on.children().get(0) == onBox,
                "поле=" + (onBox == null ? null : onBox.getClass().getSimpleName()) + ", виджетов " + on.children().size());
        ChatSearch.apply("строка 14");
        int hits = lines().size();
        ChatSearch.apply("");
        check("включено: поиск оставляет в чате только подходящие сообщения, пустой поиск возвращает все",
                hits == 11 && lines().size() == 151, "найдено " + hits + " (строка 14, 140–149), после сброса " + lines().size());
        clipboard.clear();
        took = rightClick(on);
        check("включено: правая кнопка мыши копирует сообщение — без времени и счётчика",
                took && clipboard.equals(List.of("одно и то же")), "перехватил=" + took + ", в буфере " + clipboard);

        check("включено: подсветка нарушения гаснет как раньше, пролистанный чат при этом не прыгает", flash(chat), flashNote);
        chat.clearMessages(false);
        for (int i = 1; i <= 151; i++) say("строка " + i);

        chat.clearMessages(true);
        int kept = messages().size();
        chat.clearMessages(false);
        check("включено: при выходе с сервера чат остаётся, F3+D стирает", kept == 151 && messages().isEmpty() && lines().isEmpty(),
                "после выхода " + kept + ", после F3+D " + messages().size());

        // свои галочки у времени и счётчика работают по-прежнему
        PunishClient.CONFIG.chatTime = false;
        say("без времени");
        say("без времени");
        boolean noTime = messages().size() == 1 && text(0).equals("без времени (x2)");
        PunishClient.CONFIG.chatTime = true;
        PunishClient.CONFIG.chatCompact = false;
        say("без счётчика");
        say("без счётчика");
        boolean noCount = messages().size() == 3 && text(0).endsWith("] без счётчика") && text(1).endsWith("] без счётчика");
        PunishClient.CONFIG.chatCompact = true;
        check("включено: время и счётчик по-прежнему выключаются своими галочками", noTime && noCount,
                "без времени=" + noTime + ", без счётчика=" + noCount + " («" + text(0) + "»)");

        // =====================================================================
        //  ПЕРЕКЛЮЧЕНИЕ ПРЯМО В ИГРЕ
        // =====================================================================
        chat.clearMessages(false);
        for (int i = 1; i <= 150; i++) say("строка " + i);
        ChatSearch.set("строка 15"); // поиск был открыт — после выключения он не должен ничего прятать
        turn(false);
        boolean cut = messages().size() == 100 && lines().size() == 100 && text(0).endsWith("] строка 150") && text(99).endsWith("] строка 51")
                && cachedLines() == 0 && !ChatSearch.isActive();
        String after = "сообщений " + messages().size() + ", строк " + lines().size() + ", в запасе " + cachedLines();
        say("после выключения");
        say("после выключения");
        check("выключили в игре: в чате остаются 100 последних сообщений, игру перезапускать не нужно",
                cut && messages().size() == 100, after + "; после двух новых сообщений " + messages().size());
        check("выключили в игре: новые сообщения приходят уже без времени и счётчика",
                text(0).equals("после выключения") && text(1).equals("после выключения") && text(2).endsWith("] строка 150"),
                "«" + text(0) + "» / «" + text(1) + "» / «" + text(2) + "»");

        turn(true);
        for (int i = 1; i <= 40; i++) say("снова " + i);
        say("снова 40");
        check("включили в игре: чат снова копится дальше 100 сообщений, время и счётчик вернулись",
                messages().size() == 140 && lines().size() == 140 && text(0).endsWith("] снова 40 (x2)") && TIMED.matcher(text(1)).matches()
                        && cachedLines() == 140,
                "сообщений " + messages().size() + ", строк " + lines().size() + ", сверху «" + text(0) + "»");

        check("чат игры умеет перестраиваться по команде мода (врезка на месте)", chat instanceof ChatHooks, chat.getClass().getName());

        // =====================================================================
        //  ОКНО НАСТРОЕК: галочка «Функции ChatPatches»
        // =====================================================================
        chat.clearMessages(false);
        Path cfgFile = PunishClient.configFile();
        Files.deleteIfExists(cfgFile);
        PunishClient.CONFIG = cfg(false);
        ChatPatches.apply();
        net.favouritefriends.punish.PunishEditScreen settings = Harness.alloc(net.favouritefriends.punish.PunishEditScreen.class);
        Harness.set(settings, net.favouritefriends.punish.PunishEditScreen.class, "boxes", new ArrayList<>());
        Harness.set(settings, net.favouritefriends.punish.PunishEditScreen.class, "pairs", new ArrayList<>());
        Harness.set(settings, net.favouritefriends.punish.PunishEditScreen.class, "giveAtOpen", "");
        Harness.set(settings, net.favouritefriends.punish.PunishEditScreen.class, "punishAtOpen", "");
        Method sidebar = Harness.method(net.favouritefriends.punish.PunishEditScreen.class, "sidebar", PunishConfig.class);

        io.wispforest.owo.ui.container.FlowLayout side = (io.wispforest.owo.ui.container.FlowLayout) sidebar.invoke(settings, PunishClient.CONFIG);
        List<String> offRows = rows(side);
        io.wispforest.owo.ui.component.SmallCheckboxComponent box = checkbox(side, "Функции ChatPatches");
        boolean hidden = !offRows.contains("[ ] Сохранять чат между запусками") && !offRows.contains("[x] Сохранять чат между запусками")
                && offRows.stream().noneMatch(r -> r.contains("Время перед сообщением") || r.contains("Одинаковые подряд") || r.contains("Хранить чат"));
        check("настройки: есть галочка «Функции ChatPatches», она снята; настройки времени, счётчика и сохранения чата под ней спрятаны",
                box != null && !box.checked() && offRows.contains("[ ] Функции ChatPatches") && hidden, offRows.toString());

        // ставим галочку — как кликом мыши
        for (int i = 1; i <= 120; i++) say("до включения " + i);
        int wasOff = messages().size();
        box.checked(true);
        say("после галочки");
        String savedOn = Files.exists(cfgFile) ? Files.readString(cfgFile) : "";
        boolean nowOn = PunishClient.CONFIG.chatPatches && ChatPatches.on() && savedOn.replace(" ", "").contains("\"chatPatches\":true");
        check("настройки: поставили галочку — функции включились сразу и это записано в файл настроек",
                wasOff == 100 && nowOn && messages().size() == 101 && text(0).endsWith("] после галочки"),
                "было сообщений " + wasOff + ", стало " + messages().size() + ", сверху «" + text(0) + "», в файле: " + savedOn.replace(" ", "").contains("\"chatPatches\":true"));

        side = (io.wispforest.owo.ui.container.FlowLayout) sidebar.invoke(settings, PunishClient.CONFIG);
        List<String> onRows = rows(side);
        int at = onRows.indexOf("[x] Функции ChatPatches");
        boolean under = at >= 0 && onRows.size() > at + 4
                && onRows.get(at + 1).equals("[x] Сохранять чат между запусками")
                && onRows.get(at + 2).equals("(кнопка) Хранить чат: 1 месяц")
                && onRows.get(at + 3).equals("[x] Время перед сообщением [ЧЧ:ММ:СС]")
                && onRows.get(at + 4).equals("[x] Одинаковые подряд — в одно (x2)");
        check("настройки: с галочкой под ней появляются свои настройки — сохранение чата, срок, время, счётчик", under,
                at < 0 ? onRows.toString() : onRows.subList(at, Math.min(onRows.size(), at + 5)).toString());

        // снимаем галочку
        for (int i = 1; i <= 60; i++) say("ещё " + i);
        int wasOn = messages().size();
        box = checkbox(side, "Функции ChatPatches");
        box.checked(false);
        String savedOff = Files.exists(cfgFile) ? Files.readString(cfgFile) : "";
        say("после снятия");
        check("настройки: сняли галочку — чат сразу как в обычной игре (100 сообщений, без времени), это записано в файл настроек",
                wasOn == 161 && !PunishClient.CONFIG.chatPatches && messages().size() == 100 && text(0).equals("после снятия")
                        && savedOff.replace(" ", "").contains("\"chatPatches\":false"),
                "было " + wasOn + ", стало " + messages().size() + ", сверху «" + text(0) + "»");
        Files.deleteIfExists(cfgFile);

        chat.clearMessages(false);
        PunishClient.CONFIG = null;
        ChatPatches.apply();
    }
}
