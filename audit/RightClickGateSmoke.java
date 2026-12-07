package net.favouritefriends.punish;

/** Автономные проверки защиты ПКМ от ложного срабатывания при закрытии GUI. */
public final class RightClickGateSmoke {
    private static void check(String name, boolean actual, boolean expected) {
        if (actual != expected) throw new AssertionError(name + ": expected=" + expected + ", actual=" + actual);
        System.out.println("PASS " + name);
    }

    public static void main(String[] args) {
        RightClickGate gate = new RightClickGate();

        // Нажатие и удержание ПКМ, пока открыт инвентарь.
        check("GUI consumes held RMB", gate.shouldActivate(true, true, true, true), false);
        // Закрытие GUI при всё ещё зажатой кнопке не запускает меню.
        check("GUI close does not trigger", gate.shouldActivate(true, false, true, true), false);
        // Отпускание в игровом мире лишь сбрасывает состояние.
        check("release resets edge", gate.shouldActivate(false, false, true, true), false);
        // Следующее настоящее нажатие по игроку уже разрешено.
        check("new world click triggers", gate.shouldActivate(true, false, true, true), true);

        gate = new RightClickGate();
        check("title/menu click ignored", gate.shouldActivate(true, true, false, true), false);
        check("first tick after world load ignored", gate.shouldActivate(true, false, true, true), false);
        check("release after load ignored", gate.shouldActivate(false, false, true, true), false);
        check("click after world load works", gate.shouldActivate(true, false, true, true), true);

        gate = new RightClickGate();
        check("disabled feature tracks button", gate.shouldActivate(true, false, true, false), false);
        check("enabling while held does not fire", gate.shouldActivate(true, false, true, true), false);
        check("release while enabled does not fire", gate.shouldActivate(false, false, true, true), false);
        check("next press fires", gate.shouldActivate(true, false, true, true), true);
    }
}
