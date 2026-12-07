package net.minecraft.client;
public final class Minecraft {
    private static final Minecraft INSTANCE = new Minecraft();
    public final Player player = new Player();
    public static Minecraft getInstance() { return INSTANCE; }
    public void execute(Runnable task) { task.run(); }
    public static final class Player {
        public final Connection connection = new Connection();
    }
    public static final class Connection {
        public void sendChat(String text) {
            net.favouritefriends.punish.PunishClient.sent.add(text);
        }
    }
}
