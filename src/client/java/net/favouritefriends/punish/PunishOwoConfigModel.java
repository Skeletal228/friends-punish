package net.favouritefriends.punish;

import io.wispforest.owo.config.annotation.Config;
import io.wispforest.owo.config.annotation.ExcludeFromScreen;
import io.wispforest.owo.config.annotation.SectionHeader;

/**
 * Дополнительные параметры модерации. Owo генерирует PunishOwoConfig-wrapper
 * и экран настроек из публичных полей этого класса.
 * Старый friends_punish.json с правилами наказаний остаётся отдельным.
 */
@Config(name = "friends_punish_moderation", wrapperName = "PunishOwoConfig")
public class PunishOwoConfigModel {

    @SectionHeader("section.trigger_words")
    public boolean triggerWordsEnabled = true;
    /** Старый список хранится для миграции, но не показывается как сырое поле. */
    @ExcludeFromScreen
    public String triggerWords = "";
    /** Старый общий цвет используется только при первичном переносе прежнего списка. */
    @ExcludeFromScreen
    public String triggerWordColor = "#FFFF55";
    /** Внутренний формат: Base64URL(слово)|#RRGGBB; редактируется через вкладку GUI. */
    @ExcludeFromScreen
    public String triggerWordEntries = "";
    /** Громкость колокольчика за совпадение триггер-слова: 0..100. */
    public int triggerSoundVolume = 100;

    @SectionHeader("section.chat")
    /** Управляется отдельной галочкой в редакторе Friends Punish. */
    @ExcludeFromScreen
    public boolean chatStackerEnabled = true;

    @SectionHeader("section.quick_copy")
    public boolean quickCopyEnabled = true;
    public boolean quickCopyMessageEnabled = true;

    @SectionHeader("section.quick_actions")
    public boolean quickActionsEnabled = true;
    /** %name% заменяется ником игрока. Shift+ЛКМ по нику — warn, Alt+ЛКМ — mute. */
    public String quickWarnTemplate = "/warn %name% ";
    public String quickMuteTemplate = "/mute %name% ";

    @SectionHeader("section.clean_chat")
    public boolean cleanChatEnabled = false;
    public boolean customChatFilterEnabled = false;
    /** Дополнительные строки для скрытия: одна фраза на строку или через запятую. */
    public String customHiddenLines = "";

    @SectionHeader("section.anti_caps")
    /** Учитывать капс в анализе нарушений; само сообщение при этом не перекрашивается. */
    public boolean antiCapsEnabled = true;
    public int antiCapsThreshold = 50;
    public int antiCapsMinLetters = 5;
    /** Старое поле сохранено для совместимости с прежними конфигами, но больше не используется. */
    @ExcludeFromScreen
    public String antiCapsColor = "#FFAA33";

    @SectionHeader("section.anti_spam")
    public boolean antiSpamEnabled = true;
    public int antiSpamRepeatCount = 3;
    public int antiSpamWindowSeconds = 5;

    @SectionHeader("section.evidence")
    public boolean autoScreenshotEnabled = false;
    public String screenshotDirectory = "screenshots/friends-punish";

    @SectionHeader("section.player_history")
    public boolean playerHistoryEnabled = true;
    public int playerHistoryMessages = 10;

    @SectionHeader("section.alt_detector")
    public boolean altDetectorEnabled = true;
    public int altSimilarityPercent = 80;
    public int altDetectorWindowSeconds = 120;

    @SectionHeader("section.quick_replies")
    public boolean quickRepliesEnabled = true;
    /** Формат: Подпись|текст ответа, одна команда на строку. */
    public String quickReplies = "Привет|Здравствуйте! Чем могу помочь?\nПравила|Пожалуйста, ознакомьтесь с правилами сервера.";

    @SectionHeader("section.bad_nickname")
    public boolean badNicknameEnabled = false;
    public String badNicknameRoots = "";
    public String badNicknameColor = "#FF5555";

    @SectionHeader("section.staff_chat")
    public boolean staffChatHighlightEnabled = true;
    public String staffChatKeywords = "[Админ-Чат],[Staff],[Модератор]";
    public String staffChatColor = "#66CCFF";

    @SectionHeader("section.extra_tools")
    public boolean linkDetectorEnabled = true;
    public boolean linkDetectorNotify = true;
    public String linkDetectorColor = "#FF8C42";
    public int linkAlertCooldownSeconds = 8;
    public boolean joinRaidDetectorEnabled = true;
    public int joinRaidThreshold = 5;
    public int joinRaidWindowSeconds = 10;
    public boolean watchLeaveAlertsEnabled = true;
    public boolean violationScoreEnabled = true;
    public int violationAlertThreshold = 3;
    public boolean playerNotesEnabled = true;

    @SectionHeader("section.safety")
    public boolean repeatPunishmentGuardEnabled = true;
    public int repeatPunishmentWindowSeconds = 5;
}
