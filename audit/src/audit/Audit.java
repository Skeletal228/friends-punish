package audit;

import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/**
 * Стенд: запускается загрузчиком Fabric до игры, гонит проверки и выходит.
 * Части: buttons — кнопки в строках чата и наказаний; logs — логи чата (оригинальный ник, без кнопок мода);
 * patches — выключатель «Функции ChatPatches»; store-off, store-keep, store-wipe — что происходит с
 * сохранённым чатом при запуске игры (каждую запускать отдельно: это три разных запуска игры).
 */
public class Audit implements PreLaunchEntrypoint {
    @Override
    public void onPreLaunch() {
        String suite = System.getProperty("audit.suite");
        if (suite != null) {
            try {
                Harness.boot();
                for (String part : suite.split(",")) {
                    try {
                        switch (part.trim()) {
                            case "buttons" -> Buttons.run();
                            case "logs" -> Logs.run();
                            case "patches" -> Patches.run();
                            // сохранённый чат при запуске игры: в каждом запуске стенда — один вариант настроек
                            case "store-off" -> Store.run("off");
                            case "store-keep" -> Store.run("keep");
                            case "store-wipe" -> Store.run("wipe");
                            default -> System.out.println("SUITE: нет такой части: " + part);
                        }
                    } catch (Throwable t) {
                        Harness.fail++;
                        System.out.println("  FAIL часть «" + part + "» упала: " + t);
                        t.printStackTrace(System.out);
                    }
                }
                System.out.println("SUITE DONE (" + suite + "): " + Harness.pass + " passed, " + Harness.fail + " failed");
            } catch (Throwable t) {
                System.out.println("SUITE CRASHED: " + t);
                t.printStackTrace(System.out);
            }
        }
        System.out.flush();
        Runtime.getRuntime().halt(0);
    }
}
