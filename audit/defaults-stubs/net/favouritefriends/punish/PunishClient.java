package net.favouritefriends.punish;
import net.minecraft.client.Minecraft;
import java.util.ArrayList;
import java.util.List;
public final class PunishClient {
    public static PunishConfig CONFIG;
    public static final List<String> sent = new ArrayList<>();
    public static void sendChatLine(Minecraft mc, String text) { sent.add(text); }
}
