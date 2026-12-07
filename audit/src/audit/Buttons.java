package audit;

import net.favouritefriends.punish.PunishChat;
import net.favouritefriends.punish.PunishClient;
import net.favouritefriends.punish.PunishConfig;
import net.favouritefriends.punish.PunishExtraButtons;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import static audit.Harness.Btn;
import static audit.Harness.buttons;
import static audit.Harness.check;

/** Кнопки, которые мод ставит в строки чата и наказаний. */
final class Buttons {

    /** Как у игрока: в поле «Наказать» — красная [Выдать], жертва — [Раненный]. */
    static PunishConfig user() {
        PunishConfig c = PunishConfig.createDefault();
        c.prefixPunish = "&c&l[Выдать]";
        c.prefixVictim = "&e[Раненный]";
        return c;
    }

    static String show(Component c) {
        StringBuilder sb = new StringBuilder();
        for (Btn b : buttons(c)) sb.append(b).append("  ");
        return sb.toString().trim();
    }

    static Component deco(String line) {
        return PunishChat.decorate(Component.literal(line));
    }

    static String target(Component c, String label) {
        for (Btn b : buttons(c)) if (b.label().equals(label)) return b.command();
        return null;
    }

    static long count(Component c, String label) {
        return buttons(c).stream().filter(b -> b.label().equals(label)).count();
    }

    static final String[] HIST = {
            "- Vasya_Pupkin замучен модератором Moder_One 27.11.2026 12:30 [4.6] 1h",
            "- Vasya_Pupkin забанен хелпером Moder_One: [4.1] 3d",
            "- Vasya_Pupkin предупреждён модератором Moder_One [4.8]",
            "Модератор Moder_One забанил Vasya_Pupkin на 3 дня",
    };

