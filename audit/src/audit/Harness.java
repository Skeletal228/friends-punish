package audit;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.Bootstrap;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Общее для проверок: поддельная игра (только то, что нужно коду мода) и помощники. */
public final class Harness {
    static Unsafe U;
    static int pass = 0, fail = 0;
    static Minecraft mc;

    static void check(String name, boolean ok, String detail) {
        if (ok) { pass++; System.out.println("  PASS " + name + (detail == null || detail.isEmpty() ? "" : "  [" + detail + "]")); }
        else { fail++; System.out.println("  FAIL " + name + "  [" + detail + "]"); }
    }

    @SuppressWarnings("unchecked")
    static <T> T alloc(Class<T> c) throws Exception { return (T) U.allocateInstance(c); }
    static Field field(Class<?> c, String n) throws Exception { Field f = c.getDeclaredField(n); f.setAccessible(true); return f; }
    static void set(Object o, Class<?> c, String n, Object v) throws Exception { field(c, n).set(o, v); }
    static Object get(Object o, Class<?> c, String n) throws Exception { return field(c, n).get(o); }
    static Method method(Class<?> c, String n, Class<?>... t) throws Exception { Method m = c.getDeclaredMethod(n, t); m.setAccessible(true); return m; }

    static void boot() throws Exception {
        long t0 = System.nanoTime();
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        Field uf = Unsafe.class.getDeclaredField("theUnsafe");
        uf.setAccessible(true);
        U = (Unsafe) uf.get(null);
        mc = alloc(Minecraft.class);
        set(null, Minecraft.class, "instance", mc);
        System.out.println("SUITE: игра 26.3, загрузчик Fabric "
                + FabricLoader.getInstance().getModContainer("fabricloader").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("?")
                + ", мод " + FabricLoader.getInstance().getModContainer("friends_punish").map(m -> m.getMetadata().getVersion().getFriendlyString() + " из " + m.getOrigin()).orElse("?")
                + " (" + (System.nanoTime() - t0) / 1_000_000 + " мс)");
    }

    // ------------------------------------------------------------------
    //  Чат игры: настоящий ChatComponent с врезками мода, вокруг — только то, что ему нужно
    // ------------------------------------------------------------------

    static net.minecraft.client.gui.components.ChatComponent chat;
    /** Что «скопировано в буфер обмена» (настоящего буфера на стенде нет). */
    static final List<String> clipboard = new ArrayList<>();

    static class FakeClipboard extends com.mojang.blaze3d.platform.ClipboardManager {
        @Override public void setClipboard(String text) { clipboard.add(text); }
        @Override public String getClipboard() { return clipboard.isEmpty() ? "" : clipboard.get(clipboard.size() - 1); }
    }

    static Field fieldLike(Class<?> c, String part) throws Exception {
        for (Field f : c.getDeclaredFields()) if (f.getName().contains(part)) { f.setAccessible(true); return f; }
        throw new NoSuchFieldException(c.getName() + " ~ " + part);
    }

    static Method methodLike(Class<?> c, String part) throws Exception {
        for (Method m : c.getDeclaredMethods()) if (m.getName().contains(part)) { m.setAccessible(true); return m; }
        throw new NoSuchMethodException(c.getName() + " ~ " + part);
    }

    private static void option(Object options, String name, Object value) throws Exception {
        Object oi = alloc(net.minecraft.client.OptionInstance.class);
        set(oi, net.minecraft.client.OptionInstance.class, "value", value);
        set(options, net.minecraft.client.Options.class, name, oi);
    }

