package net.favouritefriends.punish;

import java.lang.reflect.Method;

public final class PunishConfigDefaultsSmoke {
    private static void check(String name, boolean ok) {
        if (!ok) throw new AssertionError(name);
        System.out.println("PASS " + name);
    }

    public static void main(String[] args) throws Exception {
        PunishConfig defaults = PunishConfig.createDefault();
        check("schema data is version 5", defaults.data == 5);
        check("four rules per column", defaults.rulesPerColumn == 4);
        check("editor starts at page 4", defaults.overlayPage == 4);
        check("four rules per editor page", defaults.rulesPerPage == 4);
        check("freeze chat on focus", defaults.freezeChatOnFocus);
        check("time calculator disabled", !defaults.timeCalc);
        check("rules answer disabled", !defaults.rulesAnswers);
        check("sound on violation disabled", !defaults.alertSound);
        check("HUD coordinates disabled", !defaults.hudCoords);
        check("watch list disabled", !defaults.watchEnabled);
        check("watch chat disabled", !defaults.watchChat);
        check("clan tag disabled", !defaults.hudClanTag);
        check("nickname hex default", "#0DFF00".equals(defaults.chatColorNickHex));
        check("auto solve disabled", !defaults.autoSolveExamples);

        PunishConfig old = PunishConfig.createDefault();
        old.data = 4;
        old.rulesPerColumn = 2;
        old.rulesPerPage = 6;
        old.overlayPage = 0;
        old.freezeChatOnFocus = false;
        old.timeCalc = true;
        old.rulesAnswers = true;
        old.alertSound = true;
        old.hudCoords = true;
        old.watchEnabled = true;
        old.watchChat = true;
        old.hudClanTag = true;
        old.chatColorNickHex = "#55FF55";
        // Эти значения отличаются от прежних дефолтов и должны сохраниться.
        old.rmbOnPlayer = true;
        old.colorAbuse = true;
        old.hudPingTps = false;
        Method migrate = PunishConfig.class.getDeclaredMethod("migrateRequestedDefaults", PunishConfig.class);
        migrate.setAccessible(true);
        migrate.invoke(null, old);
        check("old default columns migrated", old.rulesPerColumn == 4);
        check("old default page size migrated", old.rulesPerPage == 4);
        check("old default page migrated", old.overlayPage == 4);
        check("old focus setting migrated", old.freezeChatOnFocus);
        check("old time calculator migrated", !old.timeCalc);
        check("old rule-answer setting migrated", !old.rulesAnswers);
        check("old alert sound migrated", !old.alertSound);
        check("old coords setting migrated", !old.hudCoords);
        check("old watch settings migrated", !old.watchEnabled && !old.watchChat);
        check("old clan HUD migrated", !old.hudClanTag);
        check("old nickname color migrated", "#0DFF00".equals(old.chatColorNickHex));
        check("custom right-click choice preserved", old.rmbOnPlayer);
        check("custom color-abuse choice preserved", old.colorAbuse);
        check("custom ping HUD choice preserved", !old.hudPingTps);
        System.out.println("ALL CONFIG DEFAULT TESTS PASSED");
    }
}