    static void run() {
        System.out.println("B: кнопки в строках чата и наказаний");

        // врезки на месте — мод загрузился целиком
        List<String> names = new ArrayList<>();
        for (Method m : ChatComponent.class.getDeclaredMethods()) names.add(m.getName());
        for (Method m : ChatScreen.class.getDeclaredMethods()) names.add(m.getName());
        long hooks = names.stream().filter(n -> n.contains("friendsPunish$")).count();
        check("мод загрузился из папки mods, его врезки в чат на месте", hooks >= 16, "найдено " + hooks);

        // ---------- как в исходном моде (настройки по умолчанию) ----------
        PunishClient.CONFIG = PunishConfig.createDefault();
        StringBuilder bad = new StringBuilder();
        for (String line : HIST) {
            Component out = deco(line);
            String got = show(out);
            String want = "[Выдать]→mbopen Vasya_Pupkin  [По попе]→mbopen Moder_One  [Пощадить]→mbpardon " + (line.contains("замучен") ? "mute" : line.contains("предупрежд") ? "warn" : "ban") + " Vasya_Pupkin  [Раненый]→mbopen Vasya_Pupkin";
            if (!got.equals(want)) bad.append(line).append(" => ").append(got).append("; ");
        }
        check("настройки по умолчанию, строки /hist и объявления: [Выдать]=кого наказали, [По попе]=кто наказал, [Пощадить], [Раненый]=кого наказали — как в версии 1.21.11", bad.isEmpty(), bad.isEmpty() ? show(deco(HIST[0])) : bad.toString());
        check("по умолчанию, обычный чат: [Выдать] и [По попе] на автора", show(deco("[G] [Игрок] FrostStriker82 → кто дом сетнул")).equals("[Выдать]→mbopen FrostStriker82  [По попе]→mbopen FrostStriker82"), show(deco("[G] [Игрок] FrostStriker82 → кто дом сетнул")));

        // ---------- настройки игрока: «Наказать» подписана как «Выдать» ----------
        PunishClient.CONFIG = user();
        bad = new StringBuilder();
        for (String line : HIST) {
            Component out = deco(line);
            String give = target(out, "[Выдать]"), hurt = target(out, "[Раненный]");
            boolean ok = count(out, "[Выдать]") == 1 && "mbopen Moder_One".equals(give) && "mbopen Vasya_Pupkin".equals(hurt) && target(out, "[Пощадить]") != null && buttons(out).size() == 3;
            if (!ok) bad.append(line).append(" => ").append(show(out)).append("; ");
        }
        check("настройки игрока, /hist и /shist: [Выдать] открывает того, КТО наказал, [Раненный] — того, КОГО наказали (ники разные)", bad.isEmpty(), bad.isEmpty() ? show(deco(HIST[0])) : bad.toString());
        Component live = deco("[*] Администратор Console замутил zzz_44 на срок 20 мин. с причиной: 'Повторение однотипных сообщений'");
        check("объявление о наказании в чате: то же самое", "mbopen Console".equals(target(live, "[Выдать]")) && "mbopen zzz_44".equals(target(live, "[Раненный]")) && count(live, "[Выдать]") == 1, show(live));
        Component undo = deco("Vasya_Pupkin был разбанен Moder_One");
        check("снятие наказания: [Раненный]=с кого сняли, [Выдать]=кто снял", show(undo).equals("[Раненный]→mbopen Vasya_Pupkin  [Выдать]→mbopen Moder_One"), show(undo));
        Component chat = deco("[G] [Игрок] FrostStriker82 → кто дом сетнул");
        List<Btn> cb = buttons(chat);
        check("обычный чат: одна кнопка [Выдать] на автора, красная, как в настройках", cb.size() == 1 && cb.get(0).label().equals("[Выдать]") && cb.get(0).command().equals("mbopen FrostStriker82") && cb.get(0).color() == 0xFF5555 && cb.get(0).bold(), show(chat));
        Component word = deco("[L] [Игрок] LifeNether228 → можете пожалуйста выдать любой донат");
        cb = buttons(word);
        check("в сообщении есть слово «выдать» — кнопка та же самая", cb.size() == 1 && cb.get(0).color() == 0xFF5555 && cb.get(0).command().equals("mbopen LifeNether228"), show(word));
        PunishClient.CONFIG.prefixPunish = "&9[Выдать]";
        Component blue = deco(HIST[0]);
        check("сменили цвет кнопки в настройках — она меняется и в строках наказаний", buttons(blue).get(0).label().equals("[Выдать]") && buttons(blue).get(0).color() == 0x5555FF && buttons(blue).get(0).command().equals("mbopen Moder_One"), show(blue));
        PunishClient.CONFIG.prefixPunish = "&c&l[Выдать]";
        PunishClient.CONFIG.oldBanMenu = false;
        Component forcedOld = deco(HIST[0]);
        check("старое меню нельзя выключить: даже при oldBanMenu=false остаётся кнопка пострадавшего",
                target(forcedOld, "[Раненный]") != null && target(forcedOld, "[Пощадить]") != null,
                show(forcedOld));
        PunishClient.CONFIG.oldBanMenu = true;

        // ---------- изменённые display-nick: безопасное realname-действие ----------
        Component deathAlias = deco("~~_mollixxx_ покончил жизнь самоубийством.");
        check("системная строка с ~~ником предлагает /realname, а не наказание псевдонима",
                target(deathAlias, "[Зовут]") != null && target(deathAlias, "[Выдать]") == null,
                show(deathAlias));
        Component publicAlias = Component.literal("[G] [g] [Блейз] ~~princess → привет");
        check("Quick Actions не подставляет display-псевдоним как аккаунт, если источник не подтвердил реальный ник",
                PunishChat.resolveQuickActionNick(publicAlias) == null,
                String.valueOf(PunishChat.resolveQuickActionNick(publicAlias)));
        try {
            Method realname = PunishChat.class.getDeclaredMethod("tagWithRealnameLookup", String.class, String.class, Component.class);
            realname.setAccessible(true);
            Component knownAlias = (Component) realname.invoke(null, "RealAccount_1", "princess", Component.literal("[G] [g] [Блейз] ~~princess → привет"));
            check("если аккаунт достоверно известен, доступны и наказание по реальному имени, и /realname псевдонима",
                    "mbopen RealAccount_1".equals(target(knownAlias, "[Выдать]"))
                            && "realname princess".equals(target(knownAlias, "[Зовут]")), show(knownAlias));
            Component unknownAlias = (Component) realname.invoke(null, null, "princess", Component.literal("[G] [g] [Блейз] ~~princess → привет"));
            check("если аккаунт неизвестен, команда наказания по псевдониму отсутствует",
                    target(unknownAlias, "[Выдать]") == null && "realname princess".equals(target(unknownAlias, "[Зовут]")),
                    show(unknownAlias));
            Component sameDisplay = (Component) realname.invoke(null, "princess", "princess", Component.literal("[G] [g] [Блейз] ~~princess → привет"));
            check("если hover содержит только тот же псевдоним, кнопка наказания не добавляется",
                    target(sameDisplay, "[Выдать]") == null && "realname princess".equals(target(sameDisplay, "[Зовут]")),
                    show(sameDisplay));
            Component once = (Component) realname.invoke(null, null, "princess", Component.literal("[G] [g] [Блейз] ~~princess → привет"));
            Component twice = (Component) realname.invoke(null, null, "princess", once);
            check("повторная обработка строки не дублирует кнопку /realname",
                    count(twice, "[Зовут]") == 1, show(twice));
        } catch (Throwable error) {
            check("тест кнопки /realname для display-nick", false, error.toString());
        }

        // ---------- стрелки «↻» больше нет ----------
        for (PunishConfig cfg : new PunishConfig[] {PunishConfig.createDefault(), user()}) {
            PunishClient.CONFIG = cfg;
            boolean arrow = false;
            String where = "";
            String[] lines = {
                    HIST[0], HIST[1], HIST[2], HIST[3],
                    "Vasya_Pupkin замучен 15.11.2026 10:00 [4.6] 1d",
                    "Vasya_Pupkin забанен Модератором 14.11.2026 12:30 [4.1] 3d",
                    "Истекает через 2д 3ч",
            };
            for (String line : lines) {
                Component decorated = PunishChat.addSuspectButtonsAuto(deco(line));
                Component out = PunishExtraButtons.decorate(decorated, decorated.getString());
                if (out.getString().contains("\u21bb")) { arrow = true; where = line; }
            }
            check("стрелки «↻» у строк наказаний нет (" + (cfg.prefixPunish.contains("Выдать") ? "настройки игрока" : "по умолчанию") + ")", !arrow, where);
        }
        PunishClient.CONFIG = PunishConfig.createDefault();
        String[] heads = {"История наказаний Vasya_Pupkin [2/9]"};
        StringBuilder navs = new StringBuilder();
        boolean navOk = true;
        for (String h : heads) {
            Component header = PunishExtraButtons.decorate(Component.literal(h), h);
            String text = header.getString();
            navs.append("«").append(text).append("» ");
            navOk &= text.contains("<<") && text.contains(">>");
        }
        check("кнопки листания истории «<< >>» остались", navOk, navs.toString());
        PunishClient.CONFIG = null;
    }
}
