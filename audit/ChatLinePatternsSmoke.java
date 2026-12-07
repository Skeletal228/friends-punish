import net.favouritefriends.punish.ChatLinePatterns;

/** Быстрая проверка трёх проблемных форматов без запуска Minecraft. */
public final class ChatLinePatternsSmoke {
    private static void eq(String label, String expected, String actual) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError(label + ": expected=" + expected + ", actual=" + actual);
        }
        System.out.println("PASS " + label + " -> " + actual);
    }
    private static void yes(String label, boolean actual) {
        if (!actual) throw new AssertionError(label + ": expected true");
        System.out.println("PASS " + label);
    }
    private static void no(String label, boolean actual) {
        if (actual) throw new AssertionError(label + ": expected false");
        System.out.println("PASS " + label);
    }
    public static void main(String[] args) {
        eq("anti-promo author", "Bvceg_228", ChatLinePatterns.promoNick(
                "[19:43:18] Игрок Bvceg_228 пытается пиариться: Голова Джека (Фильтр:АНТИ-UTF8) Название предмета [PLAYER_HEAD]"));
        eq("custom Unicode-prefix join", "SaShA30032013", ChatLinePatterns.joinNick(
                "[19:18:42] • Игрок [ʙлᴀдᴇлᴇц] SaShA30032013 вступил в наши ряды. Теперь мы сможем захватить весь мир!"));
        eq("standard join", "D0ctorDoom", ChatLinePatterns.joinNick(
                "• Игрок [Помощник] D0ctorDoom зашел на сервер."));
        eq("standard join prefix", "Помощник", ChatLinePatterns.joinPrefix(
                "• Игрок [Помощник] D0ctorDoom зашел на сервер."));
        eq("Unicode join prefix", "ʙлᴀдᴇлᴇц", ChatLinePatterns.joinPrefix(
                "[19:18:42] • Игрок [ʙлᴀдᴇлᴇц] SaShA30032013 вступил в наши ряды. Теперь мы сможем захватить весь мир!"));
        yes("economy CONSOLE exclusion", ChatLinePatterns.isEconomyConsoleLine(
                "[19:17:10] Экономика ▸ Вам начислено $5,000$ игроком CONSOLE. Баланс: $206,155,585.60$"));
        no("economy player line is not excluded", ChatLinePatterns.isEconomyConsoleLine(
                "[19:17:10] Экономика ▸ Вам начислено $5,000$ игроком D0ctorDoom."));
        eq("normal chat is not anti-promo", null, ChatLinePatterns.promoNick("Player: trying to advertise"));
        System.out.println("ALL CHAT-PATTERN CHECKS PASSED");
    }
}
