package net.favouritefriends.punish;

import net.favouritefriends.punish.mixin.ChatAccessor;
import net.favouritefriends.punish.mixin.GuiAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;

/**
 * Мост к чату для 26.3.
 *
 * В 1.21.11 было ChatBridge.chat().addMessage(...). В 26.3:
 *   • метод getChat() у Gui убран;
 *   • ChatComponent лежит в Hud (поле chat), а Hud — в Gui (поле hud);
 *   • addMessage переименован в addClientSystemMessage.
 *
 * Если чат недоступен (например, экран ещё не создан), сообщение уходит
 * игроку через sendSystemMessage — так строка не теряется.
 */
public final class ChatBridge {

    private ChatBridge() {
    }

    /** Чат клиента или null, если игра ещё не готова. */
    public static ChatComponent chat() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.gui == null) return null;
            ChatAccessor hud = (ChatAccessor) (Object) ((GuiAccessor) (Object) mc.gui).friendsPunish$hud();
            return hud == null ? null : hud.friendsPunish$chat();
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Добавить строку в чат (аналог старого addMessage). */
    public static void addMessage(Component message) {
        if (message == null) return;
        ChatComponent c = chat();
        if (c != null) {
            c.addClientSystemMessage(message);
            return;
        }
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.player != null) mc.player.sendSystemMessage(message);
        } catch (Throwable ignored) {
        }
    }

    /** 26.3: F1 (скрыть HUD) теперь живёт в Hud.isHidden(), а не в Options.hideGui. */
    public static boolean hudHidden() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.gui == null) return false;
            net.minecraft.client.gui.Hud hud = ((GuiAccessor) (Object) mc.gui).friendsPunish$hud();
            return hud != null && hud.isHidden();
        } catch (Throwable ignored) {
            return false;
        }
    }
}
