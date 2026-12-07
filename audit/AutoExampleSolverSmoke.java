import net.favouritefriends.punish.AutoExampleSolver;
import net.favouritefriends.punish.PunishClient;
import net.favouritefriends.punish.PunishConfig;

public final class AutoExampleSolverSmoke {
    private static void check(String name, boolean ok) {
        if (!ok) throw new AssertionError(name);
        System.out.println("PASS " + name);
    }

    public static void main(String[] args) {
        PunishClient.CONFIG = new PunishConfig();
        PunishClient.sent.clear();

        AutoExampleSolver.observe("[A] Chat Game — Решите пример: 556 + 123. Ответ напишите в чат.");
        check("disabled by default", PunishClient.sent.isEmpty());

        PunishClient.CONFIG.autoSolveExamples = true;
        AutoExampleSolver.observe("[A] Chat Game — Решите пример: 556 + 123. Ответ напишите в чат.");
        check("addition solved", PunishClient.sent.size() == 1 && "679".equals(PunishClient.sent.get(0)));

        AutoExampleSolver.observe("[A] Chat Game — Решите пример: 556 + 123. Ответ напишите в чат.");
        check("same challenge not sent twice", PunishClient.sent.size() == 1);

        AutoExampleSolver.reset();
        AutoExampleSolver.observe("[A] Chat Game — Решите пример: 100 - 25. Ответ напишите в чат.");
        check("subtraction solved", "75".equals(PunishClient.sent.get(1)));

        AutoExampleSolver.reset();
        AutoExampleSolver.observe("[A] Chat Game — Решите пример: 12 × 3. Ответ напишите в чат.");
        check("multiplication solved", "36".equals(PunishClient.sent.get(2)));

        AutoExampleSolver.reset();
        AutoExampleSolver.observe("[A] Chat Game — Решите пример: 20 / 6. Ответ напишите в чат.");
        check("non-integer division skipped", PunishClient.sent.size() == 3);

        AutoExampleSolver.reset();
        AutoExampleSolver.observe("Игрок пишет: Chat Game — Решите пример: 5 + 2. Ответ в чат");
        check("ordinary chat is ignored", PunishClient.sent.size() == 3);

        PunishClient.CONFIG.autoSolveExamples = false;
        AutoExampleSolver.reset();
        AutoExampleSolver.observe("[A] Chat Game — Решите пример: 9 + 1. Ответ напишите в чат.");
        check("disabled setting blocks send", PunishClient.sent.size() == 3);

        System.out.println("ALL AUTO-EXAMPLE TESTS PASSED");
    }
}