    /** Чат игры (один на весь прогон). */
    static net.minecraft.client.gui.components.ChatComponent chat() throws Exception {
        if (chat != null) return chat;
        Class<?> CC = net.minecraft.client.gui.components.ChatComponent.class;
        Object options = alloc(net.minecraft.client.Options.class);
        option(options, "chatWidth", 1.0);
        option(options, "chatScale", 1.0);
        option(options, "chatHeightFocused", 1.0);
        option(options, "chatHeightUnfocused", 0.44);
        option(options, "chatLineSpacing", 0.0);
        option(options, "chatOpacity", 1.0);
        option(options, "textBackgroundOpacity", 0.5);
        option(options, "chatDelay", 0.0);
        option(options, "chatColors", Boolean.TRUE);
        set(mc, Minecraft.class, "options", options);

        Object font = alloc(net.minecraft.client.gui.Font.class);
        set(font, net.minecraft.client.gui.Font.class, "splitter", new net.minecraft.client.StringSplitter((cp, st) -> 6f));
        set(mc, Minecraft.class, "font", font);
        set(mc, Minecraft.class, "fontFilterFishy", font);
        set(mc, Minecraft.class, "gameLoadFinished", true);

        Object keys = alloc(net.minecraft.client.KeyboardHandler.class);
        set(keys, net.minecraft.client.KeyboardHandler.class, "clipboardManager", new FakeClipboard());
        set(mc, Minecraft.class, "keyboardHandler", keys);

        net.minecraft.client.gui.components.ChatComponent c = alloc(net.minecraft.client.gui.components.ChatComponent.class);
        set(c, CC, "minecraft", mc);
        set(c, CC, "allMessages", new ArrayList<>());
        set(c, CC, "trimmedMessages", new ArrayList<>());
        set(c, CC, "messageDeletionQueue", new ArrayList<>());
        set(c, CC, "recentChat", new net.minecraft.util.ArrayListDeque<String>(100));
        Object history = alloc(net.minecraft.client.CommandHistory.class);
        set(history, net.minecraft.client.CommandHistory.class, "lastCommands", new net.minecraft.util.ArrayListDeque<String>(50));
        set(c, CC, "commandHistory", history);
        set(c, CC, "visibleMessageFilter", (java.util.function.Predicate<Object>) m -> true);
        fieldLike(CC, "friendsPunish$lines").set(c, new java.util.IdentityHashMap<>());
        fieldLike(CC, "friendsPunish$texts").set(c, new java.util.IdentityHashMap<>());
        fieldLike(CC, "friendsPunish$cacheWidth").set(c, -1);

        Object hud = alloc(net.minecraft.client.gui.Hud.class);
        set(hud, net.minecraft.client.gui.Hud.class, "chat", c);
        Object listener = alloc(net.minecraft.client.multiplayer.chat.ChatListener.class);
        set(listener, net.minecraft.client.multiplayer.chat.ChatListener.class, "delayedMessageQueue", new java.util.ArrayDeque<>());
        Object gui = alloc(net.minecraft.client.gui.Gui.class);
        set(gui, net.minecraft.client.gui.Gui.class, "minecraft", mc);
        set(gui, net.minecraft.client.gui.Gui.class, "hud", hud);
        set(gui, net.minecraft.client.gui.Gui.class, "chatListener", listener);
        set(mc, Minecraft.class, "gui", gui);
        chat = c;
        return c;
    }

    @SuppressWarnings("unchecked")
    static List<net.minecraft.client.multiplayer.chat.GuiMessage> messages() throws Exception {
        return (List<net.minecraft.client.multiplayer.chat.GuiMessage>) get(chat(), net.minecraft.client.gui.components.ChatComponent.class, "allMessages");
    }

    static List<?> lines() throws Exception {
        return (List<?>) get(chat(), net.minecraft.client.gui.components.ChatComponent.class, "trimmedMessages");
    }

    /** Сколько строк мод держит про запас (для длинной истории и поиска). */
    static int cachedLines() throws Exception {
        return ((java.util.Map<?, ?>) fieldLike(net.minecraft.client.gui.components.ChatComponent.class, "friendsPunish$lines").get(chat())).size();
    }

    /** Окно чата открыто (true) или закрыто: от этого зависит, держит ли игра пролистанный чат на месте. */
    static void chatOpen(boolean open) throws Exception {
        chat();
        Object gui = get(mc, Minecraft.class, "gui");
        set(gui, net.minecraft.client.gui.Gui.class, "screen", open ? alloc(net.minecraft.client.gui.screens.ChatScreen.class) : null);
    }

    /** На сколько строк чат пролистан вверх. */
    static int scrolled() throws Exception {
        return (Integer) get(chat(), net.minecraft.client.gui.components.ChatComponent.class, "chatScrollbarPos");
    }

    /** Сообщение пришло с сервера и встало в чат. */
    static void say(String text) throws Exception {
        chat().addServerSystemMessage(Component.literal(text));
    }

    /** Текст сообщения чата по номеру: 0 — самое новое. */
    static String text(int index) throws Exception {
        return messages().get(index).content().getString();
    }

    /** Кнопка сообщения: подпись, цвет, команда. */
    record Btn(String label, int color, boolean bold, String command) {
        @Override public String toString() { return label + "→" + command; }
    }

    /** Кнопки сообщения по порядку: куски с действием по клику, соседние куски одной кнопки склеены. */
    static List<Btn> buttons(Component c) {
        List<Btn> out = new ArrayList<>();
        Object[] cur = {null};
        StringBuilder label = new StringBuilder();
        Style[] st = {null};
        Runnable flush = () -> {
            if (cur[0] instanceof ClickEvent.RunCommand rc && label.length() > 0) {
                out.add(new Btn(label.toString(), st[0].getColor() == null ? -1 : st[0].getColor().getValue(), st[0].isBold(), rc.command()));
            }
            label.setLength(0);
        };
        c.visit((style, text) -> {
            ClickEvent ce = style.getClickEvent();
            boolean same = ce != null && ce.equals(cur[0]) && java.util.Objects.equals(style.getHoverEvent(), st[0] == null ? null : st[0].getHoverEvent());
            if (!same) {
                flush.run();
                cur[0] = ce;
                st[0] = style;
            }
            if (ce != null) label.append(text);
            return Optional.empty();
        }, Style.EMPTY);
        flush.run();
        return out;
    }
}
