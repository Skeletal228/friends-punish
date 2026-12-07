package net.favouritefriends.punish;

public final class AntiCheatKickSmoke {
    private static void check(String sample, String expected) {
        String actual = PunishmentBroadcastParser.antiCheatKickTarget(sample);
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("Expected target " + expected + " but got " + actual + " for: " + sample);
        }
        System.out.println("PASS target " + actual + " from: " + sample);
    }

    public static void main(String[] args) {
        check("[18:42:26] [BAN] АнтиЧит ▸ Игрок xuilan кикнут по подозрению в использовании читов.", "xuilan");
        check("AntiCheat -> Player xuilan кикнут за использование читов", "xuilan");
        check("AntiCheat -> Player xuilan kicked by server", "xuilan");
        check("[BAN] Анти-чит: Игрок Player_77 кикнут", "Player_77");
        check("Игрок xuilan кикнул АнтиЧит", null);
        check("АнтиЧит ▸ Игрок xuilan зашёл на сервер", null);
        System.out.println("ALL ANTICHEAT KICK TESTS PASSED");
    }
}
