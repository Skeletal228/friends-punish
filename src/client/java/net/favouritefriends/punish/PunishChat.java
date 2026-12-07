package net.favouritefriends.punish;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.player.Player;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PunishChat {
	public static String lastPunisher = "";
	public static String lastVictim = "";
	public static String lastType = "";

	private static final int RX = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;
	private static final String MIX = "A-Za-z0-9_А-Яа-яЁёІіЇїЄєҐґ.~∼～˜⁓〜﹏✗✘✖✕×★☆✦✧❤♥-";
	private static final String NICK_CHARS = "A-Za-z0-9_А-Яа-яЁёІіЇїЄєҐґ";
	private static final String TDC = "~∼～˜⁓〜﹏";
	private static final String EXTRA = "✗✘✖✕×★☆✦✧❤♥";
	private static final String DISPLAY_CHARS = NICK_CHARS + TDC + EXTRA;
	private static final String ANY = "([" + TDC + "]{0,8}\\s*[\\p{L}0-9_]{1,32})";
	private static final String VERB = "(забанен[ао]?|замучен[ао]?|предупрежд[её]н[ао]?|кикнут[ао]?)(?![\\p{L}])";
	private static final String ROLE = "(?:донатером|модератором|хелпером|администратором|помощником|стаж[её]ром|гл\\.?\\s*модером|модером)";
	private static final Pattern HIST = Pattern.compile(
			"[-*•]?\\s*" + ANY + "\\s+" + VERB + "\\s+" + ROLE + "\\s+" + ANY, RX);
	private static final Pattern HIST_ANY = Pattern.compile(
			"[-*•]?\\s*" + ANY + "\\s+" + VERB + "\\s+\\S+\\s+" + ANY, RX);
	private static final Pattern HIST_SOLO = Pattern.compile(
			"[-*•]?\\s*([" + NICK_CHARS + "]{3,16})\\s+" + VERB, RX);
	private static final Pattern UNDO = Pattern.compile(
			"[-*•]?\\s*" + ANY + "\\s+был(?:а)?\\s+(разбанен[ао]?|размучен[ао]?)\\s+" + ANY, RX);
	private static final Pattern HIST_CANCEL = Pattern.compile(
			"[-*•]?\\s*" + ANY + "\\s+отменено предупреждение\\s+" + ANY, RX);
	private static final String STAFF_WORD = "(?:донатер(?:ом)?|модератор(?:ом)?|хелпер(?:ом)?|администратор(?:ом)?|гл\\.?\\s*модер(?:ом)?|модер(?:ом)?)";
	private static final String LN = "([" + TDC + "]{0,8}\\s*[A-Za-z0-9_А-Яа-яЁёІіЇїЄєҐґ.\\-]{1,16})";
	private static final Pattern KICK_INV = Pattern.compile(
			"Игрок[аоу]?\\s+" + ANY + "\\s+кикнул(?:а)?\\s+" + STAFF_WORD + "\\s+" + ANY, RX);
	private static final Pattern KICK_LOOSE = Pattern.compile(
			"Игрок[аоу]?\\s+" + ANY + "\\s+кикнул(?:а)?\\s+\\S{3,24}\\s+" + ANY, RX);
	private static final Pattern WARN_GIVE = Pattern.compile(
			STAFF_WORD + "\\s+" + LN + "\\s+выдал(?:а)?\\s+предупреждение\\s+" + LN, RX);
	private static final Pattern BAN_GIVE = Pattern.compile(
			STAFF_WORD + "\\s+" + LN + "\\s+забан(?:ил|ила)\\s+" + LN, RX);
	private static final Pattern MUTE_GIVE = Pattern.compile(
			STAFF_WORD + "\\s+" + LN + "\\s+замут(?:ил|ила)\\s+" + LN, RX);
	private static final Pattern SELF_PUNISH = Pattern.compile(
			"(?:тебя|вас)\\s+(забан(?:ил|ила)|замут(?:ил|ила)|кикнул(?:а)?)\\s+" + STAFF_WORD + "\\s+" + LN, RX);
	private static final Pattern SELF_WARN = Pattern.compile(
			"(?:тебе|вам)\\s+выдал(?:а)?\\s+предупреждение\\s+" + STAFF_WORD + "\\s+" + LN, RX);
	private static final Pattern CLAN_MUTE_NOTICE = Pattern.compile(
			"^\\s*[-*•]\\s*" + ANY + "\\s+замучен[ао]?\\s+" + ANY
					+ "\\s+в\\s+\\d{1,2}\\.\\d{1,2}\\.\\d{4}(?s:.*?)по\\s+причине\\b", RX);
	private static final Pattern MUTE_BLOCK = Pattern.compile(
			LN + "\\s+пытал(?:ся|ась|ось)\\s+написать,\\s*но\\s+замучен", RX);
	private static final Pattern CHAT_CLEARED = Pattern.compile(
			"Чат\\s+очищен\\s+игроком\\s+" + LN, RX);
	private static final Pattern UNWARN_TAKE = Pattern.compile(
			STAFF_WORD + "\\s+" + LN + "\\s+снял(?:а)?\\s+предупреждени[ея]\\s+с\\s+" + LN, RX);
	private static final Pattern UNMUTE_LIVE = Pattern.compile(
			STAFF_WORD + "\\s+" + LN + "\\s+размут(?:ил|ила)\\s+(?:игрока\\s+)?" + LN, RX);
	private static final Pattern UNBAN_LIVE = Pattern.compile(
			STAFF_WORD + "\\s+" + LN + "\\s+разбан(?:ил|ила)\\s+(?:игрока\\s+)?" + LN, RX);
	private static final Pattern UNDO_LOOSE = Pattern.compile(
			"(снял(?:а)?\\s+предупреждени[ея]\\s+с|размут(?:ил|ила)|разбан(?:ил|ила))(?![\\p{L}])", RX);
	private static final Pattern JAIL_HIST = Pattern.compile(
			"[-*•]?\\s*" + LN + "\\s+посажен[ао]?\\s+" + LN, RX);
	private static final Pattern JAIL_LIVE = Pattern.compile(
			"Игрок[ао]?\\s+" + LN + "\\s+посадил(?:а)?\\s+" + LN + "\\s+в\\s+тюрьм", RX);
	/** «~~Жертва был освобожден Стафф» — жертва перед глаголом, освободивший после. */
	private static final Pattern JAIL_RELEASE_PASSIVE = Pattern.compile(
			"[-*•]?\\s*" + ANY + "\\s+был(?:а|о)?\\s+освобожд[её]н[ао]?\\s+" + ANY, RX);
	/** «Игрок Стафф освободил игрока Жертва» / «Модератор Стафф освободил Жертва». */
	private static final Pattern JAIL_RELEASE_ACTIVE = Pattern.compile(
			"(?:Игрок[ао]?\\s+)?(?:" + STAFF_WORD + "\\s+)?" + LN
					+ "\\s+освободил(?:а|о)?\\s+(?:игрока\\s+)?" + LN, RX);
	private static final Pattern LIVE = Pattern.compile(
			ANY + "\\s+(забан(?:ил|ила)|замут(?:ил|ила)|кикнул(?:а)?)(?![\\p{L}])\\s+" + ANY, RX);
	/** Системное сообщение о самоубийстве игрока, например «Singur покончил жизнь самоубийством». */
	private static final Pattern SELF_DEATH = Pattern.compile(
			"^\\s*(?:Игрок\\s+)?([" + TDC + "]{0,8}\\s*[" + NICK_CHARS + "]{3,16})\\s+покончил(?:а)?\\s+жизнь\\s+самоубийством(?:\\b|[.!])?", RX);

	private static final Pattern NICK_RE = Pattern.compile(
			"(?<![\\p{L}0-9_])([" + NICK_CHARS + "]{3,16})(?![\\p{L}0-9_])", RX);
	private static final Pattern ARROW_NICK = Pattern.compile(
			"([" + NICK_CHARS + "]{3,16})\\s*(?:→|➜|➔|➡|»|⇒|->)", RX);
	private static final Pattern MIX_TOKEN = Pattern.compile("[" + MIX + "]{1,16}", RX);
	private static final Pattern WRITE_NICK = Pattern.compile(
			"(?:чтобы\\s+)?написать(?:\\s+игроку)?\\s+([" + MIX + "]{1,16})",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
	private static final Pattern CMD_NICK = Pattern.compile(
			"^/?+(?:minecraft:)?(?:msg|tell|w|whisper|m|realname|rname|seen|tpa|tpahere|mute|ban|warn|kick|inv|c)\\s+([" + NICK_CHARS + "]{3,16})",
			RX);
	private static final Pattern ALREADY = Pattern.compile("Наказать|По попе|Пощадить|Раненый|Зовут|Написать ответ|\\[Выдать\\]|\\[A\\]");
	/** Внутренний staff-канал не является обычным чатом для кнопок наказания. */
	private static final Pattern STAFF_CHAT_CHANNEL = Pattern.compile(
			"^\\s*\\[\\s*(?:(?:админ|админский|административный|admin|staff|служебный)\\s*[-‐‑–—]?\\s*(?:чат|chat)|ач|ac)\\s*]", RX);
	private static final Pattern ADMIN_CHAT_SPEAKER = Pattern.compile(
			"^(?:\\[[^\\]]{1,40}]\\s*)*([" + TDC + "]{1,8})?\\s*([^\\s:]{1,16})(?:\\s*\\[[^\\]]{1,40}])?\\s*(?::|：|->|→|➜|➔|▸)", RX);
	private static final Pattern CHAT_GAME_EXPR = Pattern.compile(
			"пример:\\s*(-?\\d+)\\s*([+\\-–—*×xх/])\\s*(-?\\d+)", RX);
	private static String lastCommand = null;
	/** «Список мутов (страница 2 из 7)» — листать << >>. */
	private static final Pattern LIST_HEAD = Pattern.compile(
			"Список\\s+([\\p{L}]{3,20}(?:\\s+[\\p{L}]{3,20})?)\\s*[\\[(]?\\s*страниц[\\p{L}]*\\s+(\\d{1,6})\\s+из\\s+(\\d{1,6})", RX);
	private static final Pattern HIST_HEAD = Pattern.compile(
			"Список наказаний,\\s*(полученных|выданных)\\s+игроком\\s+(\\S+?)\\s*\\(\\s*страница\\s+(\\d+)\\s+из\\s+(\\d+)\\s*\\)", RX);
	private static final String ARROW_ALT = "→|➜|➔|➡|»|⇒|->|⟶|↦|⇨|➢|▸|►|▶|⟹|➝|➞|➟|➠|—>|–>|−>";
	private static final Pattern ARROW_RE = Pattern.compile(ARROW_ALT);
	private static final Pattern PM = Pattern.compile(
			"\\[\\s*(?:[" + TDC + "]{1,8})?\\s*\\(?\\s*([" + DISPLAY_CHARS + "]{1,16})\\s*\\)?\\s*(?:" + ARROW_ALT + ")\\s*(?:[" + TDC + "]{0,8})?\\s*\\(?\\s*([" + DISPLAY_CHARS + "]{1,16})\\s*\\)?\\s*]", RX);
	private static final Pattern PM_LOOSE = Pattern.compile(
			"(?:[" + TDC + "]{1,8})?\\s*\\(?\\s*([" + DISPLAY_CHARS + "]{1,16})\\s*\\)?\\s*(?:" + ARROW_ALT + ")\\s*(?:[" + TDC + "]{0,8})?\\s*\\(?\\s*([" + DISPLAY_CHARS + "]{1,16})\\s*\\)?", RX);
	private static final Pattern LS_CH = Pattern.compile("^\\[\\d{1,2}](?![:\\d])");
	private static final Pattern LICHNY_BRACK = Pattern.compile("\\[([^\\]]{1,80})][^\\[]{0,16}личн", RX);
	private static final Pattern SERVER_PM_HEAD = Pattern.compile("\\|\\s*\\[SS]\\s*\\|\\s*\\[([^\\]]{1,80})]", RX);
	private static final Pattern RETURNED = Pattern.compile(
			"(?:\\|\\s*)?(~~)?([" + NICK_CHARS + "]{3,16})\\s+вернул(?:ся|ась)", RX);
	private static final Pattern CLAN_SPEAKER = Pattern.compile(
			"\\[(?:G|L|P|I|!|g|l|ɢ|ʟ|Ｇ|Ｌ)]\\s*(?:\\([^)]{0,28}\\)\\s*|\\[[^\\]]{0,28}]\\s*|~~|❤|♥)*\\s*(~~)?([^\\s\\[\\]()→➜➡»]{1,16})\\s*(?:→|➜|➔|➡|»|⇒|->)", RX);
	private static final Pattern BEFORE_ARROW = Pattern.compile(
			"(~~)?([^\\s\\[\\]()→➜➡»]{1,32})\\s*(?:→|➜|➔|➡|»|⇒|->)");
	private static final Pattern BEFORE_MOTTO = Pattern.compile(
			"(~~)?([" + NICK_CHARS + "]{3,16})\\s+Правила\\s+превыше", RX);
	private static final Pattern NICK_SUFFIX_ARROW = Pattern.compile(
			"(~~)?([" + NICK_CHARS + "]{2,16})(?:\\s+(?!→|➜|->)\\S+){0,5}\\s*(?:→|➜|➔|➡|»|⇒|->)", RX);
	private static final Pattern AD_WRITER = Pattern.compile(
			"(?:Пишет|Написал(?:а)?|Author)\\s*[:：]?\\s*(~~)?([" + NICK_CHARS + "]{3,16})", RX);
	private static final Pattern CLAN_SAY = Pattern.compile(
			"КЛАН:\\s*(~~)?([^\\s:]{2,24})\\s*:", RX);
	/** CoreProtect summary rows: «TeMeRoK изменил minecraft:block ... 4h 2m назад». */
	private static final Pattern CO_MODIFY = Pattern.compile(
			"^\\s*(?:[" + TDC + "]{1,8}\\s*)?([" + NICK_CHARS + "]{1,16})\\s+"
					+ "(?:изменил(?:а|о)?|changed)\\s+.+?\\s+"
					+ "(?:\\d+(?:[.,]\\d+)?\\s*[A-Za-zА-Яа-яЁё]+\\s*){1,4}(?:назад|ago)\\s*$", RX);
	private static final Pattern CO_ACT = Pattern.compile(
			"(?:\\d+(?:[.,]\\d+)?\\s*/\\s*[smhd]|\\d+\\s*[smhd])\\s+(?:ago|назад)\\s*[+\\-–—]?\\s*(?:[" + TDC + "]{1,8})?([" + NICK_CHARS + "]{3,16})\\s+"
					+ "(?:broke|placed|killed|clicked|ate|created|destroyed|added|removed|interacted|threw|shot|"
					+ "spawned|dropped|picked|filled|signed|chatted|command|session|"
					+ "сломал(?:а|и)?|поставил(?:а|и)?|установил(?:а|и)?|убил(?:а|и)?|кликнул(?:а|и)?)",
			RX);

	/** Строка лога чата CoreProtect: «0.70/m ago - ник: текст». */
	private static final Pattern CP_LOG_ROW = Pattern.compile(
			"^\\s*\\d+(?:[.,]\\d+)?\\s*/\\s*[smhd]\\s+(?:ago|назад)\\s*[-–—]\\s*([" + NICK_CHARS + "]{3,16})\\s*:",
			RX);

	private static final Map<String, String> NICK_CACHE = new HashMap<>();
	private static final Map<UUID, String> UUID_ORIGINAL = new HashMap<>();
	private static final Map<UUID, String> LAST_TAB_NICK = new HashMap<>();
	private static final ThreadLocal<String> PACKET_NICK = new ThreadLocal<>();
	private static final ThreadLocal<UUID> PACKET_UUID = new ThreadLocal<>();
	private static long lastHarvestMs;
	private static long lastNoteMs;
	private static UUID lastNoteId;
	private static boolean nickDirty;
	private static boolean uuidDirty;
	private static long lastSaveMs;

	public static void setPacketNick(String n) {
		setPacketSender(null, n);
	}

	public static void setPacketSender(UUID id, String n) {
		if (n == null || n.isBlank()) PACKET_NICK.remove();
		else PACKET_NICK.set(n.trim());
		if (id == null) PACKET_UUID.remove();
		else PACKET_UUID.set(id);
	}

	public static void clearPacketNick() {
		PACKET_NICK.remove();
		PACKET_UUID.remove();
	}

	private static String packetNick() {
		return PACKET_NICK.get();
	}

	/** Только синтаксически корректное имя аккаунта из доверенного источника (пакет/клик /msg).
	 * Здесь намеренно нет JUNK: реальный игрок может называться так же, как клан или проект. */
	private static String trustedAccountNick(String raw) {
		if (raw == null) return null;
		String n = stripColors(raw).trim();
		if (n.length() < 1 || n.length() > 16) return null;
		if (!n.matches("[" + NICK_CHARS + "]{1,16}")) return null;
		return n;
	}

	/** Реальный отправитель текущего signed-chat пакета. Никаких старых ~~-кешей. */
	private static String localAccountNick() {
		try {
			Minecraft mc = Minecraft.getInstance();
			if (mc == null || mc.player == null) return null;
			return trustedAccountNick(stringify(call(mc.player.getGameProfile(), "name", "getName")));
		} catch (Throwable ignored) {}
		return null;
	}

	private static String packetAccountNick() {
		String direct = trustedAccountNick(packetNick());
		if (direct != null) return direct;
		UUID id = PACKET_UUID.get();
		if (id == null) return null;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return null;
		try {
			if (mc.getConnection() != null) {
				for (Object info : mc.getConnection().getOnlinePlayers()) {
					if (info == null) continue;
					Object gp = call(info, "getProfile", "profile", "getGameProfile", "gameProfile");
					if (!id.equals(gpUuid(gp)) && !id.equals(gpUuid(info))) continue;
					String name = trustedAccountNick(stringify(call(gp, "name", "getName")));
					if (name != null) return name;
				}
			}
		} catch (Throwable ignored) {}
		try {
			if (mc.level != null) {
				for (Player player : mc.level.players()) {
					if (player == null || !id.equals(gpUuid(player))) continue;
					String name = trustedAccountNick(stringify(call(player.getGameProfile(), "name", "getName")));
					if (name != null) return name;
				}
			}
		} catch (Throwable ignored) {}
		return null;
	}

	public static UUID uuidOf(Object o) {
		return gpUuid(o);
	}

	private static final Set<String> JUNK = words(
			"friends", "rules", "hist", "shist",
			"homes", "alts", "list", "warp", "spawn", "discord", "http", "https",
			"mute", "unmute", "ban", "unban", "warn", "unwarn", "kick", "doninfo",
			"gmc", "gms", "gamemode", "fly", "help", "msg", "tell", "realname",
			"mbopen", "mbpardon", "surv", "anarchy", "popope", "clan", "game",
			"chat", "player", "server", "click", "name", "nick", "shift",
			"venatrix", "case", "mine", "kit", "shop", "menu", "hub", "lobby",
			"nether", "world", "give", "open", "total", "info", "plus", "crafter",
			"flourishtotal", "join", "spleet", "spleef", "portal", "duel", "event", "start",
			"stop", "leave", "spec", "coreprotect", "terracotta",
			"bedwars", "skywars", "eggwars", "party", "пати", "duels", "дуэли"
	);
	private static final Set<String> RANK_JUNK = words(
			"легенда", "премиум", "владелец", "игрок", "опка", "блейз", "энигма",
			"хелпер", "модер", "модератор", "админ", "донатер", "антигрифер", "venatrix",
			"enigma", "premium", "legend", "owner", "helper", "admin", "sensei", "cromangal",
			"властелин", "властелина", "делюкс", "deluxe", "креатив", "creative",
			"стример", "streamer", "ютубер", "youtube",
			"император", "императрица", "emperor", "король", "королева", "герцог",
			"князь", "лорд", "lord", "титан", "titan", "консул", "сенатор",
			"элита", "elite", "vip", "mvp", "царь", "царица", "цезарь"
	);
	private static final Set<String> WORD_JUNK = words(
			"ник", "клан", "весь", "русский", "сам", "как", "что", "это", "для", "нет",
			"пишет", "объявление", "сервер", "чат", "всем", "сюда", "зачем", "робит",
			"не", "да", "ты", "он", "она", "они", "мы", "вы", "меня", "тебе",
			"правила", "превыше", "всего", "всего!", "игрока", "игроку", "игрок",
			"предупреждение", "предупреждения", "донатер", "причина",
			"изменен", "изменён", "изменено", "изменена", "сменил", "сменила", "новый",
			"есть", "сквад", "территория", "писать", "игроки", "владельцем", "владелец",
			"приоритете", "проводит", "набор", "новых", "квартиры", "прогуляться",
			"открылся", "можно", "своя", "лишь", "где", "текст", "антигриф", "пошлый",
			"песик", "участников", "вайб", "арбуз", "депрессии", "квартира", "тг",
			"приоритет", "территории",
			"личный", "телефон", "активен", "неактивен", "истёк", "истек",
			"дуэли", "дуэль", "дуель", "dual", "sumo", "набором", "победил",
			"spleef", "сплееф", "победитель",
			"bedwars", "skywars", "eggwars", "party", "пати", "duels",
			"разбанили", "разбанил", "разбанила", "забанили", "забанил", "забанила",
			"размутили", "размутил", "размутила", "замутили", "замутил", "замутила",
			"кикнули", "кикнул", "кикнула", "когда", "тебя",
			"снял", "сняла"
	);

	public static void remember(String punisher, String victim) {
		if (punisher != null && punisher.length() >= 3) lastPunisher = punisher;
		if (victim != null && victim.length() >= 3) lastVictim = victim;
	}

	/* --- какие пункты правил уже выдавались: нужно для ответа «за что бан» --- */
	private static final java.util.Map<String, String[]> lastRule =
			new java.util.concurrent.ConcurrentHashMap<>();
	private static final java.util.Map<String, Long> lastRuleAt =
			new java.util.concurrent.ConcurrentHashMap<>();

	/** Запомнить, что нику выдали пункт правила (id без скобок). */
	public static void rememberRule(String ruleId, String victim) {
		if (ruleId == null || victim == null) return;
		String id = ruleId.replace("[", "").replace("]", "").trim();
		if (id.isEmpty() || victim.length() < 3) return;
		lastRule.put(victim.toLowerCase(Locale.ROOT), new String[] {id, victim});
		lastRuleAt.put(victim.toLowerCase(Locale.ROOT), System.currentTimeMillis());
	}

	/** Пункт, который последним выдавали этому нику (за сутки). null — если не выдавали. */
	public static String lastRuleIdFor(String nick) {
		if (nick == null) return null;
		for (String w : nick.split("[^A-Za-z0-9_А-Яа-яЁёІіЇїЄєҐґ]+")) {
			if (w.length() < 3) continue;
			String key = w.toLowerCase(Locale.ROOT);
			String[] v = lastRule.get(key);
			if (v == null) continue;
			Long t = lastRuleAt.get(key);
			if (t != null && System.currentTimeMillis() - t > 86_400_000L) continue;
			return v[0];
		}
		return null;
	}

	public static void rememberDisplay(String display, String real) {
		rememberDisplay(display, real, true);
	}

	public static void rememberDisplayWeak(String display, String real) {
		rememberDisplay(display, real, false);
	}

	private static boolean hasCustomMarker(String s) {
		return s != null && !s.isEmpty() && TDC.indexOf(s.charAt(0)) >= 0;
	}

	private static boolean isAllTildes(String s) {
		if (s == null || s.isEmpty()) return false;
		for (int i = 0; i < s.length(); i++) {
			if (TDC.indexOf(s.charAt(i)) < 0) return false;
		}
		return true;
	}

	/** Публичная проверка «это похоже на ник» для других окон (например, истории чата). */
	public static boolean looksLikeNick(String s) {
		if (s == null || s.isBlank()) return false;
		return canBeNick(s) && !isBadNick(s) && !isServerTag(s.toLowerCase(Locale.ROOT));
	}

	/** Оригинальный ник, если в кэше известен ник с ~~; иначе null. */
	public static String originalIfKnown(String shown) {
		if (shown == null || shown.isBlank()) return null;
		String orig = cacheGet(shown);
		return orig == null || orig.isBlank() ? null : orig;
	}

	private static boolean canBeNick(String s) {
		if (s == null) return false;
		s = stripPretty(s);
		if (s.length() < 1 || s.length() > 16) return false;
		if ("-".equals(s)) return false;
		for (int i = 0; i < s.length(); i++) {
			char ch = s.charAt(i);
			if (ch == ' ' || ch == '[' || ch == ']' || ch == '(' || ch == ')' || ch == '{' || ch == '}'
					|| ch == '.' || ch == ',') return false;
		}
		if (isAllTildes(s)) return true;
		if (isBadNick(s)) return false;
		return cleanNick(s) != null || (s.length() >= 1 && s.matches("[" + DISPLAY_CHARS + "]+"));
	}

	private static void rememberDisplay(String display, String real, boolean strong) {
		/* Никогда не кешируем ~~ник → оригинал: ник может снять один игрок и взять другой. */
	}

	/** прдаd (латиница d) и прдад (кириллица д) — один ник в разных буквах. */
	private static String foldNick(String s) {
		if (s == null) return "";
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < s.length(); i++) {
			char ch = Character.toLowerCase(s.charAt(i));
			b.append(switch (ch) {
				case 'а' -> 'a';
				case 'е', 'ё' -> 'e';
				case 'о' -> 'o';
				case 'р' -> 'p';
				case 'с' -> 'c';
				case 'у' -> 'y';
				case 'х' -> 'x';
				case 'і' -> 'i';
				case 'д' -> 'd';
				case 'к' -> 'k';
				case 'м' -> 'm';
				case 'н' -> 'h';
				case 'т' -> 't';
				case 'в' -> 'b';
				default -> ch;
			});
		}
		return b.toString();
	}

	private static void cachePut(String shown, String real) {
		cachePut(shown, real, true);
	}

	private static void cachePut(String shown, String real, boolean strong) {
		/* ~~ник не пишем в кеш — иначе чужой оригинал после смены ника. */
	}

	public static void loadNickCache() {
		NICK_CACHE.clear();
		nickDirty = true;
		flushCaches(true);
		loadUuidCache();
	}

	private static void loadUuidCache() {
		Path f = uuidCacheFile();
		if (f == null || !Files.isRegularFile(f)) return;
		try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
			Map<?, ?> m = PunishConfig.GSON.fromJson(r, Map.class);
			if (m == null) return;
			for (Map.Entry<?, ?> e : m.entrySet()) {
				if (e.getKey() == null || e.getValue() == null) continue;
				try {
					UUID id = UUID.fromString(e.getKey().toString());
					String v = playerNick(e.getValue().toString());
					if (v != null && canBeNick(v)) UUID_ORIGINAL.put(id, v);
				} catch (Throwable ignored) {}
			}
		} catch (Throwable ignored) {}
	}

	private static void saveUuidCache() {
		uuidDirty = true;
		flushCaches(false);
	}

	private static void saveUuidCacheNow() {
		Path f = uuidCacheFile();
		if (f == null) return;
		try {
			if (f.getParent() != null) Files.createDirectories(f.getParent());
			Map<String, String> out = new HashMap<>();
			for (Map.Entry<UUID, String> e : UUID_ORIGINAL.entrySet()) {
				if (e.getKey() == null || e.getValue() == null) continue;
				out.put(e.getKey().toString(), e.getValue());
			}
			try (Writer w = Files.newBufferedWriter(f, StandardCharsets.UTF_8)) {
				PunishConfig.GSON.toJson(out, w);
			}
		} catch (Throwable ignored) {}
	}

	private static void flushCaches(boolean force) {
		long now = System.currentTimeMillis();
		if (!force && now - lastSaveMs < 4000) return;
		if (!nickDirty && !uuidDirty) return;
		lastSaveMs = now;
		if (nickDirty) {
			nickDirty = false;
			saveNickCacheNow();
		}
		if (uuidDirty) {
			uuidDirty = false;
			saveUuidCacheNow();
		}
	}

	private static Path uuidCacheFile() {
		try {
			return PunishClient.configFile().getParent().resolve("friends_uuids.json");
		} catch (Throwable t) {
			return null;
		}
	}

	private static void saveNickCache() {
		nickDirty = true;
		flushCaches(false);
	}

	private static void saveNickCacheNow() {
		Path f = nickCacheFile();
		if (f == null) return;
		try {
			if (f.getParent() != null) Files.createDirectories(f.getParent());
			try (Writer w = Files.newBufferedWriter(f, StandardCharsets.UTF_8)) {
				PunishConfig.GSON.toJson(NICK_CACHE, w);
			}
		} catch (Throwable ignored) {}
	}

	private static Path nickCacheFile() {
		try {
			return PunishClient.configFile().getParent().resolve("friends_nicks.json");
		} catch (Throwable t) {
			return null;
		}
	}

	private static String cacheGet(String shown) {
		return null;
	}

	public static String stripAmp(String raw) {
		if (raw == null) return "";
		String t = raw;
		while (t.startsWith("&") && t.length() >= 2) t = t.substring(2);
		return t;
	}

	private static final Pattern IS_REAL = Pattern.compile(
			"([" + DISPLAY_CHARS + ".\\-]{1,24})\\s+явля[\\p{L}]{0,8}ся\\s+([" + NICK_CHARS + "]{1,16})", RX);
	private static final Pattern TILDE_NICK = Pattern.compile(
			"[" + TDC + "]{2}\\s*[\\(\\[\\{<«【\\*\"']*\\s*([" + DISPLAY_CHARS + "]{1,16})\\s*[\\)\\]\\}>»】\\*\"']*", RX);
	private static final Pattern HAS_TILDE = Pattern.compile("[" + TDC + "]{1,}");
	private static final Pattern RANK_HOVER = Pattern.compile(
			"\\[[^\\]]{1,40}]\\s+(?:[" + TDC + "]{1,8})?([\\p{L}0-9_]{1,16})", RX);

	public static boolean shouldSkip(String plain) {
		learnRealname(plain);
		if (plain == null || plain.isBlank()) return true;
		if (isSystemNoticeLine(plain)) return true;
		if (ALREADY.matcher(plain).find()) return true;
		String p = plain.toLowerCase(Locale.ROOT);
		return p.contains("не найден") || p.contains("не найдено");
	}

	/**
	 * Строка пагинации CoreProtect: «[Выдать] Page 1/26 ▶ (1|2|3|…)».
	 * Сервер сам присылает [Выдать], но клиентская пагинация удобнее и работает
	 * при любом формате. Добавляем «<<» / «>>», если страниц больше одной.
	 */
	private static final Pattern CP_PAGE = Pattern.compile(
			"Page\\s+(\\d{1,5})\\s*/\\s*(\\d{1,5})", RX);

	/** Клик серверной кнопки страницы с нужным номером. */
	private static String clickCommandForPage(Component message, int page) {
		if (message == null || page < 1) return null;
		final String want = String.valueOf(page);
		final String[] found = {null};
		message.visit((style, text) -> {
			if (found[0] == null && text != null && text.trim().equals(want)) {
				ClickEvent ce = style.getClickEvent();
				// В 1.21.11 у ClickEvent нет getValue(): читаем конкретный тип.
				if (ce instanceof ClickEvent.RunCommand rc) {
					String v = rc.command();
					if (v != null && !v.isBlank()) found[0] = v.startsWith("/") ? v : "/" + v;
				} else if (ce instanceof ClickEvent.SuggestCommand sc) {
					String v = sc.command();
					if (v != null && !v.isBlank()) found[0] = v.startsWith("/") ? v : "/" + v;
				}
			}
			return java.util.Optional.empty();
		}, Style.EMPTY);
		return found[0];
	}

	private static Component decorateCorePage(Component message, String plain) {
		String s0 = stripColors(plain);
		Matcher m = CP_PAGE.matcher(s0);
		if (!m.find()) return message;
		int page;
		int last;
		try {
			page = Integer.parseInt(m.group(1));
			last = Integer.parseInt(m.group(2));
		} catch (Exception e) {
			return message;
		}
		if (last <= 1) return message;
		// Сервер уже сделал цифры страниц кликабельными. Берём ЕГО клик,
		// чтобы пагинация работала при любом формате команды CoreProtect.
		String prevCmd = clickCommandForPage(message, page - 1);
		String nextCmd = clickCommandForPage(message, page + 1);
		if (prevCmd == null && nextCmd == null) return message;
		MutableComponent out = Component.empty();
		if (prevCmd != null) {
			out.append(click("&9<<", prevCmd, "Страница " + (page - 1) + " из " + last));
			out.append(Component.literal(" "));
		}
		if (nextCmd != null) {
			out.append(click("&9>>", nextCmd, "Страница " + (page + 1) + " из " + last));
			out.append(Component.literal(" "));
		}
		out.append(message);
		return out;
	}

	private static Component decoratePagedList(Component message, String plain) {
		if (plain == null || message == null) return message;
		Component cp = decorateCorePage(message, plain);
		if (cp != message) return cp;
		Matcher m = LIST_HEAD.matcher(stripColors(plain));
		if (!m.find()) return message;
		String kind = m.group(1).toLowerCase(Locale.ROOT);
		int page;
		int lastPage;
		try {
			page = Integer.parseInt(m.group(2));
			lastPage = Integer.parseInt(m.group(3));
		} catch (Exception e) {
			return message;
		}
		if (page < 1 || lastPage < 1) return message;
		String cmd = pagedListCommand(kind);
		if (cmd == null || cmd.isBlank()) return message;
		MutableComponent out = Component.empty();
		boolean any = false;
		if (page > 1) {
			out.append(click("&9<<", cmd + " " + (page - 1), "Предыдущая страница " + (page - 1) + " из " + lastPage));
			out.append(Component.literal(" "));
			any = true;
		}
		if (page < lastPage) {
			out.append(click("&9>>", cmd + " " + (page + 1), "Следующая страница " + (page + 1) + " из " + lastPage));
			out.append(Component.literal(" "));
			any = true;
		}
		if (!any) return message;
		out.append(message);
		return out;
	}

	/** Последняя команда из чата — по ней и листаем (/c mutelist 2 → /c mutelist 3). */
	public static void setLastCommand(String cmd) {
		if (cmd == null || cmd.isBlank()) return;
		String c = cmd.trim();
		if (!c.startsWith("/")) return;
		lastCommand = c;
	}

	private static String pagedListCommand(String kind) {
		String last = lastCommand;
		if (last != null) {
			String base = last.trim().replaceAll("\\s+\\d{1,6}\\s*$", "").trim();
			String low = base.toLowerCase(Locale.ROOT);
			if (!low.isBlank() && listCommandMatches(kind, low)) return base;
		}
		return defaultListCommand(kind);
	}

	private static boolean listCommandMatches(String kind, String lowCmd) {
		if (kind.contains("посаж") || kind.contains("тюрьм") || kind.contains("джайл")) {
			return lowCmd.contains("jail") || lowCmd.contains("тюрьм") || lowCmd.contains("посад");
		}
		if (kind.contains("мут")) return lowCmd.contains("mut") || lowCmd.contains("мут");
		if (kind.contains("варн") || kind.contains("предупрежд")) {
			return lowCmd.contains("warn") || lowCmd.contains("варн") || lowCmd.contains("предупрежд");
		}
		if (kind.contains("бан")) return lowCmd.contains("ban") || lowCmd.contains("бан");
		return false;
	}

	private static String defaultListCommand(String kind) {
		if (kind.contains("посаж") || kind.contains("тюрьм") || kind.contains("джайл")) return "/jail list";
		if (kind.contains("мут")) return "/mutelist";
		if (kind.contains("варн") || kind.contains("предупрежд")) return "/warnlist";
		if (kind.contains("бан")) return "/banlist";
		return null;
	}

	private static Component decorateHistoryHeader(Component message, String plain) {
		if (plain == null || message == null) return message;
		Matcher m = HIST_HEAD.matcher(stripColors(plain));
		if (!m.find()) return message;
		String nick = m.group(2).replace("*", "").trim();
		while (nick.endsWith(":") || nick.endsWith(",") || nick.endsWith("]")) nick = nick.substring(0, nick.length() - 1);
		if (nick.isBlank() || isBadNick(nick)) return message;
		int now;
		int last;
		try {
			now = Integer.parseInt(m.group(3));
			last = Integer.parseInt(m.group(4));
		} catch (Exception e) {
			return message;
		}
		String cmd = m.group(1).toLowerCase(Locale.ROOT).contains("выдан") ? "shist" : "hist";
		MutableComponent out = Component.empty();
		boolean any = false;
		if (now > 1) {
			out.append(click("&9<<", cmd + " " + nick + " " + (now - 1), "Перелистнуть на " + (now - 1)));
			out.append(Component.literal(" "));
			any = true;
		}
		if (now < last) {
			out.append(click("&9>>", cmd + " " + nick + " " + (now + 1), "Перелистнуть на " + (now + 1)));
			out.append(Component.literal(" "));
			any = true;
		}
		if (!any) return message;
		out.append(message);
		return out;
	}

	private static Component decorateChatGame(Component message, String plain) {
		Integer ans = solveChatGame(plain);
		if (ans == null || message == null) return message;
		MutableComponent out = Component.empty();
		out.append(click("&a&l[A]", "mbanswer " + ans, "Написать ответ: " + ans));
		out.append(Component.literal(" "));
		out.append(message);
		return out;
	}

	private static Integer solveChatGame(String plain) {
		if (plain == null) return null;
		String s = stripColors(plain);
		String low = s.toLowerCase(Locale.ROOT);
		if (!low.contains("chat game") && !low.contains("chatgame")) return null;
		if (!low.contains("решите пример") && !low.contains("реши пример")) return null;
		Matcher m = CHAT_GAME_EXPR.matcher(s);
		if (!m.find()) return null;
		try {
			int a = Integer.parseInt(m.group(1));
			int b = Integer.parseInt(m.group(3).replace(".", ""));
			String op = m.group(2);
			if ("+".equals(op)) return a + b;
			if ("-".equals(op) || "–".equals(op) || "—".equals(op)) return a - b;
			if ("/".equals(op) && b != 0) return a / b;
			return a * b;
		} catch (Exception e) {
			return null;
		}
	}

	private static boolean isPlayerTalkLine(String plain) {
		if (isAdminChatPlayerLine(plain)) return true;
		if (isSystemNoticeLine(plain) || isStaffPunishBroadcast(plain)) return false;
		return isPublicChat(plain) || isPrivateFmt(plain) || isLsLine(plain) || isMeLine(plain);
	}

	/** ChatPatches ставит [18:41:39] в начало. Для типа строки его надо срезать. */
	private static String stripChatMeta(String s) {
		if (s == null) return "";
		s = stripColors(s);
		s = s.replaceFirst("^\\s*\\[\\d{1,2}:\\d{2}(?::\\d{2})?]\\s*", "");
		s = s.replaceFirst("^\\s*\\|\\s*", "");
		return s;
	}

	/** Админ-чат/служебный чат исключаем из обычного public-формата. */
	private static boolean isStaffChatLine(String plain) {
		if (plain == null) return false;
		String s = stripColors(plain).trim();
		s = s.replaceFirst("^\\s*\\|\\s*", "");
		s = s.replaceFirst("^\\s*\\[\\d{1,2}:\\d{2}(?::\\d{2})?]\\s*", "");
		s = s.replaceFirst("^\\s*\\|\\s*", "");
		s = s.replaceFirst("^\\s*\\[(?:G|L|g|l)]\\s*", "");
		return STAFF_CHAT_CHANNEL.matcher(s).find();
	}

	/** Имя отправителя именно в строке [Админ-Чат] ...: текст. */
	private static String[] adminChatSpeakerInfo(String plain) {
		if (!isStaffChatLine(plain)) return null;
		String s = stripChatMeta(plain);
		s = s.replaceFirst("^\\s*\\[(?:G|L|g|l)]\\s*", "");
		Matcher channel = STAFF_CHAT_CHANNEL.matcher(s);
		if (!channel.find()) return null;
		Matcher speaker = ADMIN_CHAT_SPEAKER.matcher(s.substring(channel.end()).trim());
		if (!speaker.find()) return null;
		String shown = stripPretty(speaker.group(2));
		if (shown.isBlank()) return null;
		return new String[] { shown, speaker.group(1) == null ? "" : "custom" };
	}

	private static boolean isAdminChatPlayerLine(String plain) {
		return adminChatSpeakerInfo(plain) != null;
	}

	private static Component decorateAdminChat(Component message, String plain) {
		String[] info = adminChatSpeakerInfo(plain);
		if (message == null || info == null) return message;
		String shown = info[0];
		if ("custom".equals(info[1])) {
			return tagRealname(shown, message);
		}
		String click = msgClickTargetForDisplay(message, shown);
		if (click != null) return tagOnly(click, message);
		String real = packetAccountNick();
		if (real == null) real = trustedAccountNick(shown);
		return real == null ? tagRealname(shown, message) : tagOnly(real, message);
	}

	/** Серверные сообщения с кликабельным ником, но не реплики игрока. */
	private static boolean isClanMuteNotice(String plain) {
		if (plain == null) return false;
		return CLAN_MUTE_NOTICE.matcher(stripChatMeta(plain)).find();
	}

	private static boolean isSystemNoticeLine(String plain) {
		if (plain == null) return false;
		if (isClanMuteNotice(plain)) return true;
		if (isStaffChatLine(plain)) return !isAdminChatPlayerLine(plain);
		String s = stripChatMeta(plain);
		String low = s.toLowerCase(Locale.ROOT);
		String header = headerBeforeArrow(s).toLowerCase(Locale.ROOT);
		if (header.contains("гаджет") && low.contains("недостаточно места")) return true;
		if ((header.contains("скорость полета") || header.contains("скорость полёта"))
				&& header.contains("установлена") && header.contains("для игрока")) return true;
		if (header.contains("режим игры") && header.contains("для игрока")) return true;
		boolean modeName = header.contains("выживание") || header.contains("творческий")
				|| header.contains("приключение") || header.contains("наблюдател")
				|| header.contains("survival") || header.contains("creative")
				|| header.contains("adventure") || header.contains("spectator");
		return modeName && header.contains("для игрока");
	}

	/**
	 * Как Tidinari ModerCommandPattern: «Донатер X забанил Y».
	 * Это не чат игрока — только [По попе][Пощадить][Раненый], никогда [Зовут].
	 */
	private static boolean isStaffPunishBroadcast(String plain) {
		if (plain == null || isStaffChatLine(plain) || isClanMuteNotice(plain)) return false;
		String s = stripChatMeta(plain);
		// В объявлении античита имя источника события (АнтиЧит) не является целью наказания.
		if (PunishmentBroadcastParser.antiCheatKickTarget(s) != null) return true;
		if (ARROW_RE.matcher(s).find()) return false;
		if (isPrivateFmt(plain)) return false;
		if (BAN_GIVE.matcher(s).find() || MUTE_GIVE.matcher(s).find() || WARN_GIVE.matcher(s).find()
				|| UNBAN_LIVE.matcher(s).find() || UNMUTE_LIVE.matcher(s).find()
				|| UNWARN_TAKE.matcher(s).find() || KICK_INV.matcher(s).find()
				|| KICK_LOOSE.matcher(s).find()) {
			return true;
		}
		/* Серверные уведомления «Тебя замутил/забанил...» и «Тебе выдал предупреждение...».
		   Это не реплики игрока, даже если в компоненте есть клики /msg. */
		if (SELF_PUNISH.matcher(s).find() || SELF_WARN.matcher(s).find()) return !isPublicChatRaw(plain);
		/* Снятие наказания и освобождение из тюрьмы — системные строки, не обычный чат. */
		if (JAIL_RELEASE_PASSIVE.matcher(s).find() || JAIL_RELEASE_ACTIVE.matcher(s).find()
				|| UNDO.matcher(s).find() || UNDO_LOOSE.matcher(s).find() || HIST_CANCEL.matcher(s).find()) {
			return !isPublicChatRaw(plain);
		}
		return false;
	}

	/** /me как в Tidinari 1.2.1: строка начинается с * */
	private static boolean isMeLine(String plain) {
		if (plain == null) return false;
		if (isPublicChat(plain) || isPrivateFmt(plain) || isLsLine(plain)) return false;
		String s = stripColors(plain).trim();
		s = s.replaceFirst("^\\s*\\[\\d{1,2}:\\d{2}(?::\\d{2})?]\\s*", "");
		s = s.replaceFirst("^\\s*\\|\\s*", "");
		return s.startsWith("*");
	}

	private static String meSpeaker(String plain) {
		if (plain == null) return null;
		String s = stripColors(plain);
		s = s.replaceFirst("^\\s*\\[\\d{1,2}:\\d{2}(?::\\d{2})?]\\s*", "");
		Matcher m = Pattern.compile("^\\s*\\*\\s*(?:[" + TDC + "]{1,8})?\\s*([\\p{L}0-9_" + TDC + EXTRA + "]{1,16})", RX).matcher(s);
		if (m.find() && !isBadNick(m.group(1))) return m.group(1);
		return nickFromTilde(plain);
	}

	private static boolean isNoTagLine(String plain) {
		if (plain == null) return true;
		if (isSystemNoticeLine(plain)) return true;
		String p = plain.toLowerCase(Locale.ROOT);
		if (p.contains("клан:")) return true;
		if (p.contains("автошахт")) return true;
		if (p.contains("шахта обновлена")) return true;
		if (p.contains("chat game") || p.contains("chatgame")) return true;
		if (p.contains("решите пример") || p.contains("реши пример")) return true;
		if (p.contains("награда:") || p.contains("награда ")) return true;
		if (p.contains("ответ напишите в чат")) return true;
		if (isPlayerTalkLine(plain)) {
			if (isPunishStatus(plain)) return true;
			return false;
		}
		if (p.contains("дуэл") || p.contains("/dual") || p.contains("/duel")) return true;
		if (p.contains("spleef") || p.contains("spleet") || p.contains("/spleef")) return true;
		if (p.contains("победитель:") || p.contains("развлекаться")) return true;
		if (p.contains("с набором") || p.contains("набором sumo")) return true;
		if (isMinigameOrPartyLine(plain)) return true;
		if (isPunishStatus(plain)) return true;
		return p.contains("убил игрока") || p.contains("убила игрока") || p.contains("убило игрока");
	}

	/** Мини-игры / пати — не чат игрока. В 1.21.4 Tidinari их не тегает (нет /msg). */
	private static boolean isMinigameOrPartyLine(String plain) {
		if (plain == null) return false;
		if (isPublicChat(plain) || isPrivateFmt(plain)) return false;
		String s = stripColors(plain);
		String p = s.toLowerCase(Locale.ROOT);
		p = p.replaceFirst("^\\s*\\[\\d{1,2}:\\d{2}(?::\\d{2})?]\\s*", "");
		p = p.replaceFirst("^\\s*\\[[*!]\\]\\s*", "");
		String first = p.split("\\s+", 2)[0];
		first = first.replaceAll("[^a-zа-яё0-9]", "");
		if (first.equals("bedwars") || first.equals("skywars") || first.equals("eggwars")
				|| first.equals("party") || first.equals("пати") || first.equals("spleef")
				|| first.equals("duels") || first.equals("дуэли") || first.equals("duel")) return true;
		if (p.contains("bedwar") || p.contains("skywar") || p.contains("eggwar")) return true;
		if (p.contains("прокачал улучшение") || p.contains("прокачаны до уровня")) return true;
		if (p.contains("убит игроком") || p.contains("был убит") || p.contains("была убита")) return true;
		if (p.contains("покинул игру") || p.contains("покинула игру") || p.contains("разрушил кровать")
				|| p.contains("разрушила кровать")) return true;
		if (p.contains("телепортация в лобби") || p.contains("уничтожена")) return true;
		if (p.contains("пишет:") && (p.startsWith("party") || p.startsWith("пати") || p.contains(" party "))) return true;
		return false;
	}

	private static boolean hasLichny(String s) {
		if (s == null || s.isBlank()) return false;
		return LICHNY_BRACK.matcher(stripColors(s)).find();
	}

	private static boolean isServerPm(String s) {
		if (s == null || s.isBlank()) return false;
		String p = stripColors(s);
		if (SERVER_PM_HEAD.matcher(p).find()) return true;
		String flat = p.replace(" ", "");
		if (flat.contains("|[SS]|[")) return true;
		return p.contains("[SS]") && p.contains("|") && ARROW_RE.matcher(p).find();
	}

	private static boolean isPrivateFmt(String s) {
		return hasLichny(s) || isServerPm(s);
	}

	private static String pmBracketInside(String plain) {
		if (plain == null) return null;
		String s = stripColors(plain);
		String inside = null;
		Matcher mark = LICHNY_BRACK.matcher(s);
		while (mark.find()) inside = mark.group(1);
		if (inside != null) return inside.trim();
		Matcher head = SERVER_PM_HEAD.matcher(s);
		while (head.find()) inside = head.group(1);
		return inside == null ? null : inside.trim();
	}

	/** MineBlaze /msg и socialspy: | [S5] | [ник -> ник] личный */
	private static String[] lichnyPair(String plain) {
		String inside = pmBracketInside(plain);
		if (inside == null || inside.isBlank()) return null;
		Matcher p = Pattern.compile(
				"^(?:[" + TDC + "]{1,8})?\\s*([" + DISPLAY_CHARS + "]{1,16})\\s*([^" + DISPLAY_CHARS + "\\s\\[\\]]+)\\s*(?:[" + TDC + "]{0,8})?\\s*([" + DISPLAY_CHARS + "]{1,16})\\s*$",
				RX).matcher(inside);
		if (p.find()) {
			String a = p.group(1);
			String b = p.group(3);
			if (a != null && !isBadNick(a)) return new String[] { a, b };
		}
		Matcher t = Pattern.compile("(?:[" + TDC + "]{1,8})?([" + DISPLAY_CHARS + "]{1,16})", RX).matcher(inside);
		String first = null;
		while (t.find()) {
			String g = t.group(1);
			if (g != null && !g.isBlank() && !isBadNick(g)) {
				if (first == null) first = g;
			}
		}
		return first == null ? null : new String[] { first, null };
	}

	/** ~~ник / кастомный ник — не оригинал аккаунта. */
	private static boolean looksCustomNick(String sender, String plain) {
		if (headerHasTilde(plain)) return true;
		if (sender != null && sender.indexOf('~') >= 0) return true;
		return sender != null && isNickname(sender, plain);
	}

	/** ЛС / личка / SS / /me с кастомным ником: всегда [Зовут], никогда [По попе]. Бан-строки — нет. */
	private static boolean lsCustomNick(String plain, String sender) {
		if (plain == null) return false;
		if (isStaffPunishBroadcast(plain)) return false;
		if (isPublicChat(plain)) return false;
		if (!isLsLine(plain) && !isPrivateFmt(plain) && !isMeLine(plain)) return false;
		if (looksCustomNick(sender, plain)) return true;
		if (sender == null || sender.isBlank()) {
			if (headerHasTilde(plain)) return true;
			return nickFromTilde(plain) != null;
		}
		return false;
	}

	/** Личка / socialspy: оригинал → [По попе], ~~ник → всегда [Зовут], даже если оригинал уже известен. */
	private static Component decoratePrivate(Component message, String plain) {
		if (isPublicChat(plain)) return message;
		String[] pair = lichnyPair(plain);
		String sender = pair != null ? pair[0] : findChatSpeaker(plain);
		if (sender == null || sender.isBlank()) return message;
		boolean tilde = looksCustomNick(sender, plain);
		String shown = stripPretty(sender);
		if (shown.isBlank() || isBadNick(shown)) return message;
		String orig = cacheGet(shown);
		if (orig == null) orig = findSpeakerOriginal(shown, message, plain);
		String click = msgClickOriginal(message);
		if (click != null && !sameNick(click, shown)) orig = click;
		if (tilde) {
			if (orig != null && !sameNick(orig, shown) && canBeNick(orig)) rememberDisplay(shown, orig);
			return tagRealname(shown, message);
		}
		if (orig == null) orig = menuNick(shown);
		if (orig == null) orig = shown;
		String target = pair != null ? pair[1] : null;
		if (target != null && !sameNick(shown, target) && sameNick(orig, target)) orig = shown;
		if (!sameNick(shown, orig)) rememberDisplay(shown, orig);
		return tagOnly(orig, message);
	}

	private static boolean isPunishStatus(String plain) {
		if (plain == null) return false;
		if (isPrivateFmt(plain) || isPublicChat(plain)) return false;
		String s = stripColors(plain);
		String p = s.toLowerCase(Locale.ROOT);
		if (p.contains("выдал") || p.contains("выдала") || p.contains("предупрежд")
				|| p.contains("замучен") || p.contains("забанен") || p.contains("кикнут")
				|| p.contains("кикнул") || p.contains("забанил") || p.contains("замутил")
				|| p.contains("размучен") || p.contains("разбанен") || p.contains("разбанил")
				|| p.contains("размутил") || p.contains("отменено")
				|| p.contains("посажен") || p.contains("пытался") || p.contains("донатер")
				|| p.contains("модер") || p.contains("хелпер") || p.contains("админ")) {
			return false;
		}
		boolean wrapTime = Pattern.compile("^\\s*\\d{1,2}:\\d{2}\\b").matcher(p).find();
		if (wrapTime && (p.contains("по причине") || p.contains("[активен]") || p.contains("(#"))) return true;
		if (Pattern.compile("^\\s*\\[\\d").matcher(s).find()
				&& (p.contains("[истек]") || p.contains("[истёк]") || p.contains("[активен]"))) return true;
		return false;
	}

	private static String[] parseIsReal(String plain) {
		if (plain == null) return null;
		String p = stripColors(plain).replaceAll("[" + TDC + "]+", "");
		Matcher m = IS_REAL.matcher(p);
		if (!m.find()) return null;
		String shown = m.group(1);
		String orig = playerNick(m.group(2));
		if (orig == null) orig = m.group(2);
		if (shown == null || orig == null) return null;
		rememberDisplay(shown, orig);
		return new String[] {shown, orig};
	}

	private static void learnRealname(String plain) {
		parseIsReal(plain);
		learnNickChange(plain, null);
	}

	private static boolean isNickChange(String plain) {
		if (plain == null) return false;
		String low = stripColors(plain).toLowerCase(Locale.ROOT);
		if (!low.contains("ник")) return false;
		return low.contains("измен") || low.contains("сменил") || low.contains("сменила") || low.contains("теперь ваш ник");
	}

	private static void learnNickChange(String plain, Component msg) {
		if (!isNickChange(plain)) return;
		String p = stripColors(plain);
		String newNick = nickFromTilde(p);
		if (newNick == null && msg != null) newNick = nickFromTilde(msg.getString());
		ArrayList<String> nicks = new ArrayList<>();
		Matcher mx = MIX_TOKEN.matcher(p);
		while (mx.find()) {
			String n = playerNick(mx.group());
			if (n == null || isBadNick(n) || !canBeNick(n)) continue;
			boolean dup = false;
			for (String x : nicks) if (sameNick(x, n)) { dup = true; break; }
			if (!dup) nicks.add(n);
		}
		if (newNick == null && !nicks.isEmpty()) newNick = nicks.get(nicks.size() - 1);
		String orig = null;
		if (msg != null) {
			orig = statsOriginalFromTree(msg, newNick == null ? "" : newNick);
			if (orig != null && newNick != null && sameNick(orig, newNick)) orig = null;
		}
		if (orig == null && newNick != null) orig = cacheGet(newNick);
		if ((orig == null || (newNick != null && sameNick(orig, newNick))) && newNick != null) {
			orig = originalByUuidOrTab(newNick);
		}
		for (String n : nicks) {
			if (newNick != null && sameNick(n, newNick)) continue;
			String cached = cacheGet(n);
			if (cached != null && (newNick == null || !sameNick(cached, newNick))) orig = cached;
		}
		if (newNick != null && orig != null && !sameNick(newNick, orig) && canBeNick(orig)) {
			rememberDisplay(newNick, orig);
		}
	}

	private static boolean isPublicChat(String plain) {
		if (plain == null) return false;
		if (isStaffPunishBroadcast(plain)) return false;
		return isPublicChatRaw(plain);
	}

	/** Без проверки бан-строки — иначе рекурсия. */
	private static boolean isPublicChatRaw(String plain) {
		if (plain == null || isStaffChatLine(plain)) return false;
		String s = stripChatMeta(plain);
		if (s.contains("[G]") || s.contains("[L]") || s.contains("[g]") || s.contains("[l]")) return true;
		if (s.contains("[ɢ]") || s.contains("[ʟ]") || s.contains("[Ｇ]") || s.contains("[Ｌ]")) return true;
		if (Pattern.compile("\\[\\s*[GgɢɡＧｇLlʟＬｌI!]\\s*]").matcher(s).find()) return true;
		if (isLsChannel(plain)) return false;
		if (s.contains("[SS]") || isServerPm(plain) || hasLichny(plain)) return false;
		return HAS_TILDE.matcher(s).find() && ARROW_RE.matcher(s).find();
	}

	private static boolean isLsChannel(String s) {
		if (s == null) return false;
		if (s.contains("[MSG]") || s.contains("[PM]")) return true;
		String t = stripChatMeta(s).trim();
		if (t.contains("[G]") || t.contains("[L]") || t.contains("[g]") || t.contains("[l]")) return false;
		if (t.contains("[ɢ]") || t.contains("[ʟ]") || t.contains("[Ｇ]") || t.contains("[Ｌ]")) return false;
		if (t.contains("[SS]")) return false;
		return LS_CH.matcher(t).find();
	}

	private static boolean isSystemLine(String plain) {
		if (plain == null) return false;
		String p = stripColors(plain).toLowerCase(Locale.ROOT);
		if (p.contains("режим полет") || p.contains("режим полёт") || p.contains("режим полета")) return true;
		if (p.contains("/spleet")) return true;
		if (p.contains("теперь ваш ник")) return true;
		if (p.contains("chat game") || p.contains("решите пример")) return true;
		return false;
	}

	private static boolean isJoinLine(String plain) {
		if (plain == null) return false;
		if (ChatLinePatterns.joinNick(plain) != null) return true;
		if (findPm(plain) != null || isPublicChat(plain)) return false;
		String s = stripColors(plain);
		String p = s.toLowerCase(Locale.ROOT);
		if (p.contains("дуэл") || p.contains("/dual") || p.contains("/duel")) return false;
		if (p.contains("spleef") || p.contains("/spleef")) return false;
		if (p.contains("bedwar") || p.contains("skywar") || p.contains("party") || p.contains("пати")) return false;
		if (Pattern.compile("→|➜|->").matcher(s).find()) return false;
		return p.contains("зашел на сервер") || p.contains("зашёл на сервер")
				|| p.contains("зашла на сервер") || p.contains("зашло на сервер")
				|| p.contains("присоединил");
	}

	private static String joinSpeaker(String plain) {
		String parsedJoin = ChatLinePatterns.joinNick(plain);
		if (parsedJoin != null && !isBadNick(parsedJoin)) return parsedJoin;
		String s = stripColors(plain);
		String t = nickFromTilde(s);
		if (t != null && !t.isBlank() && !isBadNick(t)) return t;
		Matcher m = Pattern.compile(
				"(?:[" + TDC + "]{1,8})?([" + MIX + "]{1,16})\\s*(?:[♥❤✨⭐☆*]+)?\\s+(?:зашёл|зашел|зашла|зашло|присоединил)",
				RX).matcher(s);
		String last = null;
		while (m.find()) {
			if (!isBadNick(m.group(1))) last = m.group(1);
		}
		if (last != null) return last;
		Matcher ig = Pattern.compile(
				"Игрок[аоу]?\\s+(?:\\[[^\\]]{1,28}]\\s*|\\([^)]{0,28}\\)\\s*)*(?:[" + TDC + "]{1,8})?\\s*([" + MIX + "]{1,16})",
				RX).matcher(s);
		if (ig.find() && !isBadNick(ig.group(1))) return ig.group(1);
		return null;
	}

	private static Component decorateJoin(Component original, String plain) {
		String shown = joinSpeaker(plain);
		if (shown == null || shown.isBlank()) return original;
		String orig = cacheGet(shown);
		if (orig == null) orig = resolveOriginal(shown, original, plain);
		if (orig == null) orig = menuNick(shown);
		if (orig == null) orig = shown;
		if (!sameNick(shown, orig)) rememberDisplay(shown, orig);
		return tagOnly(orig, original);
	}

	private static String coreProtectNick(String plain) {
		if (plain == null) return null;
		String s = stripChatMeta(plain);
		String low = s.toLowerCase(Locale.ROOT);
		if (low.contains("no data found") || low.contains("данных не найдено")) return null;
		if (low.contains("-----") && low.contains("coreprotect")) return null;

		/*
		 * В /co l a:chat CoreProtect выдаёт не стандартное сообщение чата,
		 * а строку вида «0.02/m ago - Azutats: сообщение».
		 * Разбираем этот формат ДО isPublicChat/findPm: содержимое самой
		 * записанной реплики может содержать [G], стрелки или слова «лично».
		 */
		Matcher chatLog = CP_LOG_ROW.matcher(s);
		if (chatLog.find()) {
			String actor = chatLog.group(1);
			return actor == null || isBadNick(actor) ? null : actor;
		}

		// Остальные системные и обычные форматы CoreProtect проверяем отдельно.
		if (findPm(plain) != null || isPublicChat(plain)) return null;
		Matcher m = CO_MODIFY.matcher(s);
		if (m.find()) {
			String actor = m.group(1);
			return actor == null || isBadNick(actor) ? null : actor;
		}
		m = CO_ACT.matcher(s);
		if (!m.find()) return null;
		String n = m.group(1);
		if (n == null || isBadNick(n)) return null;
		return n;
	}

	private static Component decorateCoreProtect(Component message, String plain) {
		String nick = coreProtectNick(plain);
		if (nick == null) return null;
		String orig = cacheGet(nick);
		if (orig == null) orig = menuNick(nick);
		if (orig == null) orig = nick;
		if (!sameNick(nick, orig)) rememberDisplay(nick, orig);
		return tagOnly(orig, message);
	}

	private static boolean isLeaveLine(String plain) {
		if (plain == null) return false;
		if (findPm(plain) != null) return false;
		if (isPublicChat(plain)) return false;
		String s = stripColors(plain);
		if (ARROW_RE.matcher(s).find()) return false;
		String p = s.toLowerCase(Locale.ROOT);
		return Pattern.compile(
				"(?:[" + TDC + "]{1,8})?([" + MIX + "]{1,16})\\s*(?:[♥❤✨⭐☆*]+)?\\s+(?:отош[её]л[ао]?|вернул(?:ся|ась|ось))\\s*[.!?…]*\\s*$",
				RX).matcher(p).find();
	}

	private static String leaveSpeaker(String plain) {
		String s = stripColors(plain);
		String t = nickFromTilde(s);
		if (t != null && !t.isBlank() && !isBadNick(t)) return t;
		Matcher m = Pattern.compile("([" + MIX + "]{1,16})\\s*(?:[♥❤✨⭐☆*]+)?\\s+(?:отош|вернул)", RX).matcher(s);
		String last = null;
		while (m.find()) {
			if (!isBadNick(m.group(1))) last = m.group(1);
		}
		return last;
	}

	private static Component decorateLeave(Component original, String plain) {
		String shown = leaveSpeaker(plain);
		if (shown == null || shown.isBlank()) shown = customDisplayFromTilde(plain);
		if (shown == null || shown.isBlank()) return original;
		boolean nickName = isNickname(shown, plain) || HAS_TILDE.matcher(stripColors(plain)).find();
		if (nickName) return tagRealname(shown, original);
		String orig = resolveOriginal(shown, original, plain);
		if (orig == null) orig = menuNick(shown);
		if (orig == null) orig = shown;
		return tagOnly(orig, original);
	}

	private static boolean isPlayerChat(String plain) {
		if (isSystemNoticeLine(plain)) return false;
		if (isPublicChat(plain)) return true;
		if (plain == null) return false;
		if (isPrivateFmt(plain)) return true;
		if (isPunishStatus(plain)) return false;
		String s = stripColors(plain);
		return ARROW_RE.matcher(s).find() && findChatSpeaker(plain) != null;
	}

	private static boolean sameNick(String a, String b) {
		if (a == null || b == null) return false;
		String aa = stripPretty(a);
		String bb = stripPretty(b);
		if (aa.equalsIgnoreCase(bb)) return true;
		String fa = foldNick(aa);
		String fb = foldNick(bb);
		return fa.length() >= 2 && fa.equals(fb);
	}

	/** FEnixлол26 vs FEnix — кусок ника (латиница/кириллица) не оригинал. */
	private static boolean isNickFragment(String full, String part) {
		if (full == null || part == null) return false;
		String f = stripPretty(full);
		String p = stripPretty(part);
		if (p.length() < 2 || f.length() <= p.length()) return false;
		String fl = f.toLowerCase(Locale.ROOT);
		String pl = p.toLowerCase(Locale.ROOT);
		if (fl.equals(pl)) return false;
		if (fl.contains(pl)) return true;
		String ff = foldNick(f);
		String pf = foldNick(p);
		return pf.length() >= 2 && ff.length() > pf.length() && ff.contains(pf);
	}

	/** Hover/parser dropped a leading digit or _ (3loya → loya, _nick → nick). */
	private static boolean isStrippedPrefix(String full, String part) {
		if (full == null || part == null) return false;
		String f = stripPretty(full);
		String p = stripPretty(part);
		if (p.isEmpty() || f.equalsIgnoreCase(p) || f.length() <= p.length()) return false;
		return f.toLowerCase(Locale.ROOT).endsWith(p.toLowerCase(Locale.ROOT))
				&& f.substring(0, f.length() - p.length()).matches("[_0-9]+");
	}

	private static String unwrapNick(String n) {
		if (n == null) return null;
		n = n.trim();
		boolean changed = true;
		while (changed && n.length() > 2) {
			changed = false;
			char a = n.charAt(0);
			char b = n.charAt(n.length() - 1);
			if ((a == '(' && b == ')') || (a == '[' && b == ']') || (a == '{' && b == '}')
					|| (a == '<' && b == '>') || (a == '«' && b == '»') || (a == '【' && b == '】')
					|| (a == '*' && b == '*') || (a == '"' && b == '"') || (a == '\'' && b == '\'')) {
				n = n.substring(1, n.length() - 1).trim();
				changed = true;
			}
		}
		return n;
	}

	private static String menuNick(String n) {
		if (n == null) return null;
		n = unwrapNick(stripPretty(n));
		if (n == null || n.isEmpty() || n.length() > 16) return null;
		if (isAllTildes(n)) return n;
		if (isBadNick(n)) return null;
		String c = cleanNick(n);
		if (c != null) return c;
		if (n.matches("[" + DISPLAY_CHARS + "]{1,16}")) return n;
		if (MIX_TOKEN.matcher(n).matches()) return n;
		return null;
	}

	private static boolean headerHasTilde(String plain) {
		if (plain == null) return false;
		return HAS_TILDE.matcher(headerBeforeArrow(stripColors(plain))).find();
	}

	private static boolean looksLikeCustomNick(String n) {
		if (n == null || n.isEmpty()) return false;
		if (isAllTildes(n)) return true;
		boolean lat = false, cyr = false;
		for (int i = 0; i < n.length(); i++) {
			char ch = n.charAt(i);
			if ((ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z')) lat = true;
			if (Character.UnicodeBlock.of(ch) == Character.UnicodeBlock.CYRILLIC) cyr = true;
		}
		return lat && cyr;
	}

	private static boolean isNickname(String shown, String plain) {
		if (looksLikeCustomNick(shown)) return true;
		if (headerHasTilde(plain)) return true;
		if (shown != null && shown.indexOf('~') >= 0) return true;
		if (plain == null) return false;
		String src = stripColors(plain);
		if (!HAS_TILDE.matcher(src).find()) return false;
		if (shown == null) return true;
		String want = stripPretty(shown);
		if (want.isEmpty()) return true;
		return Pattern.compile("[" + TDC + "]{1,8}" + Pattern.quote(want)).matcher(src).find();
	}

	private static String headerBeforeArrow(String s) {
		if (s == null) return "";
		Matcher a = ARROW_RE.matcher(s);
		if (a.find()) return s.substring(0, a.start());
		int lich = s.toLowerCase(Locale.ROOT).indexOf("личн");
		if (lich > 0) {
			int br = s.lastIndexOf('[', lich);
			if (br > 0) return s.substring(0, br);
		}
		return s;
	}

	public static String resolveForMenu(String name) {
		harvestOnline();
		if (name != null && (name.indexOf('~') >= 0 || HAS_TILDE.matcher(name).find())) {
			String p = stripPretty(name);
			return p.isEmpty() ? name : p;
		}
		String r = cleanNick(name);
		if (r != null) return r;
		String p = stripPretty(name);
		return p.isEmpty() ? name : p;
	}

	private static final String DEFAULT_PUNISH = "&4[По попе]";

	/** Видимая подпись кнопки: без цветов, скобок и пробелов по краям, строчными буквами. */
	private static String labelText(String raw) {
		if (raw == null) return "";
		return stripColors(raw).replace("[", "").replace("]", "").trim().toLowerCase(Locale.ROOT);
	}


	/**
	 * Ник, который открывает оставшаяся кнопка мода в этой строке чата:
	 * у игрока со своим ником («~~Elya») это его настоящий аккаунт. null — такой кнопки нет.
	 * Этим же ником строка подписывается в логах.
	 */
	public static String buttonNick(Component decorated) {
		if (decorated == null) return null;
		String[] found = {null};
		decorated.visit((style, text) -> {
			if (style.getClickEvent() instanceof ClickEvent.RunCommand run
					&& run.command() != null && run.command().startsWith("mbopen ")) {
				found[0] = run.command().substring("mbopen ".length()).trim();
				return java.util.Optional.of(Boolean.TRUE);
			}
			return java.util.Optional.empty();
		}, Style.EMPTY);
		return found[0] == null || found[0].isEmpty() ? null : found[0];
	}


	/**
	 * Получить ник автора строки чата для быстрых модераторских действий.
	 * Сначала используется уже размеченная кликабельная кнопка, затем штатный
	 * разбор формата чата и кэш сопоставлений отображаемого/реального ника.
	 */
	public static String resolveQuickActionNick(Component message) {
		if (message == null) return null;
		try {
			String fromButton = buttonNick(message);
			if (looksLikeNick(fromButton)) return trustedAccountNick(fromButton);
			String plain = message.getString();
			if (plain == null || plain.isBlank() || !isPlayerChat(plain)) return null;
			String shown = findChatSpeaker(plain);
			if (shown == null || shown.isBlank()) shown = nickFromTilde(plain);
			if (!looksLikeNick(shown)) return null;
			boolean custom = headerHasTilde(plain) || looksCustomNick(shown, plain);
			String original = findSpeakerOriginal(shown, message, plain);
			if (custom) {
				// Не копируем/не используем display-псевдоним как аккаунт для Quick Actions.
				// Для кастомного ника допускается только источник, подтверждённый текущим пакетом,
				// кликом/hover самого сообщения или UUID-сессией.
				String safe = trustedAccountNick(original);
				return safe != null && !sameNick(safe, shown) ? safe : null;
			}
			if (original == null) original = menuNick(shown);
			if (original == null) original = cacheGet(shown);
			if (original == null) original = shown;
			String safe = trustedAccountNick(original);
			return safe != null ? safe : (looksLikeNick(original) ? original : null);
		} catch (Throwable ignored) {
			return null;
		}
	}

	/** Обрабатывает серверное уведомление о самоубийстве игрока до фильтра системных строк. */
	private static Component decorateSelfDeath(Component message, String plain) {
		if (message == null || plain == null || !chatButtonsOn()) return message;
		Matcher matcher = SELF_DEATH.matcher(stripChatMeta(plain));
		if (!matcher.find()) return message;
		String raw = matcher.group(1) == null ? "" : matcher.group(1).trim();
		String display = raw.replaceFirst("^[" + TDC + "]{1,8}\\s*", "").trim();
		if (display.isEmpty() || !canBeNick(display)) return message;

		// Для системного уведомления не используем ThreadLocal текущего chat-пакета:
		// он мог остаться от другого сообщения. Принимаем только click/hover самого компонента.
		String account = trustedAccountNick(msgClickOriginal(message));
		boolean customDisplay = hasCustomMarker(raw) || headerHasTilde(plain);

		// Обычный серверный ник без маркера подмены — имя из системной строки.
		// Для псевдонима не делаем предположений: только запрос /realname.
		if (account != null) return tagWithRealnameLookup(account, display, message);
		if (!customDisplay) return tagWithRealnameLookup(display, display, message);
		return tagRealnameOnly(display, message);
	}

	/**
	 * Строка уже оформлена нашим модом: в ней есть наша кнопка, открывающая окно
	 * наказаний. Значит decorate её уже трогал — второй раз кнопки не ставим вообще.
	 * Смотрим именно на кнопки, а не на слова: игрок может сам написать «выдать».
	 */
	private static boolean alreadyDecorated(Component message) {
		if (message == null) return false;
		boolean[] found = {false};
		message.visit((style, text) -> {
			if (style.getClickEvent() instanceof ClickEvent.RunCommand run
					&& run.command() != null && run.command().startsWith("mbopen ")) {
				found[0] = true;
				return java.util.Optional.of(Boolean.TRUE);
			}
			return java.util.Optional.empty();
		}, Style.EMPTY);
		return found[0];
	}

	private static Component tagOnly(String original, Component message) {
		if (alreadyDecorated(message)) return message;
		PunishConfig cfg = PunishClient.CONFIG;
		String p1 = cfg != null && cfg.prefixPunish != null ? cfg.prefixPunish : "&4[По попе]";
		MutableComponent tagged = Component.empty();
		tagged.append(clickOnce(p1, "mbopen " + original, "Открыть меню " + original, tagged));
		tagged.append(Component.literal(" "));
		tagged.append(message);
		return paintNick(tagged, original);
	}

	/**
	 * Перекрасить ник в строке, если включён «Цвет ника» (как ChatPatches).
	 * Ищем только целое вхождение ника, регистр не важен.
	 */
	private static Component paintNick(Component message, String nick) {
		PunishConfig cfg = PunishClient.CONFIG;
		if (cfg == null || !cfg.chatColorNick || message == null) return message;
		if (nick == null || nick.length() < 2) return message;
		Integer rgb = parseHexColor(cfg.chatColorNickHex);
		if (rgb == null) return message;
		String plain = message.getString();
		String low = plain.toLowerCase(Locale.ROOT);
		// Если строка содержит цветовые коды — берём только буквы, позиции не совпадут.
		if (plain.indexOf('\u00a7') >= 0) return message;
		String nl = stripPretty(nick).toLowerCase(Locale.ROOT);
		int from = 0;
		while (true) {
			int i = low.indexOf(nl, from);
			if (i < 0) return message;
			boolean leftOk = i == 0 || !isNickChar(plain.charAt(i - 1));
			int e = i + nl.length();
			boolean rightOk = e >= plain.length() || !isNickChar(plain.charAt(e));
			if (leftOk && rightOk) return ChatColors.paintRange(message, rgb, i, e);
			from = i + 1;
		}
	}

	private static boolean isNickChar(char c) {
		return Character.isLetterOrDigit(c) || c == '_';
	}

	private static Integer parseHexColor(String hex) {
		if (hex == null) return null;
		String h = hex.trim();
		if (h.startsWith("#")) h = h.substring(1);
		if (h.length() != 6) return null;
		try {
			return Integer.parseInt(h, 16);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/**
	 * Для чата с кастомным ником: если источник достоверно сообщил аккаунт,
	 * показываем и наказание по реальному аккаунту, и отдельный запрос /realname.
	 * Если аккаунт неизвестен — оставляем только /realname, никогда не mbopen по псевдониму.
	 */
	private static boolean hasRealnameButton(Component message) {
		if (message == null) return false;
		boolean[] found = {false};
		message.visit((style, text) -> {
			if (style != null && style.getClickEvent() instanceof ClickEvent.RunCommand run
					&& run.command() != null && run.command().startsWith("realname ")) {
				found[0] = true;
				return Optional.of(Boolean.TRUE);
			}
			return Optional.empty();
		}, Style.EMPTY);
		return found[0];
	}

	private static Component tagWithRealnameLookup(String original, String shown, Component message) {
		if (message == null || alreadyDecorated(message)) return message;
		String display = stripPretty(shown == null ? "" : shown).trim();
		if (display.isEmpty()) return message;
		String account = trustedAccountNick(original);
		// Достоверно известный ник даёт обе кнопки, даже если он совпадает с отображаемым.
		if (account == null) return tagRealnameOnly(display, message);

		PunishConfig cfg = PunishClient.CONFIG;
		String punishLabel = cfg != null && cfg.prefixPunish != null && !cfg.prefixPunish.isBlank()
				? cfg.prefixPunish : "&4[По попе]";
		String realnameLabel = cfg != null && cfg.prefixRealname != null && !cfg.prefixRealname.isBlank()
				? cfg.prefixRealname : "&6[Зовут]";
		MutableComponent tagged = Component.empty();
		tagged.append(click(punishLabel, "mbopen " + account, "Открыть наказание для аккаунта " + account));
		if (!hasRealnameButton(message)) {
			tagged.append(Component.literal(" "));
			tagged.append(click(realnameLabel, "realname " + display, "Узнать настоящий ник вместо «" + display + "»"));
		}
		tagged.append(Component.literal(" "));
		tagged.append(message);
		return paintNick(tagged, account);
	}

	/** Отдельная кнопка определения аккаунта — без команды наказания по отображаемому псевдониму. */
	private static Component tagRealnameOnly(String shown, Component message) {
		if (shown == null || shown.isBlank() || message == null || alreadyDecorated(message) || hasRealnameButton(message)) return message;
		PunishConfig cfg = PunishClient.CONFIG;
		String label = cfg != null && cfg.prefixRealname != null && !cfg.prefixRealname.isBlank()
				? cfg.prefixRealname : "&6[Зовут]";
		return Component.empty()
				.append(click(label, "realname " + stripPretty(shown), "Узнать настоящий ник: " + stripPretty(shown)))
				.append(Component.literal(" "))
				.append(message);
	}

	private static Component tagRealname(String shown, Component message) {
		if (shown == null || shown.isBlank() || message == null) return message;
		if (isStaffPunishBroadcast(message.getString())) {
			String[] hist = parseHist(message.getString());
			if (hist != null) return decorateHist(message, message.getString(), hist);
			return message;
		}
		if (isPublicChat(message.getString())) {
			String click = trustedAccountNick(msgClickOriginal(message));
			boolean custom = shown.indexOf('~') >= 0 || looksCustomNick(shown, message.getString())
					|| headerHasTilde(message.getString());
			if (custom) {
				String display = customDisplayFromTilde(message.getString());
				if (display == null || display.isBlank()) display = stripPretty(shown);
				return click != null
						? tagWithRealnameLookup(click, display, message)
						: tagRealnameOnly(display, message);
			}
			if (click != null) return tagOnly(click, message);
			String orig = menuNick(shown);
			if (orig == null) orig = stripPretty(shown);
			if (orig == null || orig.isBlank()) orig = shown;
			return tagOnly(orig, message);
		}
		String display = stripPretty(shown);
		if (display.isEmpty()) display = shown.trim();
		return tagRealnameOnly(display, message);
	}

	private static Matcher findPm(String plain) {
		if (plain == null) return null;
		if (!isLsLine(plain)) return null;
		Matcher m = PM.matcher(plain);
		if (m.find()) return m;
		m = PM_LOOSE.matcher(plain);
		if (m.find()) return m;
		return null;
	}

	private static boolean isLsLine(String plain) {
		if (plain == null) return false;
		if (isStaffPunishBroadcast(plain)) return false;
		String s = stripChatMeta(plain);
		if (s.contains("[G]") || s.contains("[L]") || s.contains("[g]") || s.contains("[l]")) return false;
		if (s.contains("[ɢ]") || s.contains("[ʟ]") || s.contains("[Ｇ]") || s.contains("[Ｌ]")) return false;
		if (Pattern.compile("\\[\\s*[GgɢɡＧｇLlʟＬｌI!]\\s*]").matcher(s).find()) return false;
		return isLsChannel(plain);
	}

	private static Component decorateLs(Component message, String plain) {
		String sender = null;
		String target = null;
		String[] pair = lichnyPair(plain);
		if (pair != null) {
			sender = pair[0];
			target = pair[1];
		} else {
			Matcher pm = findPm(plain);
			if (pm != null) {
				sender = pm.group(1);
				target = pm.group(2);
			}
		}
		if (sender == null || sender.isBlank()) sender = findChatSpeaker(plain);
		if (sender == null || sender.isBlank()) sender = nickFromTilde(plain);
		if (sender == null || sender.isBlank()) return message;
		if (looksCustomNick(sender, plain)) {
			String known = cacheGet(sender);
			if (known == null) known = findSpeakerOriginal(sender, message, plain);
			String click = msgClickOriginal(message);
			if (click != null && !sameNick(click, sender) && canBeNick(click)) known = click;
			if (known != null && !sameNick(known, sender) && canBeNick(known)) rememberDisplay(sender, known);
			return tagRealname(sender, message);
		}
		String orig = cacheGet(sender);
		if (orig == null) orig = findSpeakerOriginal(sender, message, plain);
		if (orig == null) orig = menuNick(sender);
		if (orig == null) orig = sender;
		if (target != null && !sameNick(sender, target) && sameNick(orig, target)) orig = sender;
		return tagOnly(orig, message);
	}

	/** /me: оригинал → [По попе] (варн можно), ~~ник → всегда [Зовут]. */
	private static Component decorateMe(Component message, String plain) {
		String sender = meSpeaker(plain);
		if (sender == null || sender.isBlank()) sender = findChatSpeaker(plain);
		if (sender == null || sender.isBlank()) sender = nickFromTilde(plain);
		if (sender == null || sender.isBlank()) return message;
		if (looksCustomNick(sender, plain) || headerHasTilde(plain) || sender.indexOf('~') >= 0) {
			String known = cacheGet(sender);
			if (known == null) known = findSpeakerOriginal(sender, message, plain);
			String click = msgClickOriginal(message);
			if (click != null && !sameNick(click, sender) && canBeNick(click)) known = click;
			if (known != null && !sameNick(known, sender) && canBeNick(known)) rememberDisplay(sender, known);
			return tagRealname(sender, message);
		}
		String orig = cacheGet(sender);
		if (orig == null) orig = findSpeakerOriginal(sender, message, plain);
		String click = msgClickOriginal(message);
		if (click != null && canBeNick(click)) orig = click;
		if (orig == null) orig = menuNick(sender);
		if (orig == null) orig = sender;
		if (!sameNick(sender, orig)) rememberDisplay(sender, orig);
		return tagOnly(orig, message);
	}

	private static boolean goodOriginal(String n, String sender, String target, boolean nickName) {
		if (n == null || n.isBlank() || isBadNick(n)) return false;
		boolean selfPm = sameNick(sender, target);
		if (!selfPm && sameNick(n, target)) return false;
		if (nickName && sameNick(n, sender)) return false;
		if (isStrippedPrefix(sender, n) || isNickFragment(sender, n)) return false;
		return playerNick(n) != null;
	}

	/** Одна проверка оригинала для [G]/[L] и для ЛС. */
	private static String findSpeakerOriginal(String shown, Component msg, String plain) {
		if (shown == null || shown.isBlank()) return null;
		boolean nickName = isNickname(shown, plain) || headerHasTilde(plain);
		UUID pktId = PACKET_UUID.get();
		if (pktId != null) {
			String byPkt = profileNameOfUuid(pktId);
			if (byPkt == null) byPkt = UUID_ORIGINAL.get(pktId);
			if (byPkt != null && !sameNick(byPkt, shown) && canBeNick(byPkt)) return byPkt;
		}
		String packet = playerNick(packetNick());
		if (packet != null && !sameNick(packet, shown) && canBeNick(packet)
				&& !isNickFragment(shown, packet) && !isStrippedPrefix(shown, packet)) {
			return packet;
		}
		if (msg != null) {
			String click = msgClickOriginal(msg);
			if (click != null && !sameNick(click, shown) && canBeNick(click)
					&& !isNickFragment(shown, click) && !isStrippedPrefix(shown, click)) {
				return click;
			}
			String stats = statsOriginalFromTree(msg, shown);
			if (stats != null && !sameNick(stats, shown) && canBeNick(stats)
					&& !isStrippedPrefix(shown, stats) && !isNickFragment(shown, stats)) {
				return stats;
			}
			String hover = originalFromChatHovers(msg, shown);
			if (hover != null && !sameNick(hover, shown) && canBeNick(hover)
					&& !isNickFragment(shown, hover) && !isStrippedPrefix(shown, hover)) {
				return hover;
			}
		}
		if (nickName) return null;
		String live = liveOriginal(shown);
		if (live != null && !sameNick(live, shown) && canBeNick(live) && !isNickFragment(shown, live)) return live;
		String original = resolveOriginal(shown, msg, plain);
		if (original != null && !sameNick(original, shown)) return original;
		String online = matchOnline(headerBeforeArrow(stripColors(plain == null ? "" : plain)));
		if (online != null && !sameNick(online, shown) && !isNickFragment(shown, online)) return online;
		String byId = originalByUuidOrTab(shown);
		if (byId != null && !sameNick(byId, shown) && !isNickFragment(shown, byId)) return byId;
		return null;
	}

	private static boolean chatButtonsOn() {
		PunishConfig c = PunishClient.CONFIG;
		return c == null || c.viaChat;
	}

	public static boolean isSpam(Component msg) {
		if (msg == null) return false;
		String p = stripColors(msg.getString()).toLowerCase(Locale.ROOT).trim();
		if (p.contains("донат-кейс") || p.contains("покупка донат") || p.contains("донат кейс")) return true;
		if (isPublicChat(msg.getString()) || isPrivateFmt(msg.getString())) return false;
		boolean any = false;
		for (int i = 0; i < p.length(); i++) {
			if (Character.isLetterOrDigit(p.charAt(i))) {
				any = true;
				break;
			}
		}
		return !any && p.length() <= 4;
	}

	public static Component stripColorAbuse(Component in) {
		if (in == null) return in;
		if (in.getString().indexOf('\u00A7') < 0) return in;
		if (msgClickOriginal(in) == null) return in;
		return stripWalk(in);
	}

	private static MutableComponent stripWalk(Component in) {
		String all = in.getString();
		StringBuilder kids = new StringBuilder();
		for (Component s : in.getSiblings()) kids.append(s.getString());
		String own = all;
		if (kids.length() > 0 && all.endsWith(kids.toString())) {
			own = all.substring(0, all.length() - kids.length());
		}
		MutableComponent n = Component.literal(stripSectionCodes(own)).withStyle(in.getStyle());
		for (Component s : in.getSiblings()) n.append(stripWalk(s));
		return n;
	}

	private static String stripSectionCodes(String s) {
		if (s == null || s.isEmpty()) return "";
		s = s.replaceAll("(?i)\u00A7x[0-9A-F]{6}", "");
		s = s.replaceAll("(?i)\u00A7[0-9A-FK-OR]", "");
		return s.replace("\u00A7", "");
	}

	public static Component withPopope(String nick, Component message) {
		if (message == null) return message;
		String plain = message.getString();
		if (ChatLinePatterns.isEconomyConsoleLine(plain)) return message;
		Component selfDeath = decorateSelfDeath(message, plain);
		if (selfDeath != message) return selfDeath;
		if (isSystemNoticeLine(plain) && ChatLinePatterns.promoNick(plain) == null) return message;
		if (alreadyDecorated(message)) return message;
		if (!chatButtonsOn()) return message;
		String promoNick = ChatLinePatterns.promoNick(plain);
		if (promoNick != null && !isBadNick(promoNick)) return tagOnly(promoNick, message);
		if (isAdminChatPlayerLine(plain)) return decorateAdminChat(message, plain);
		Component game = decorateChatGame(message, plain);
		if (game != message) return game;
		Component head = decorateHistoryHeader(message, plain);
		if (head != message) return head;
		Component list = decoratePagedList(message, plain);
		if (list != message) return list;
		learnNickChange(plain, message);
		if (isStaffPunishBroadcast(plain)) {
			String[] histStaff = parseHist(plain);
			if (histStaff != null) {
				Component tagged = decorateHist(message, plain, histStaff);
				if (tagged != message) return tagged;
			}
			return message;
		}
		String msgOrigEarly = msgClickOriginal(message);
		if (msgOrigEarly != null && isPlayerTalkLine(plain)) {
			String shown = findChatSpeaker(plain);
			if (shown != null && !sameNick(shown, msgOrigEarly) && canBeNick(shown)) rememberDisplay(shown, msgOrigEarly);
			String customDisplay = isPublicChat(plain) && (headerHasTilde(plain) || looksLikeCustomNick(shown))
					? (customDisplayFromTilde(plain) == null ? shown : customDisplayFromTilde(plain)) : null;
			if (customDisplay != null) return tagWithRealnameLookup(msgOrigEarly, customDisplay, message);
			if (!lsCustomNick(plain, shown)) return tagOnly(msgOrigEarly, message);
		}
		if (shouldSkip(plain) || isNoTagLine(plain)) return message;
		String packetOriginal = isPublicChat(plain) ? packetAccountNick() : null;
		if (packetOriginal != null) {
			String shown = findChatSpeaker(plain);
			if (headerHasTilde(plain) || looksLikeCustomNick(shown)) {
				String display = customDisplayFromTilde(plain);
				return tagWithRealnameLookup(packetOriginal, display == null ? shown : display, message);
			}
			return tagOnly(packetOriginal, message);
		}
		// Вставленный текст (ChatPatches): [По попе] не ставим.
		if (isPastedMessage(message, plain)) return message;
		String publicSpeaker = isPublicChat(plain) ? findChatSpeaker(plain) : null;
		if (isPublicChat(plain) && (headerHasTilde(plain) || looksLikeCustomNick(publicSpeaker))) {
			String display = customDisplayFromTilde(plain);
			if (display == null || display.isBlank()) display = publicSpeaker;
			if (display == null || display.isBlank()) display = nick;
			return display == null || display.isBlank() ? message : tagRealname(display, message);
		}
		harvestOnline();
		if (isPrivateFmt(plain)) {
			Component priv = decoratePrivate(message, plain);
			if (priv != message) return priv;
		}
		if (!isPlayerTalkLine(plain)) {
			String[] histW = parseHist(plain);
			if (histW != null) {
				Component tagged = decorateHist(message, plain, histW);
				if (tagged != message) return tagged;
			}
		}
		String msgOrig = msgClickOriginal(message);
		if (msgOrig != null && isPlayerTalkLine(plain)) {
			String shown = findChatSpeaker(plain);
			if (shown != null && !sameNick(shown, msgOrig) && canBeNick(shown)) rememberDisplay(shown, msgOrig);
			if (!lsCustomNick(plain, shown)) return tagOnly(msgOrig, message);
		}
		String[] realPair = parseIsReal(plain);
		if (realPair != null) return tagOnly(realPair[1], message);
		if (isJoinLine(plain)) {
			Component join = decorateJoin(message, plain);
			if (join != message) return join;
			return message;
		}
		Component coLine = decorateCoreProtect(message, plain);
		if (coLine != null) return coLine;
		if (isLeaveLine(plain)) {
			Component leave = decorateLeave(message, plain);
			if (leave != message) return leave;
		}
		if (isSystemLine(plain) && !isPublicChat(plain)) return message;
		if (isLsLine(plain)) return decorateLs(message, plain);
		if (isMeLine(plain)) return decorateMe(message, plain);
		String display = findChatSpeaker(plain);
		if (display == null || display.isBlank()) display = nickFromTilde(plain);
		if (display == null || display.isBlank()) display = nick == null ? "" : stripPretty(nick);
		display = stripPretty(display);
		if (display.isEmpty() && HAS_TILDE.matcher(stripColors(plain)).find()) {
			String orig = originalFromTildeLeaf(message, "");
			if (orig == null && nick != null) orig = cleanNick(nick);
			if (orig != null) return tagOnly(orig, message);
			return message;
		}
		if (display.isEmpty()) return message;
		String passed = playerNick(nick);
		if (passed != null && !sameNick(passed, display)) rememberDisplay(display, passed);
		String low = display.toLowerCase(Locale.ROOT);
		if (JUNK.contains(low) || RANK_JUNK.contains(low) || WORD_JUNK.contains(low)) {
			if (nick != null) {
				String hint = cleanNick(nick);
				if (hint != null) return tagOnly(hint, message);
			}
			return message;
		}
		if (low.contains("автошахт")) return message;
		boolean nickName = isNickname(display, plain) || headerHasTilde(plain);
		String original = findSpeakerOriginal(display, message, plain);
		if (passed != null && !sameNick(passed, display) && !isNickFragment(display, passed) && !isStrippedPrefix(display, passed)) {
			original = passed;
		}
		if (nickName) {
			String alias = customDisplayFromTilde(plain) == null ? display : customDisplayFromTilde(plain);
			return original == null
					? tagRealname(alias, message)
					: tagWithRealnameLookup(original, alias, message);
		}
		if (original == null && nick != null) {
			String hint = menuNick(nick);
			if (hint != null) original = hint;
		}
		if (original == null) original = menuNick(display);
		if (original == null) original = display;
		if (original == null || original.isBlank()) return message;
		if (!sameNick(display, original)) rememberDisplay(display, original);
		PunishConfig c = PunishClient.CONFIG;
		String p1 = c != null && c.prefixPunish != null ? c.prefixPunish : "&4[По попе]";
		MutableComponent out = Component.empty();
		// Кнопка «Выдать» полностью удалена; остаётся только переход в меню правил.
		out.append(clickOnce(p1, "mbopen " + original, "Открыть меню " + original, out));
		out.append(Component.literal(" "));
		out.append(message);
		return out;
	}

	/** Кнопки [4.x] у подозрительного сообщения. Наказание НЕ выдаётся — только открывает панель на нужном правиле. */
	/** Есть ли такой игрок сейчас в игре (по таб-листу и по игрокам в мире). */
	public static boolean isOnlineNick(String nick) {
		if (nick == null || nick.isBlank()) return false;
		String want = normNickForCompare(nick);
		if (want.length() < 3) return false;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return false;
		try {
			if (mc.getConnection() != null) {
				for (net.minecraft.client.multiplayer.PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
					if (info == null) continue;
					try {
						var prof = info.getProfile();
						if (prof != null && nickMatches(want, prof.name())) return true;
					} catch (Throwable ignored) {}
					try {
						var tab = info.getTabListDisplayName();
						if (tab != null && nickMatches(want, tab.getString())) return true;
					} catch (Throwable ignored) {}
				}
			}
		} catch (Throwable ignored) {}
		try {
			if (mc.level != null) {
				for (net.minecraft.world.entity.player.Player p : mc.level.players()) {
					if (nickMatches(want, p.getName().getString())) return true;
					try {
						var d = p.getDisplayName();
						if (d != null && nickMatches(want, d.getString())) return true;
					} catch (Throwable ignored) {}
				}
			}
		} catch (Throwable ignored) {}
		return false;
	}

	private static String normNickForCompare(String s) {
		String t = stripColors(s == null ? "" : s).toLowerCase(Locale.ROOT);
		StringBuilder out = new StringBuilder(t.length());
		for (int i = 0; i < t.length(); i++) {
			char ch = t.charAt(i);
			if (Character.isLetterOrDigit(ch)) out.append(ch);
		}
		return out.toString();
	}

	private static boolean nickMatches(String want, String candidate) {
		String c = normNickForCompare(candidate);
		if (c.length() < 3) return false;
		return c.equals(want) || c.contains(want) || want.contains(c);
	}

	/** Убрать из списка те правила, кнопка которых в строке уже есть. */
	private static List<String> withoutExistingButtons(List<String> rules, Component decorated) {
		if (rules == null || rules.isEmpty() || decorated == null) return rules;
		String all = stripColors(decorated.getString());
		List<String> out = new ArrayList<>();
		for (String id : rules) {
			if (id == null || id.isBlank()) continue;
			if (all.contains("[" + id + "]")) continue;      // уже есть [4.6]
			out.add(id);
		}
		return out;
	}

	public static Component addSuspectButtonsAuto(Component decorated) {
		if (decorated == null) return decorated;
		String plain = decorated.getString();
		String speaker = findChatSpeaker(plain);
		if (speaker == null || speaker.isBlank()) {
			String orig = msgClickOriginal(decorated);
			if (orig != null) speaker = orig;
		}
		if (speaker == null || speaker.isBlank()) return decorated;
		if (!isPlayerTalkLine(plain) && !isPublicChat(plain) && !isPrivateFmt(plain) && !isLsLine(plain)) return decorated;
		return addSuspectButtons(decorated, speaker, plain, false);
	}

	public static Component addSuspectButtons(Component decorated, String speaker, String plain, boolean force) {
		PunishConfig cfg = PunishClient.CONFIG;
		// Наблюдение за никами работает независимо от кнопок подозрений.
		try {
			NickWatch.onChat(speaker);
		} catch (Throwable ignored) {}
		if (cfg == null || !cfg.suspectButtons || decorated == null || speaker == null || speaker.isBlank()) return decorated;
		try {
			Minecraft mc = Minecraft.getInstance();
			if (mc != null && mc.player != null && speaker.equalsIgnoreCase(mc.player.getName().getString())) return decorated;
		} catch (Throwable ignored) {}
		// Кнопки ставим только на реплики игроков, которые реально в игре.
		// Раньше ник «вытаскивался» из служебных строк сервера и кнопки
		// появлялись на сообщениях, к которым они не относятся.
		if (!isOnlineNick(speaker)) return decorated;
		String text = plain == null ? decorated.getString() : plain;
		// ChatPatches-вставка: длинная строка без формата сервера — кнопок не ставим.
		if (isPastedMessage(decorated, text)) return decorated;
		// Игрок с /nick (отображаемый ник с ~~): в ЛС кнопки [4.x] не ставим вообще.
		// В общем чате кнопка допустима только на ОРИГИНАЛЬНЫЙ аккаунтный ник:
		// если оригинал узнать не удалось — кнопку не ставим, чтобы не наказать по /nick.
		boolean customNick = looksCustomNick(speaker, text) || speaker.indexOf('~') >= 0 || headerHasTilde(text);
		boolean privateLine = isPrivateFmt(text) || isLsLine(text);
		if (customNick && privateLine) return decorated;
		List<String> rules = RuleSuspectDetector.detect(cfg, speaker, text);
		// Дополнительно: замаскированный мат (х*у*й) и реклама другого проекта.
		// Списки и пороги — в MaskedWords; обычные слова не задеваются.
		if (cfg.maskedDetect) {
			for (String extra : MaskedWords.rules(speaker, text)) {
				if (cfg.suspectEnabled(extra) && !rules.contains(extra)) rules.add(extra);
			}
		}
		if (rules.isEmpty()) return decorated;
		String original;
		if (customNick) {
			original = findSpeakerOriginal(speaker, decorated, text);
			if (original == null) {
				String clickOrig = msgClickOriginal(decorated);
				if (clickOrig != null && !sameNick(clickOrig, speaker) && canBeNick(clickOrig)) original = clickOrig;
			}
			if (original == null) original = cacheGet(speaker);
			if (original == null) original = menuNick(speaker);
			if (original == null || original.isBlank() || sameNick(original, stripPretty(speaker))) return decorated;
		} else {
			original = resolveForMenu(speaker);
			if (original == null || original.isBlank()) original = speaker;
		}
		// Модератор мог не смотреть в чат — даём звук и подсвечиваем строку красным.
		try {
			AlertFlash.trigger(original, rules);
		} catch (Throwable ignored) {}

		// Подсветка нарушения сохраняется в истории чата постоянно: не возвращаем
		// исходный цвет на следующем тике или по таймеру.
		boolean glow = false;
		Component shown = decorated;
		try {
			glow = ChatGlow.enabled();
			if (glow) shown = ChatGlow.red(decorated);
		} catch (Throwable ignored) {}

		// Уже есть такая кнопка (пришла от сервера/старого мода) — второй раз не ставим:
		// раньше подряд шло «[Мут] [4.6] [4.6]».
		rules = withoutExistingButtons(rules, decorated);
		if (rules.isEmpty()) return decorated;
		MutableComponent out = Component.empty();
		if (glow) {
			// Только маркер и красный текст. Рамку не рисуем: она съедала место
			// и оставалась висеть после того, как подсветка гасла.
			out.append(ChatGlow.marker());
		}
		out.append(shown);
		out.append(Component.literal(" "));
		for (String id : rules) {
			String tmpl = cfg.suspectButton == null || cfg.suspectButton.isBlank() ? "&e&l[%rule%]" : cfg.suspectButton;
			String label = tmpl.replace("%rule%", id);
			String desc = "";
			if (cfg.rules != null) {
				for (PunishRule r : cfg.rules) {
					if (r == null || r.id == null) continue;
					if (r.id.replace("[", "").replace("]", "").trim().equalsIgnoreCase(id)) { desc = r.description == null ? "" : r.description; break; }
				}
			}
			Component btn = click(label, "mbrule " + id + " " + original, "Подозрение [" + id + "]" + (desc.isEmpty() ? "" : ": " + desc) + "\nОткрыть наказание для " + original);
			out.append(btn);
			out.append(Component.literal(" "));
		}
		return out;
	}

	public static Component decorate(Component original) {
		if (original == null) return original;
		String plain = original.getString();
		// Экономические строки с игроком CONSOLE — системная статистика, не игрок.
		if (ChatLinePatterns.isEconomyConsoleLine(plain)) return original;
		Component selfDeath = decorateSelfDeath(original, plain);
		if (selfDeath != original) return selfDeath;
		// Анти-пиар фильтр содержит реального автора, хотя само сообщение серверное.
		if (isSystemNoticeLine(plain) && ChatLinePatterns.promoNick(plain) == null) return original;
		// Строка уже с нашими кнопками — значит decorate её уже видел.
		if (alreadyDecorated(original)) return original;
		// Перекраска времени [ЧЧ:ММ:СС] (галочка в настройках).
		original = ChatColors.time(original);
		learnNickChange(plain, original);
		if (!chatButtonsOn()) return original;
		String promoNick = ChatLinePatterns.promoNick(plain);
		if (promoNick != null && !isBadNick(promoNick)) return tagOnly(promoNick, original);
		if (isAdminChatPlayerLine(plain)) return decorateAdminChat(original, plain);
		Component game = decorateChatGame(original, plain);
		if (game != original) return game;
		Component head = decorateHistoryHeader(original, plain);
		if (head != original) return head;
		Component list = decoratePagedList(original, plain);
		if (list != original) return list;
		if (isStaffPunishBroadcast(plain)) {
			String[] histStaff = parseHist(plain);
			if (histStaff != null) {
				Component tagged = decorateHist(original, plain, histStaff);
				if (tagged != original) return tagged;
			}
			return original;
		}
		String msgOrigEarly = msgClickOriginal(original);
		if (msgOrigEarly != null && isPlayerTalkLine(plain)) {
			String shown = findChatSpeaker(plain);
			if (shown != null && !sameNick(shown, msgOrigEarly) && canBeNick(shown)) rememberDisplay(shown, msgOrigEarly);
			String customDisplay = isPublicChat(plain) && (headerHasTilde(plain) || looksLikeCustomNick(shown))
					? (customDisplayFromTilde(plain) == null ? shown : customDisplayFromTilde(plain)) : null;
			if (customDisplay != null) return tagWithRealnameLookup(msgOrigEarly, customDisplay, original);
			if (!lsCustomNick(plain, shown)) return tagOnly(msgOrigEarly, original);
		}
		if (shouldSkip(plain) || isNoTagLine(plain)) return original;
		String packetOriginal = isPublicChat(plain) ? packetAccountNick() : null;
		if (packetOriginal != null) {
			String shown = findChatSpeaker(plain);
			if (headerHasTilde(plain) || looksLikeCustomNick(shown)) {
				String display = customDisplayFromTilde(plain);
				return tagWithRealnameLookup(packetOriginal, display == null ? shown : display, original);
			}
			return tagOnly(packetOriginal, original);
		}
		harvestOnline();

		if (isPrivateFmt(plain)) {
			Component priv = decoratePrivate(original, plain);
			if (priv != original) return priv;
		}

		if (!isPlayerTalkLine(plain)) {
			String[] histEarly = parseHist(plain);
			if (histEarly != null) {
				Component tagged = decorateHist(original, plain, histEarly);
				if (tagged != original) return tagged;
			}
		}

		String msgOrig = msgClickOriginal(original);
		if (msgOrig != null && isPlayerTalkLine(plain)) {
			String shown = findChatSpeaker(plain);
			if (shown != null && !sameNick(shown, msgOrig) && canBeNick(shown)) rememberDisplay(shown, msgOrig);
			String customDisplay = isPublicChat(plain) && (headerHasTilde(plain) || looksLikeCustomNick(shown))
					? (customDisplayFromTilde(plain) == null ? shown : customDisplayFromTilde(plain)) : null;
			if (customDisplay != null) return tagWithRealnameLookup(msgOrig, customDisplay, original);
			if (!lsCustomNick(plain, shown)) return tagOnly(msgOrig, original);
		}

		String[] realPair = parseIsReal(plain);
		if (realPair != null) return tagOnly(realPair[1], original);

		if (isJoinLine(plain)) {
			Component join = decorateJoin(original, plain);
			if (join != original) return join;
			return original;
		}

		Component coLine = decorateCoreProtect(original, plain);
		if (coLine != null) return coLine;

		String writer = adWriter(original, plain);
		if (writer != null) {
			String real = playerNick(writer);
			if (real == null) real = writer;
			String shown = findChatSpeaker(plain);
			if (shown == null) shown = nickFromTilde(plain);
			if (shown != null && !sameNick(shown, real) && canBeNick(shown)) rememberDisplay(shown, real);
			return tagOnly(real, original);
		}

		if (isLeaveLine(plain)) {
			Component tagged = decorateLeave(original, plain);
			if (tagged != original) return tagged;
		}
		if (isSystemLine(plain) && !isPublicChat(plain)) return original;
		if (isLsLine(plain)) return decorateLs(original, plain);
		if (isMeLine(plain)) return decorateMe(original, plain);
		String publicSpeaker = isPublicChat(plain) ? findChatSpeaker(plain) : null;
		if (isPublicChat(plain) && (headerHasTilde(plain) || looksLikeCustomNick(publicSpeaker))) {
			String display = customDisplayFromTilde(plain);
			if (display == null || display.isBlank()) display = publicSpeaker;
			if (display == null || display.isBlank()) return original;
			return tagRealname(display, original);
		}
		if (!isPlayerChat(plain)) {
			String tildeOnly = nickFromTilde(plain);
			if (tildeOnly != null && !isBadNick(tildeOnly)) {
				String display = customDisplayFromTilde(plain);
				return tagRealname(display == null ? tildeOnly : display, original);
			}
			return original;
		}
		String shown = findChatSpeaker(plain);
		if (shown != null && !shown.isBlank()) {
			// Копипаст из ChatPatches и обычные слова ников не получают.
			if (isPastedMessage(original, plain)) return original;
			return withPopope(shown, original);
		}
		String tilde = nickFromTilde(plain);
		if (tilde != null && !isBadNick(tilde)) return withPopope(tilde, original);
		Matcher clan = CLAN_SPEAKER.matcher(plain);
		if (clan.find()) {
			shown = clan.group(2);
			if (shown != null && !isBadNick(shown)) return withPopope(shown, original);
		}
		return original;
	}

	/**
	 * Сообщение-вставка (ChatPatches) или слишком длинная строка.
	 * У вставки обычно нет ни времени, ни формата сервера, зато есть
	 * переносы строк и/или очень длинные куски без пробелов.
	 * На такие строки кнопки наказаний не ставим.
	 */
	private static boolean isPastedMessage(Component original, String plain) {
		if (plain == null) return true;
		if (plain.length() > 220) return true;
		if (plain.indexOf('\n') >= 0 || plain.indexOf('\r') >= 0) return true;
		int run = 0;
		for (int i = 0; i < plain.length(); i++) {
			char ch = plain.charAt(i);
			if (ch != ' ') run++;
			else run = 0;
			if (run > 40) return true;   // слово из 40+ символов = вставка/ссылка
		}
		return false;
	}

	/**
	 * Похоже на живую реплику, а не на строку сервера:
	 * нет служебных префиксов [Модератор]/[Донатер] и есть «я», «меня», «мы».
	 * Нужно, чтобы слова «забанил»/«замутил» в обычном сообщении не давали кнопок.
	 */
	private static boolean looksLikePlayerTalk(String plain) {
		if (plain == null || plain.isBlank()) return false;
		String s = stripColors(plain);
		String low = s.toLowerCase(Locale.ROOT);
		if (STAFF_PREFIX.matcher(low).find()) return false;
		// Строка наказания («X замучен донатером Y ... по причине: '...'») —
		// не реплика игрока, даже если в тексте причины есть «его», «мне» и т. п.
		if (low.contains("по причине") || low.contains("причина:")) return false;
		if (low.contains("замучен") || low.contains("забанен") || low.contains("предупрежд")
				|| low.contains("кикнут") || low.contains("размучен") || low.contains("разбанен")) {
			if (low.contains("донатер") || low.contains("модер") || low.contains("хелпер")
					|| low.contains("админ")) return false;
		}
		for (String w : low.split("[^\\p{L}]+")) {
			if (w.isEmpty()) continue;
			if (w.equals("я") || w.equals("меня") || w.equals("мне") || w.equals("мы")
					|| w.equals("нас") || w.equals("он") || w.equals("она") || w.equals("они")
					|| w.equals("его") || w.equals("её") || w.equals("ее") || w.equals("ему")) return true;
		}
		return false;
	}

	private static final Pattern STAFF_PREFIX = Pattern.compile(
			"\\[\\s*(?:донатер|модератор|хелпер|админ|гл\\.?\\s*модер|модер|owner|admin|helper|mod)\\s*]",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

	private static Component decorateHist(Component original, String plain, String[] hist) {
		if (original == null || hist == null) return original;
		String flag = hist.length > 3 ? hist[3] : "";
		String type = hist.length > 2 ? hist[2] : "mute";
		boolean done = "done".equals(flag) || "donePunisherFirst".equals(flag);
		if ("victimOnly".equals(flag)) {
			String victimOnly = trustedAccountNick(hist[0]);
			if (victimOnly == null || isBadNick(victimOnly)) return original;
			lastType = type;
			return tagOnly(victimOnly, original);
		}
		// Обычная реплика игрока («я забанил его», «замутил вчера») — не служебная
		// строка. Кнопки [По попе]/[Мут] на неё не ставим: это ложное срабатывание.
		if (!done && looksLikePlayerTalk(plain)) return original;
		/* В системной строке ~~ — отображаемый ник. Для снятия принимаем его только
		   если текущий сегмент сам содержит достоверный /msg-клик на аккаунт. */
		if (!done && (hasCustomMarker(hist[0])
				|| hasCustomMarker(hist.length > 1 ? hist[1] : null))) return original;
		String victim;
		String punisher;
		if (done) {
			/* «X был разбанен Y»: Раненый=X, По попе=Y. Берём имена строго из этой строки. */
			if (hist.length < 2) return original;
			victim = currentBroadcastNick(original, hist[0]);
			punisher = currentBroadcastNick(original, hist[1]);
			if (victim == null || punisher == null) return original;
		} else {
			List<String> tree = new ArrayList<>();
			collectNicks(original, tree);
			for (String n : latinFromPlain(plain)) {
				if (!tree.contains(n)) tree.add(n);
			}
			Matcher mx = MIX_TOKEN.matcher(stripColors(plain));
			while (mx.find()) {
				String n = menuNick(mx.group());
				if (n != null && !tree.contains(n)) tree.add(n);
			}
			victim = resolveNick(hist[0], tree, null);
			punisher = resolveNick(hist[1], tree, victim);
			if (hist[0] != null && victim == null) return original;
			if (hist.length > 1 && hist[1] != null && punisher == null) return original;
			if (victim == null) victim = resolveNick(hist[0], tree, punisher);
			if (victim == null && !tree.isEmpty()) victim = tree.get(0);
			if (punisher == null && tree.size() > 1) {
				for (String n : tree) {
					if (victim == null || !n.equalsIgnoreCase(victim)) {
						punisher = n;
						break;
					}
				}
			}
			if (punisher == null) punisher = victim;
			if (victim == null) return original;
		}
		/* Имена серверной строки не мапим на похожие таб-лист ники и не берём из кеша. */
		remember(punisher, victim);
		lastType = type;
		if ("solo".equals(flag)) return tagOnly(punisher, original);
		PunishConfig c = PunishClient.CONFIG;
		String p1 = c != null && c.prefixPunish != null ? c.prefixPunish : "&4[По попе]";
		String p2 = c != null && c.prefixPardon != null ? c.prefixPardon : "&a[Пощадить]";
		String p3 = c != null && c.prefixVictim != null ? c.prefixVictim : "&c[Раненый]";
		MutableComponent out = Component.empty();
		if (done) {
			/* Обычное снятие: [Раненый]=жертва, затем [По попе]=снявший.
			   «X отменено предупреждение Y» — обратный порядок текста: X снял, Y жертва,
			   поэтому сначала [По попе]=X, затем [Раненый]=Y. */
			if ("donePunisherFirst".equals(flag)) {
				out.append(click(p1, "mbopen " + punisher, "Снял предупреждение: " + punisher + " — проверь 4.11"));
				out.append(Component.literal(" "));
				out.append(click(p3, "mbopen " + victim, "С кого сняли предупреждение: " + victim));
			} else {
				out.append(click(p3, "mbopen " + victim, "С кого сняли наказание: " + victim));
				out.append(Component.literal(" "));
				out.append(click(p1, "mbopen " + punisher, "Снял наказание: " + punisher + " — проверь 4.11"));
			}
			out.append(Component.literal(" "));
			out.append(original);
			return out;
		}
		// [По попе] открывает автора наказания, [Пощадить] снимает его,
		// [Раненый] открывает карточку получившего наказание.
		out.append(click(p1, "mbopen " + punisher, "Кто выдал " + punisher));
		out.append(click(p2, "mbpardon " + type + " " + victim, "Снять " + type + " с " + victim));
		// Тег пострадавшего — часть обязательного старого интерфейса.
		out.append(click(p3, "mbopen " + victim, "Жертва " + victim));
		out.append(Component.literal(" "));
		out.append(original);
		return out;
	}

	private static String[] parseHist(String plain) {
		if (plain == null || isClanMuteNotice(plain)) return null;
		if (!isStaffPunishBroadcast(plain) && isPlayerTalkLine(plain)) return null;
		plain = stripColors(plain);
		String antiCheatVictim = PunishmentBroadcastParser.antiCheatKickTarget(plain);
		if (antiCheatVictim != null) return new String[] {antiCheatVictim, null, "kick", "victimOnly"};
		if (ARROW_RE.matcher(plain).find()) return null;
		Matcher m = KICK_INV.matcher(plain);
		if (m.find()) return new String[] {m.group(1), m.group(2), "kick"};
		m = KICK_LOOSE.matcher(plain);
		if (m.find()) return new String[] {m.group(1), m.group(2), "kick"};
		m = MUTE_BLOCK.matcher(plain);
		if (m.find()) return new String[] {m.group(1), m.group(1), "mute", "solo"};
		m = CHAT_CLEARED.matcher(plain);
		if (m.find()) return new String[] {m.group(1), m.group(1), "clear", "solo"};
		m = SELF_PUNISH.matcher(plain);
		if (m.find()) {
			String victim = localAccountNick();
			String punisher = trustedAccountNick(m.group(2));
			if (victim == null || punisher == null || isBadNick(punisher)) return null;
			return new String[] {victim, punisher, kind(m.group(1))};
		}
		m = SELF_WARN.matcher(plain);
		if (m.find()) {
			String victim = localAccountNick();
			String punisher = trustedAccountNick(m.group(1));
			if (victim == null || punisher == null || isBadNick(punisher)) return null;
			return new String[] {victim, punisher, "warn"};
		}
		m = JAIL_LIVE.matcher(plain);
		if (m.find()) return new String[] {m.group(2), m.group(1), "jail"};
		m = JAIL_RELEASE_ACTIVE.matcher(plain);
		if (m.find()) return new String[] {m.group(2), m.group(1), "jail", "done"};
		m = JAIL_RELEASE_PASSIVE.matcher(plain);
		if (m.find()) return new String[] {m.group(1), m.group(2), "jail", "done"};
		m = UNWARN_TAKE.matcher(plain);
		if (m.find()) return new String[] {m.group(2), m.group(1), "warn", "done"};
		m = UNMUTE_LIVE.matcher(plain);
		if (m.find()) return new String[] {m.group(2), m.group(1), "mute", "done"};
		m = UNBAN_LIVE.matcher(plain);
		if (m.find()) return new String[] {m.group(2), m.group(1), "ban", "done"};
		String[] undo = extractUndoPair(plain);
		if (undo != null) return undo;
		m = JAIL_HIST.matcher(plain);
		if (m.find()) return new String[] {m.group(1), m.group(2), "jail"};
		m = WARN_GIVE.matcher(plain);
		if (m.find()) return new String[] {m.group(2), m.group(1), "warn"};
		m = BAN_GIVE.matcher(plain);
		if (m.find()) return new String[] {m.group(2), m.group(1), "ban"};
		m = MUTE_GIVE.matcher(plain);
		if (m.find()) return new String[] {m.group(2), m.group(1), "mute"};
		m = HIST.matcher(plain);
		if (m.find()) return new String[] {m.group(1), m.group(3), kind(m.group(2))};
		m = HIST_ANY.matcher(plain);
		if (m.find()) return new String[] {m.group(1), m.group(3), kind(m.group(2))};
		m = UNDO.matcher(plain);
		if (m.find()) {
			String t = m.group(2).toLowerCase(Locale.ROOT);
			return new String[] {m.group(1), m.group(3), t.contains("бан") ? "ban" : "mute", "done"};
		}
		m = HIST_CANCEL.matcher(plain);
		/* Оставляем прежнюю привязку имён для «отменено предупреждение»;
		   donePunisherFirst меняет только порядок отображения кнопок. */
		if (m.find()) return new String[] {m.group(1), m.group(2), "warn", "donePunisherFirst"};
		m = LIVE.matcher(plain);
		if (m.find()) return new String[] {m.group(3), m.group(1), kind(m.group(2))};
		m = HIST_SOLO.matcher(plain);
		if (m.find()) return new String[] {m.group(1), null, kind(m.group(2))};
		return null;
	}

	private static String[] extractUndoPair(String plain) {
		if (plain == null || isPlayerTalkLine(plain)) return null;
		if (ARROW_RE.matcher(plain).find()) return null;
		if (!UNDO_LOOSE.matcher(plain).find()) return null;
		String low = plain.toLowerCase(Locale.ROOT);
		String type = "mute";
		if (low.contains("пред")) type = "warn";
		else if (low.contains("бан")) type = "ban";
		ArrayList<String> nicks = new ArrayList<>();
		Matcher mx = MIX_TOKEN.matcher(stripColors(plain));
		while (mx.find()) {
			String n = mx.group();
			if (isBadNick(n)) continue;
			if (!nicks.contains(n)) nicks.add(n);
		}
		if (nicks.size() < 2) return null;
		String punisher = nicks.get(0);
		String victim = nicks.get(nicks.size() - 1);
		if (sameNick(punisher, victim)) return null;
		return new String[] {victim, punisher, type, "done"};
	}

	private static String resolveNick(String parsed, List<String> tree, String other) {
		if (parsed != null && !parsed.isBlank()) {
			String exact = trustedAccountNick(parsed);
			if (exact != null) return isBadNick(exact) ? null : exact;
			String c = menuNick(parsed);
			if (c != null) return c;
			c = menuNick(parsed.replace("~", "").trim());
			return c;
		}
		for (String t : tree) {
			if (t == null) continue;
			if (other != null && t.equalsIgnoreCase(other)) continue;
			return t;
		}
		return null;
	}

	private static void collectNicks(Component c, List<String> out) {
		if (c == null) return;
		String n = nickFromStyle(c.getStyle());
		if (n != null && !out.contains(n)) out.add(n);
		for (Component s : c.getSiblings()) collectNicks(s, out);
	}

	private static List<String> latinFromPlain(String plain) {
		ArrayList<String> out = new ArrayList<>();
		if (plain == null) return out;
		Matcher m = NICK_RE.matcher(plain);
		while (m.find()) {
			String n = cleanNick(m.group(1));
			if (n != null && !out.contains(n)) out.add(n);
		}
		return out;
	}

	public static String realNick(Component c) {
		if (c == null) return null;
		String plain = c.getString();
		String speaker = clanSaySpeaker(plain);
		if (speaker == null) speaker = speakerBeforeArrow(plain);
		if (speaker != null) {
			String real = resolveSpeaker(speaker, c);
			if (real != null) return real;
		}
		String latin = extractNickPlain(plain);
		if (latin != null) {
			String real = lookupShown(latin);
			return real != null ? real : latin;
		}
		return nickFromHoverWrite(c);
	}

	private static String clanSaySpeaker(String plain) {
		if (plain == null) return null;
		Matcher m = CLAN_SAY.matcher(stripColors(plain));
		if (!m.find()) return null;
		String s = stripPretty(m.group(2));
		if (s.isEmpty()) return null;
		String low = s.toLowerCase(Locale.ROOT);
		if (JUNK.contains(low) || RANK_JUNK.contains(low) || WORD_JUNK.contains(low)) return null;
		return s;
	}

	private static String resolveSpeaker(String shown, Component msg) {
		return resolveOriginal(shown, msg, msg == null ? "" : msg.getString());
	}

	private static String resolveOriginal(String shown, Component msg, String plain) {
		if (shown == null) return null;
		boolean nickName = isNickname(shown, plain);
		String want = stripPretty(shown);
		String cached = cacheGet(shown);
		if (cached != null && !isNickFragment(want, cached) && !(nickName && sameNick(cached, want))) {
			rememberDisplay(shown, cached);
			return cached;
		}
		String packet = playerNick(packetNick());
		if (packet != null && !isNickFragment(want, packet) && !(nickName && sameNick(packet, want))) {
			rememberDisplay(shown, packet);
			return packet;
		}
		String fromLeaf = originalFromSpeakerLeaf(msg, shown);
		if (fromLeaf != null && !isNickFragment(want, fromLeaf) && !(nickName && fromLeaf.equalsIgnoreCase(want))) {
			String mapped = lookupShown(fromLeaf);
			if (mapped != null && !isNickFragment(want, mapped)) return mapped;
			return fromLeaf;
		}
		String fromTilde = originalFromTildeLeaf(msg, shown);
		if (fromTilde != null && !isNickFragment(want, fromTilde) && !(nickName && fromTilde.equalsIgnoreCase(want))) {
			return fromTilde;
		}
		String fromHover = originalFromChatHovers(msg, shown);
		if (fromHover != null && !isNickFragment(want, fromHover) && !(nickName && fromHover.equalsIgnoreCase(want))) {
			rememberDisplay(shown, fromHover);
			return fromHover;
		}
		String real = lookupShown(shown);
		if (real != null && !isNickFragment(want, real) && !(nickName && real.equalsIgnoreCase(want))) return real;
		if (nickName) return fromHover;
		real = menuNick(shown);
		if (real != null) return real;
		return want.isEmpty() ? null : want;
	}

	private static String originalFromHoverString(String t) {
		if (t == null || t.isBlank()) return null;
		String first = t;
		int nl = t.indexOf('\n');
		if (nl > 0) first = t.substring(0, nl);
		first = first.trim();
		String firstPlain = stripColors(first).trim();
		String bare = playerNick(firstPlain);
		if (bare != null) return bare;
		Matcher rn = RANK_HOVER.matcher(firstPlain);
		if (rn.find()) {
			String n = playerNick(rn.group(1));
			if (n != null && !isBadNick(n)) return n;
		}
		boolean stats = t.contains("Убийств") || t.contains("Смертей") || t.contains("K/D");
		if (stats) {
			Matcher lat = Pattern.compile("(?<![\\p{L}0-9_])([\\p{L}0-9_]{3,16})(?![\\p{L}0-9_])", RX).matcher(firstPlain);
			String last = null;
			String longest = null;
			while (lat.find()) {
				String n = playerNick(lat.group(1));
				if (n == null || isBadNick(n)) continue;
				last = n;
				if (longest == null || (n.length() > longest.length() && !isNickFragment(n, longest))) longest = n;
			}
			if (last != null) return last;
			if (longest != null) return longest;
		}
		rn = RANK_HOVER.matcher(t);
		if (rn.find()) {
			String n = playerNick(rn.group(1));
			if (n != null && !isBadNick(n)) return n;
		}
		Matcher after = Pattern.compile("]\\s*([" + NICK_CHARS + "]{3,16})", RX).matcher(firstPlain);
		if (after.find()) {
			String n = playerNick(after.group(1));
			if (n != null && !isBadNick(n)) return n;
		}
		Matcher wm = WRITE_NICK.matcher(t);
		if (wm.find()) {
			String n = menuNick(wm.group(1));
			if (n != null) return n;
		}
		return null;
	}

	private static String hoverText(HoverEvent he) {
		if (he == null) return null;
		if (he instanceof HoverEvent.ShowText st && st.value() != null) return st.value().getString();
		// 26.3: HoverEvent — интерфейс, getClass()/toString() у него не объявлены.
		// Тип известен по action(), значение достаём у конкретной реализации.
		try {
			if (he instanceof HoverEvent.ShowEntity se && se.entity() != null) return se.entity().toString();
			if (he instanceof HoverEvent.ShowItem si && si.item() != null) return si.item().toString();
		} catch (Throwable ignored) {}
		return null;
	}

	private static void harvestStyleHover(Style style, List<String> stats, List<String> any) {
		if (style == null) return;
		collectStyleNicks(style, any);
		String hs = hoverText(style.getHoverEvent());
		if (hs != null && !hs.isBlank()) {
			String n = originalFromHoverString(hs);
			if (n != null && (hs.contains("Убийств") || hs.contains("Смертей") || hs.contains("K/D")) && !stats.contains(n)) {
				stats.add(n);
			}
		}
		String ent = nickFromShowEntity(style.getHoverEvent());
		if (ent != null && !stats.contains(ent)) stats.add(ent);
		String ins = insertionNick(style);
		if (ins != null && !stats.contains(ins) && !any.contains(ins)) {
			/* insertion is usually the account name */
			if (!stats.contains(ins)) stats.add(ins);
		}
	}

	private static void walkHovers(Component c, List<String> stats, List<String> any) {
		if (c == null) return;
		harvestStyleHover(c.getStyle(), stats, any);
		try {
			c.visit((style, text) -> {
				harvestStyleHover(style, stats, any);
				return Optional.empty();
			}, Style.EMPTY);
		} catch (Throwable ignored) {}
		try {
			for (Component s : c.getSiblings()) walkHovers(s, stats, any);
		} catch (Throwable ignored) {}
	}

	private static String statsOriginalFromTree(Component root, String shown) {
		if (root == null) return null;
		ArrayList<String> stats = new ArrayList<>();
		ArrayList<String> any = new ArrayList<>();
		walkHovers(root, stats, any);
		String want = shown == null ? "" : stripPretty(shown).toLowerCase(Locale.ROOT);
		for (int i = stats.size() - 1; i >= 0; i--) {
			String n = stats.get(i);
			if (isStrippedPrefix(shown, n)) continue;
			if (!want.isEmpty() && sameNick(n, shown)) continue;
			return n;
		}
		String header = headerBeforeArrow(stripColors(root.getString())).toLowerCase(Locale.ROOT);
		return pickOriginalNick(any, want, header);
	}

	private static String originalFromChatHovers(Component root, String shown) {
		return statsOriginalFromTree(root, shown);
	}

	private static void addHoverNick(List<String> speaker, List<String> any, String n, String want, String text) {
		if (n == null || isBadNick(n)) return;
		if (!want.isEmpty() && n.equalsIgnoreCase(want)) return;
		if (leafLooksLikeSpeaker(text, want) || (text != null && HAS_TILDE.matcher(text).find())) {
			if (!speaker.contains(n)) speaker.add(n);
		}
		if (!any.contains(n)) any.add(n);
	}

	private static String pickOriginalNick(List<String> cands, String want, String headerLow) {
		if (cands == null || cands.isEmpty()) return null;
		ArrayList<String> notInLine = new ArrayList<>();
		ArrayList<String> latin = new ArrayList<>();
		String wantFold = want == null ? "" : foldNick(want);
		for (String n : cands) {
			String c = playerNick(n);
			if (c == null) continue;
			if (!want.isEmpty() && (c.equalsIgnoreCase(want) || foldNick(c).equals(wantFold) || isNickFragment(want, c))) continue;
			String cl = c.toLowerCase(Locale.ROOT);
			if (!latin.contains(c)) latin.add(c);
			boolean inHeader = headerLow != null && (headerLow.contains(cl) || headerLow.contains(foldNick(c)));
			if (!inHeader && !notInLine.contains(c)) notInLine.add(c);
		}
		if (!notInLine.isEmpty()) return notInLine.get(notInLine.size() - 1);
		if (!latin.isEmpty()) {
			for (String c : latin) {
				if (want.isEmpty() || !c.equalsIgnoreCase(want)) return c;
			}
		}
		for (String n : cands) {
			if (want.isEmpty() || !n.equalsIgnoreCase(want)) return n;
		}
		return null;
	}

	private static List<String> allWriteNicks(Component root) {
		ArrayList<String> out = new ArrayList<>();
		walkStyleNicks(root, out);
		return out;
	}

	private static void walkStyleNicks(Component root, List<String> out) {
		if (root == null || out == null) return;
		try {
			root.visit((style, text) -> {
				collectStyleNicks(style, out);
				return Optional.empty();
			}, Style.EMPTY);
		} catch (Throwable ignored) {}
		try {
			collectStyleNicks(root.getStyle(), out);
			for (Component s : root.getSiblings()) walkStyleNicks(s, out);
		} catch (Throwable ignored) {}
	}

	private static void addHint(List<String> out, String n) {
		n = playerNick(n);
		if (n != null && !out.contains(n) && !isBadNick(n)) out.add(n);
	}

	private static boolean leafLooksLikeSpeaker(String text, String wantLower) {
		if (text == null || wantLower == null || wantLower.isEmpty()) return false;
		String st = stripPretty(text).toLowerCase(Locale.ROOT).replaceAll("[" + TDC + "]+", "");
		String compact = st.replaceAll("[^\\p{L}0-9_]", "");
		if (compact.equals(wantLower)) return true;
		if (st.equals(wantLower) || st.equals("~~" + wantLower)) return true;
		if (st.length() > 40) return false;
		Matcher tk = Pattern.compile("[\\p{L}0-9_]{2,16}", RX).matcher(st);
		while (tk.find()) {
			if (tk.group().equalsIgnoreCase(wantLower)) return true;
		}
		return false;
	}

	private static String originalFromStyle(Style style) {
		if (style == null) return null;
		ArrayList<String> found = new ArrayList<>();
		collectStyleNicks(style, found);
		return found.isEmpty() ? null : found.get(0);
	}

	private static String pickNotShown(List<String> found, String shown) {
		if (found == null || found.isEmpty()) return null;
		String want = shown == null ? "" : stripPretty(shown);
		String best = null;
		for (String n : found) {
			if (n == null || isBadNick(n)) continue;
			if (!want.isEmpty() && (n.equalsIgnoreCase(want) || isNickFragment(shown, n))) continue;
			if (isStrippedPrefix(shown, n)) continue;
			if (best == null || n.length() > best.length()) best = n;
		}
		return best;
	}

	private static String originalFromSpeakerLeaf(Component root, String shown) {
		if (root == null || shown == null) return null;
		String want = stripPretty(shown).toLowerCase(Locale.ROOT);
		if (want.isEmpty()) return null;
		ArrayList<String> found = new ArrayList<>();
		try {
			root.visit((style, text) -> {
				if (text == null) return Optional.empty();
				if (!leafLooksLikeSpeaker(text, want)) return Optional.empty();
				collectStyleNicks(style, found);
				return Optional.empty();
			}, Style.EMPTY);
		} catch (Throwable ignored) {}
		return pickNotShown(found, shown);
	}

	private static String originalFromTildeLeaf(Component root, String shown) {
		if (root == null) return null;
		String want = shown == null ? "" : stripPretty(shown).toLowerCase(Locale.ROOT);
		ArrayList<String> found = new ArrayList<>();
		try {
			root.visit((style, text) -> {
				if (text == null || style == null) return Optional.empty();
				String raw = stripColors(text);
				boolean onlyTildes = raw.replaceAll("[" + TDC + "\\s]", "").isEmpty() && HAS_TILDE.matcher(raw).find();
				boolean shortTilde = (TILDE_NICK.matcher(raw).find() || onlyTildes) && raw.length() <= 24;
				if (!want.isEmpty() && !leafLooksLikeSpeaker(text, want)) return Optional.empty();
				if (want.isEmpty() && !shortTilde) return Optional.empty();
				collectStyleNicks(style, found);
				return Optional.empty();
			}, Style.EMPTY);
		} catch (Throwable ignored) {}
		return pickNotShown(found, shown);
	}

	private static void collectStyleNicks(Style style, List<String> out) {
		if (style == null || out == null) return;
		addHint(out, nickFromShowEntity(style.getHoverEvent()));
		String hs = hoverText(style.getHoverEvent());
		if (hs != null && (hs.contains("Убийств") || hs.contains("Смертей") || hs.contains("K/D"))) {
			addHint(out, originalFromHoverString(hs));
		}
		addHint(out, insertionNick(style));
		addHint(out, originalFromHoverString(hs));
		addHint(out, clickNick(style.getClickEvent()));
	}

	private static String insertionNick(Style style) {
		if (style == null) return null;
		Object raw = call(style, "getInsertion", "insertion");
		String ins = raw instanceof String s ? s : stringify(raw);
		if (ins == null || ins.isBlank() || "null".equals(ins)) return null;
		ins = ins.trim();
		if (ins.startsWith("/")) return nickFromCommand(ins);
		String n = cleanNick(ins);
		if (n != null) return n;
		return nickFromCommand(ins);
	}

	private static String clickNick(ClickEvent ce) {
		if (ce == null) return null;
		if (ce instanceof ClickEvent.SuggestCommand sc) return nickFromCommand(sc.command());
		if (ce instanceof ClickEvent.RunCommand rc) {
			String cmd = rc.command();
			if (cmd != null && !cmd.contains("mbopen") && !cmd.contains("mbpardon")) return nickFromCommand(cmd);
			return null;
		}
		if (ce instanceof ClickEvent.CopyToClipboard cc) return cleanNick(cc.value());
		return nickFromCommand(stringify(call(ce, "command", "value", "contents")));
	}

	/** Resolve the account only from a /msg click on the matching text segment in this exact message. */
	private static String msgClickTargetForDisplay(Component root, String shown) {
		if (root == null || shown == null || shown.isBlank()) return null;
		String want = stripPretty(shown).trim();
		try {
			Optional<String> v = root.visit((style, text) -> {
				if (style == null || text == null) return Optional.empty();
				String target = nickFromMsgClick(style.getClickEvent());
				if (target != null && tokenIsShown(stripColors(text), want)) return Optional.of(target);
				return Optional.empty();
			}, Style.EMPTY);
			if (v != null && v.isPresent()) return v.get();
		} catch (Throwable ignored) {}
		String first = msgClickOriginal(root);
		return first != null && sameNick(first, want) ? first : null;
	}

	private static String currentBroadcastNick(Component message, String parsed) {
		if (parsed == null || parsed.isBlank()) return null;
		if (!hasCustomMarker(parsed)) return trustedAccountNick(parsed);
		String shown = stripPretty(parsed).trim();
		return shown.isBlank() ? null : msgClickTargetForDisplay(message, shown);
	}

	/** Как Tidinari ChatPattern: оригинал в клике /msg Ник, даже если на экране ~~ник. */
	private static String msgClickOriginal(Component root) {
		if (root == null) return null;
		try {
			Optional<String> v = root.visit((style, text) -> {
				if (style == null) return Optional.empty();
				String n = nickFromMsgClick(style.getClickEvent());
				return n == null ? Optional.empty() : Optional.of(n);
			}, Style.EMPTY);
			if (v != null && v.isPresent()) return v.get();
		} catch (Throwable ignored) {}
		String n = nickFromMsgClick(root.getStyle().getClickEvent());
		if (n != null) return n;
		for (Component s : root.getSiblings()) {
			n = msgClickOriginal(s);
			if (n != null) return n;
		}
		return null;
	}

	private static String nickFromMsgClick(ClickEvent ce) {
		/* Как Tidinari 1.2.1: только SuggestCommand «/msg <оригинал>», не RunCommand,
		   не текст клана и не guessed-кеш. Этот click target — источник из текущей строки. */
		if (!(ce instanceof ClickEvent.SuggestCommand sc)) return null;
		String cmd = sc.command();
		if (cmd == null) return null;
		String t = cmd.trim();
		if (t.length() < 5 || t.charAt(0) != '/' || !t.regionMatches(true, 1, "msg", 0, 3)
				|| !Character.isWhitespace(t.charAt(4))) return null;
		String rest = t.substring(5).trim();
		if (rest.isEmpty()) return null;
		int space = rest.indexOf(' ');
		String nick = space < 0 ? rest : rest.substring(0, space);
		return trustedAccountNick(nick);
	}

	private static String nickFromShowEntity(HoverEvent he) {
		if (he == null) return null;
		// 26.3: HoverEvent — интерфейс. Тип определяем по action(), а не по getClass().
		boolean maybe = false;
		Object entity = null;
		try {
			if (he instanceof HoverEvent.ShowEntity se) {
				maybe = true;
				entity = se.entity();
			} else if (he instanceof HoverEvent.ShowText) {
				return null;
			} else if (he instanceof HoverEvent.ShowItem) {
				return null;
			}
		} catch (Throwable ignored) {}
		if (entity == null) {
			try {
				HoverEvent.Action act = he.action();
				String an = act == null ? "" : String.valueOf(act).toLowerCase(Locale.ROOT);
				maybe = an.contains("entity");
			} catch (Throwable ignored) {}
		}
		if (entity == null && maybe) entity = he;
		if (entity == null) return null;
		UUID uuid = findUuid(entity);
		if (uuid != null) {
			String n = nameFromUuid(uuid);
			if (n != null) return n;
		}
		Object name = call(entity, "name", "getName");
		if (name instanceof Optional<?> opt) name = opt.orElse(null);
		if (name instanceof Component c) {
			String n = cleanNick(stripPretty(c.getString()));
			if (n != null) return n;
			n = originalFromHoverString(c.getString());
			if (n != null) return n;
		}
		Object tips = call(entity, "asTooltip", "getTooltip", "tooltip");
		if (tips instanceof Optional<?> opt) tips = opt.orElse(null);
		if (tips instanceof Iterable<?> it) {
			for (Object t : it) {
				String s = t instanceof Component c ? c.getString() : String.valueOf(t);
				String n = originalFromHoverString(s);
				if (n != null) return n;
				n = cleanNick(stripPretty(s));
				if (n != null) return n;
			}
		}
		return null;
	}

	private static UUID findUuid(Object o) {
		if (o instanceof UUID u) return u;
		Object u = call(o, "uuid", "getUuid", "id", "getId");
		if (u instanceof Optional<?> opt) u = opt.orElse(null);
		if (u instanceof UUID uuid) return uuid;
		if (u instanceof String s) {
			try {
				return UUID.fromString(s);
			} catch (Exception ignored) {}
		}
		return null;
	}

	private static String nameFromUuid(UUID uuid) {
		if (uuid == null) return null;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return null;
		try {
			if (mc.getConnection() != null) {
				Object conn = mc.getConnection();
				Object info = null;
				for (String m : new String[] {"getPlayerInfo", "getPlayerListEntry", "getOnlinePlayer"}) {
					try {
						info = conn.getClass().getMethod(m, UUID.class).invoke(conn, uuid);
						if (info != null) break;
					} catch (Throwable ignored) {}
				}
				if (info != null) {
					String real = gpName(call(info, "getProfile", "profile", "getGameProfile"));
					if (real != null) return real;
				}
				for (Object pinfo : mc.getConnection().getOnlinePlayers()) {
					if (pinfo == null) continue;
					Object gp = call(pinfo, "getProfile", "profile", "getGameProfile");
					Object id = call(gp, "id", "getId");
					if (id instanceof Optional<?> opt) id = opt.orElse(null);
					if (uuid.equals(id)) {
						String real = gpName(gp);
						if (real != null) return real;
					}
				}
			}
		} catch (Throwable ignored) {}
		try {
			if (mc.level != null) {
				for (Player p : mc.level.players()) {
					if (p == null) continue;
					Object pid = call(p, "getUUID", "getUuid");
					if (uuid.equals(pid)) {
						String real = gpName(p.getGameProfile());
						if (real != null) return real;
					}
				}
			}
		} catch (Throwable ignored) {}
		return null;
	}

	private static String nickFromHoverWrite(Component c) {
		if (c == null) return null;
		try {
			Optional<String> v = c.visit((style, text) -> {
				if (style == null) return Optional.empty();
				HoverEvent he = style.getHoverEvent();
				if (he instanceof HoverEvent.ShowText st && st.value() != null) {
					String n = originalFromHoverString(st.value().getString());
					if (n != null) return Optional.of(n);
				}
				return Optional.empty();
			}, Style.EMPTY);
			if (v != null && v.isPresent()) return v.get();
		} catch (Throwable ignored) {}
		return null;
	}

	private static String matchOnline(String plain) {
		if (plain == null || plain.isBlank()) return null;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return null;
		String best = null;
		int bestScore = 0;
		try {
			if (mc.getConnection() != null) {
				Iterable<?> list = mc.getConnection().getOnlinePlayers();
				for (Object info : list) {
					if (info == null) continue;
					String real = gpName(call(info, "getProfile", "profile"));
					String tab = stringify(call(info, "getTabListDisplayName", "tabListDisplayName"));
					int score = scoreAgainst(plain, real, tab);
					if (score > bestScore) {
						bestScore = score;
						best = real;
					}
				}
			}
		} catch (Throwable ignored) {}
		try {
			if (mc.level != null) {
				for (Player p : mc.level.players()) {
					if (p == null) continue;
					String real = gpName(p.getGameProfile());
					String display = null;
					try {
						display = p.getDisplayName().getString();
					} catch (Throwable ignored) {}
					int score = scoreAgainst(plain, real, display);
					if (score > bestScore) {
						bestScore = score;
						best = real;
					}
				}
			}
		} catch (Throwable ignored) {}
		return bestScore >= 60 ? best : null;
	}

	private static String adWriter(Component c, String plain) {
		String src = stripColors(plain == null ? "" : plain);
		Matcher m = AD_WRITER.matcher(src);
		if (m.find()) return m.group(2);
		return adWriterTree(c);
	}

	private static String adWriterTree(Component c) {
		if (c == null) return null;
		try {
			HoverEvent he = c.getStyle() == null ? null : c.getStyle().getHoverEvent();
			if (he instanceof HoverEvent.ShowText st && st.value() != null) {
				Matcher m = AD_WRITER.matcher(st.value().getString());
				if (m.find()) return m.group(2);
			}
		} catch (Throwable ignored) {}
		for (Component s : c.getSiblings()) {
			String n = adWriterTree(s);
			if (n != null) return n;
		}
		try {
			Optional<String> v = c.visit((style, text) -> {
				if (text != null) {
					Matcher m = AD_WRITER.matcher(text);
					if (m.find()) return Optional.of(m.group(2));
				}
				if (style != null && style.getHoverEvent() instanceof HoverEvent.ShowText st && st.value() != null) {
					Matcher m = AD_WRITER.matcher(st.value().getString());
					if (m.find()) return Optional.of(m.group(2));
				}
				return Optional.empty();
			}, Style.EMPTY);
			if (v != null && v.isPresent()) return v.get();
		} catch (Throwable ignored) {}
		return null;
	}

	private static boolean isServerTag(String n) {
		if (n == null || n.isEmpty()) return false;
		String low = n.toLowerCase(Locale.ROOT);
		if (low.matches("s\\d{1,2}")) return true;
		return low.equals("sur") || low.equals("surv") || low.equals("survival")
				|| low.equals("активен") || low.equals("неактивен")
				|| low.equals("истек") || low.equals("истёк");
	}

	private static boolean isBadNick(String n) {
		if (n == null || n.isEmpty()) return true;
		String low = stripPretty(n).toLowerCase(Locale.ROOT).replace("!", "");
		if (isServerTag(low)) return true;
		if (JUNK.contains(low) || RANK_JUNK.contains(low) || WORD_JUNK.contains(low)
				|| low.contains("правил") || low.contains("превыше") || low.equals("всего")) return true;
		return isPastedOrWord(n, low);
	}

	/*
	 * ── ЗАЩИТА ОТ КОПИПАСТА И ОБЫЧНЫХ СЛОВ ──────────────────────────────
	 * Скриншот ChatPatches: вставленный текст получал кнопки наказаний,
	 * потому что каждое слово разбиралось как «ник». Правила:
	 *   1) в строке есть признаки вставки (очень длинное слово без пробелов,
	 *      перенос строки внутри сообщения, служебные символы) → ник не ищем;
	 *   2) слово целиком — обычное русское слово (есть в словаре или
	 *      оканчивается на типичное окончание) → это не ник;
	 *   3) слово из одних строчных латинских букв длиннее 9 — подозрительно,
	 *      но может быть ником (ник в игре не обязан быть капсом),
	 *      поэтому такие пропускаем только если есть хоть цифра/подчёркивание.
	 */
	private static final java.util.Set<String> RU_ENDINGS = words(
			"ого", "его", "ому", "ему", "ыми", "ими", "ать", "ять", "ить", "еть", "уть", "ться", "тся", "ешь", "ишь",
			"ует", "ают", "яют", "иют", "оть", "ность", "овка", "евка", "ание", "ение", "ация", "овать", "ировать",
			"ился", "илась", "илось", "ились", "уют");

	/**
	 * Безопасный набор строк: дубли и null просто отбрасываются.
	 * Обычный Set.of() на повторе падает и роняет игру при запуске —
	 * именно так и случилось в сборке №13, поэтому только через этот метод.
	 */
	private static java.util.Set<String> words(String... items) {
		java.util.Set<String> out = new java.util.LinkedHashSet<>();
		if (items == null) return out;
		for (String it : items) {
			if (it == null || it.isBlank()) continue;
			out.add(it.trim());
		}
		return java.util.Collections.unmodifiableSet(out);
	}

	private static boolean isPastedOrWord(String raw, String low) {
		if (raw.contains("\n") || raw.contains("\r")) return true;
		// Вставка: слово без пробелов длиной больше 18 символов.
		if (raw.length() > 18) return true;
		// Вставка: в слове есть подряд 3 и больше латинских букв вперемешку
		// со знаками препинания (обычно это URL, код или @ник).
		if (raw.matches(".*[A-Za-zА-Яа-я]{0,3}[.,:;!?&%$№#@]{1,}[A-Za-zА-Яа-я]{0,3}.*")
				&& raw.length() > 12) return true;
		if (low.startsWith("http") || low.startsWith("www.") || low.contains("@")) return true;
		// Обычное русское слово: строчными буквами, без цифр/подчёркиваний.
		if (!PUNISH_WORD.matcher(raw).matches()) return false;
		if (RU_ENDINGS.contains(tail(low, 3)) || RU_ENDINGS.contains(tail(low, 4))
				|| RU_ENDINGS.contains(tail(low, 5))) return true;
		return COMMON_RU.contains(low);
	}

	private static String tail(String s, int n) {
		return s.length() <= n ? s : s.substring(s.length() - n);
	}

	/* Частые слова, которые мод принимал за ники (по скриншотам и логам). */
	private static final java.util.Set<String> COMMON_RU = words(
			"привет", "здравствуйте", "приветствую", "куда", "пошли", "играть", "играем", "сервер", "игрок", "игрока",
			"игроки", "просто", "спасибо", "пожалуйста", "админ", "админа", "модер", "модера", "помогите", "помощь",
			"помог", "координаты", "координата", "варп", "варпе", "варпа", "клан", "клана", "деньги", "монеты",
			"рубли", "лут", "кейс", "кейсы", "сундук", "сундука", "красивый", "красивая", "люблю", "нравится",
			"согласен", "согласна", "миниигра", "минигру", "мини игры", "мини", "игры", "игру", "игре", "магазин",
			"магазина", "работает", "работать", "работают", "телефон", "девушка", "парень", "школа", "школьник",
			"мат", "матный", "оскорб", "правила", "правило", "наказание", "наказали", "наказан", "забанил",
			"забанила", "замутил", "замутила", "разбанил", "размутил", "кикнул", "победили", "победил", "сражались",
			"команда", "команды", "кто", "где", "когда", "почему", "зачем", "можно", "нельзя", "надо", "хочу",
			"хочет", "дайте", "дай", "купите", "купил", "продал", "продам", "сколько", "стоит", "цена", "цену",
			"цены", "лучший", "лучшего", "лучшая", "лучшие", "топ", "топа", "топе", "онлайн", "игроков", "новости",
			"новость", "апдейт", "обновление", "обновили", "проверка", "проверить", "чек", "читер", "читор",
			"читерский", "нытик", "токсик", "агрессия", "агрессивный", "высказывание", "сообщение", "сообщения",
			"писать", "написал", "написала", "говорю", "сказал", "сказала", "говорит", "молчи", "замолчи", "хватит",
			"успокойся", "извини", "сорян", "простите", "извините", "маленький", "большой", "новичок", "нубский",
			"скин", "скины", "тюрьма", "тюрьме", "бан", "баны", "мут", "муты", "варн", "варны", "предупреждение",
			"предупреждения", "баня", "дом", "дома", "база", "базу", "квартира", "квартиру", "территория",
			"территорию", "регион", "красивого", "красивое", "красивые", "красотка", "разбанен", "разбанена",
			"забанен", "забанена", "замучен", "замучена", "нубская", "нубское", "читера", "читеров", "клане",
			"победила", "победа", "победы", "победитель", "дуэли", "дуэль", "проиграл", "проиграла", "выиграл",
			"выиграла", "магазине", "отправил", "отправила", "отправили", "виноват", "виновата", "виноваты",
			"бедварс", "бедварса", "скайварс", "скайварса", "эггварс", "постройка", "постройки", "постройку",
			"скриншот", "скриншота", "скриншоты", "доказательство", "доказательства", "жалоба", "жалобу", "жалобы",
			"проверил", "проверила", "проверили", "смотри", "смотрите", "глянь", "гляньте", "слушай", "слушайте",
			"серьёзно", "серьезно", "конечно", "возможно", "наверное", "вероятно", "сегодня", "вчера", "завтра",
			"сейчас", "потом", "позже", "раньше", "спавн", "спавне", "спавна", "лобби", "арена", "арене", "кровать",
			"кровати", "кроватью", "ресурсы", "ресурсов", "алмазы", "алмазов", "незерит", "эндер", "эндера",
			"портала", "портал", "зачарование", "зачарования", "зелье", "зелья", "зелий", "меч", "меча", "мечом",
			"броня", "брони", "броню", "шлем", "шлема", "кирка", "кирки", "кирку", "топор", "топора", "лопата",
			"лопаты", "рыбалка", "рыбалку", "ферма", "ферму", "ферме", "шахта", "шахте", "автошахта", "автошахте",
			"кейса", "кейсе", "лута");

	/* Слово из одних строчных русских/латинских букв — кандидат в «обычное слово». */
	private static final java.util.regex.Pattern PUNISH_WORD =
			java.util.regex.Pattern.compile("[а-яё]{4,}|[a-z]{4,}");

	private static String findChatSpeaker(String plain) {
		if (plain == null) return null;
		String clan = clanSaySpeaker(plain);
		if (clan != null) return clan;
		String s = headerBeforeArrow(stripColors(plain));
		int plus = s.indexOf(" + ");
		if (plus < 0) plus = s.indexOf("+");
		if (plus > 0) s = s.substring(0, plus);
		Matcher t = TILDE_NICK.matcher(s);
		String tilde = null;
		boolean emptyTilde = false;
		while (t.find()) {
			String g = t.group(1);
			if (g == null || g.isEmpty()) emptyTilde = true;
			else if (!isBadNick(g)) tilde = g;
		}
		if (tilde != null) return tilde;
		if (emptyTilde) return "";
		Matcher mot = Pattern.compile("(?:[" + TDC + "]{1,8})?([" + MIX + "]{1,16})\\s*Правила", RX).matcher(s);
		String last = null;
		while (mot.find()) {
			if (!isBadNick(mot.group(1))) last = mot.group(1);
		}
		if (last != null) return last;
		Matcher afterRank = Pattern.compile("(?:\\]|\\))\\s*(?:[" + TDC + "]{1,8})?([" + MIX + "]{1,16})", RX).matcher(s);
		String after = null;
		while (afterRank.find()) {
			if (!isBadNick(afterRank.group(1))) after = afterRank.group(1);
		}
		if (after != null) return after;
		Matcher mix = MIX_TOKEN.matcher(s);
		String mixed = null;
		while (mix.find()) {
			String g = mix.group();
			if (!isBadNick(g) && canBeNick(g)) mixed = g;
		}
		if (mixed != null) return mixed;
		String suf = speakerWithSuffix(s);
		if (suf != null) return suf;
		return speakerBeforeArrow(s);
	}

	private static String speakerWithSuffix(String plain) {
		if (plain == null) return null;
		Matcher m = NICK_SUFFIX_ARROW.matcher(stripColors(plain));
		String last = null;
		while (m.find()) {
			String s = stripPretty(m.group(2));
			if (s.length() < 2) continue;
			String low = s.toLowerCase(Locale.ROOT);
			if (JUNK.contains(low) || RANK_JUNK.contains(low) || WORD_JUNK.contains(low)) continue;
			if (low.contains("правил") || low.contains("превыше") || low.equals("всего")) continue;
			last = s;
		}
		return last;
	}

	private static String speakerBeforeArrow(String plain) {
		if (plain == null) return null;
		plain = stripColors(plain);
		Matcher m = BEFORE_ARROW.matcher(plain);
		String last = null;
		while (m.find()) {
			String s = m.group(2);
			if (s == null) continue;
			s = stripPretty(s).replace("!", "");
			String low = s.toLowerCase(Locale.ROOT);
			if (JUNK.contains(low) || RANK_JUNK.contains(low) || WORD_JUNK.contains(low)) continue;
			if (low.contains("правил") || low.contains("превыше") || low.equals("всего")) continue;
			last = s;
		}
		return last;
	}

	private static String lookupShown(String shown) {
		if (shown == null) return null;
		boolean tilde = shown.contains("~");
		shown = stripPretty(shown);
		if (shown.isEmpty()) return null;
		String want = shown.toLowerCase(Locale.ROOT);
		if (JUNK.contains(want) || RANK_JUNK.contains(want) || WORD_JUNK.contains(want)) return null;
		String cached = cacheGet(shown);
		if (cached != null) return cached;
		harvestOnline();
		cached = cacheGet(shown);
		if (cached != null) return cached;
		String mapped = null;
		String same = null;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return tilde ? null : cleanNick(shown);
		try {
			if (mc.getConnection() != null) {
				for (Object info : mc.getConnection().getOnlinePlayers()) {
					if (info == null) continue;
					String real = gpName(call(info, "getProfile", "profile", "getGameProfile"));
					String tab = stringify(call(info, "getTabListDisplayName", "tabListDisplayName",
							"getDisplayName", "displayName", "getName"));
					if (displayMatches(tab, want) || displayMatches(real, want)) {
						if (real != null && !sameNick(real, shown)) mapped = real;
						else if (real != null) same = real;
					}
				}
			}
		} catch (Throwable ignored) {}
		try {
			if (mc.level != null) {
				for (Player p : mc.level.players()) {
					String real = gpName(p.getGameProfile());
					String d = null;
					try {
						d = p.getDisplayName().getString();
					} catch (Throwable ignored) {}
					if (displayMatches(d, want) || displayMatches(real, want)) {
						if (real != null && !sameNick(real, shown)) mapped = real;
						else if (real != null) same = real;
					}
				}
			}
		} catch (Throwable ignored) {}
		if (mapped != null) {
			rememberDisplay(shown, mapped);
			return mapped;
		}
		if (tilde) return null;
		if (same != null) return same;
		return cleanNick(shown);
	}

	public static void notePlayer(Player pl) {
		if (pl == null) return;
		long now = System.currentTimeMillis();
		UUID id = gpUuid(pl);
		if (id != null && id.equals(lastNoteId) && now - lastNoteMs < 1500) return;
		lastNoteMs = now;
		lastNoteId = id;
		harvestOneOnline(pl, pl);
	}

	private static void harvestOnline() {
		long now = System.currentTimeMillis();
		if (now - lastHarvestMs < 2000) {
			flushCaches(false);
			return;
		}
		lastHarvestMs = now;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return;
		try {
			if (mc.getConnection() != null) {
				for (Object info : mc.getConnection().getOnlinePlayers()) harvestOneOnline(info, null);
			}
		} catch (Throwable ignored) {}
		flushCaches(false);
	}

	private static UUID gpUuid(Object gp) {
		if (gp == null) return null;
		if (gp instanceof UUID u) return u;
		if (gp instanceof Player pl) {
			try {
				Object pid = call(pl, "getUUID", "getUuid", "uuid");
				if (pid instanceof UUID u) return u;
			} catch (Throwable ignored) {}
		}
		Object inner = call(gp, "gameProfile", "partialProfile", "profile", "getGameProfile", "getProfile", "data");
		if (inner != null && inner != gp) {
			UUID nested = gpUuidDirect(inner);
			if (nested != null) return nested;
		}
		return gpUuidDirect(gp);
	}

	private static UUID gpUuidDirect(Object gp) {
		if (gp == null) return null;
		if (gp instanceof UUID u) return u;
		Object id = call(gp, "getId", "id", "getUUID", "getUuid", "uuid");
		if (id instanceof UUID u) return u;
		if (id instanceof String s) {
			try { return UUID.fromString(s); } catch (Exception ignored) {}
		}
		try {
			var rcs = gp.getClass().getRecordComponents();
			if (rcs != null) {
				for (var rc : rcs) {
					Object v = unwrapOpt(rc.getAccessor().invoke(gp));
					if (v instanceof UUID u) return u;
				}
			}
		} catch (Throwable ignored) {}
		try {
			for (var f : gp.getClass().getDeclaredFields()) {
				if (f.getType() != UUID.class) continue;
				f.setAccessible(true);
				Object v = f.get(gp);
				if (v instanceof UUID u) return u;
			}
		} catch (Throwable ignored) {}
		return findUuid(gp);
	}

	private static void bindUuidByDisplay(String shown, String original) {
		if (!canBeNick(shown) || !canBeNick(original)) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return;
		UUID found = null;
		int hits = 0;
		try {
			if (mc.getConnection() != null) {
				for (Object info : mc.getConnection().getOnlinePlayers()) {
					if (info == null) continue;
					Object gp = call(info, "getProfile", "profile", "getGameProfile", "gameProfile");
					UUID id = gpUuid(gp);
					if (id == null) continue;
					String real = gpName(gp);
					Component tab = asComponent(call(info, "getTabListDisplayName", "tabListDisplayName",
							"getDisplayName", "displayName"));
					String tabText = tab != null ? tab.getString() : null;
					boolean hit = displayMatches(tabText, shown) || displayMatches(real, shown)
							|| displayMatches(tabText, original) || sameNick(real, original);
					if (!hit) continue;
					found = id;
					hits++;
					if (hits > 1) return;
				}
			}
		} catch (Throwable ignored) {}
		if (hits == 1 && found != null) {
			UUID_ORIGINAL.put(found, original);
			saveUuidCache();
		}
	}

	private static boolean tokenIsShown(String text, String shown) {
		if (text == null || shown == null) return false;
		if (sameNick(stripPretty(text), shown)) return true;
		Matcher t = TILDE_NICK.matcher(text);
		while (t.find()) {
			if (sameNick(t.group(1), shown)) return true;
		}
		Matcher n = NICK_RE.matcher(stripPretty(text));
		while (n.find()) {
			String tok = n.group(1);
			if (sameNick(tok, shown) && !isNickFragment(tok, shown) && !isNickFragment(shown, tok)) return true;
		}
		return false;
	}

	private static String profileNameOfUuid(UUID id) {
		if (id == null) return null;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return null;
		try {
			if (mc.getConnection() != null) {
				for (Object info : mc.getConnection().getOnlinePlayers()) {
					Object gp = call(info, "getProfile", "profile", "getGameProfile", "gameProfile");
					if (id.equals(gpUuid(gp)) || id.equals(gpUuid(info))) {
						String real = gpName(gp);
						if (real != null && canBeNick(real)) return real;
					}
				}
			}
		} catch (Throwable ignored) {}
		try {
			if (mc.level != null) {
				for (Player p : mc.level.players()) {
					Object pid = call(p, "getUUID", "getUuid", "uuid");
					if (id.equals(pid)) {
						String real = gpName(p.getGameProfile());
						if (real != null && canBeNick(real)) return real;
					}
				}
			}
		} catch (Throwable ignored) {}
		return null;
	}

	private static String liveOriginal(String shown) {
		if (shown == null) return null;
		harvestOnline();
		String cached = cacheGet(shown);
		if (cached != null && !sameNick(cached, shown) && canBeNick(cached)) return cached;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return null;
		String found = null;
		int hits = 0;
		try {
			if (mc.getConnection() != null) {
				for (Object info : mc.getConnection().getOnlinePlayers()) {
					if (info == null) continue;
					Object gp = call(info, "getProfile", "profile", "getGameProfile", "gameProfile");
					UUID id = gpUuid(gp);
					if (id == null) id = gpUuid(info);
					String real = gpName(gp);
					Component tab = asComponent(call(info, "getTabListDisplayName", "tabListDisplayName",
							"getDisplayName", "displayName"));
					String tabText = tab != null ? tab.getString() : null;
					boolean hit = tokenIsShown(tabText, shown) || sameNick(real, shown);
					if (!hit) continue;
					String orig = id != null ? UUID_ORIGINAL.get(id) : null;
					if (orig == null || sameNick(orig, shown)) {
						if (tab != null) orig = statsOriginalFromTree(tab, shown);
					}
					if (orig == null || sameNick(orig, shown)) orig = real;
					if (orig == null || !canBeNick(orig) || sameNick(orig, shown) || isNickFragment(shown, orig)) continue;
					found = orig;
					hits++;
					if (id != null) {
						UUID_ORIGINAL.put(id, orig);
						saveUuidCache();
					}
				}
			}
		} catch (Throwable ignored) {}
		if (hits == 1 && found != null) return found;
		if (cached != null && !sameNick(cached, shown)) return cached;
		return hits >= 1 ? found : null;
	}

	private static String originalByUuidOrTab(String shown) {
		return liveOriginal(shown);
	}

	private static void harvestOneOnline(Object info, Player player) {
		if (info == null && player == null) return;
		Object src = info != null ? info : player;
		Object gp = call(src, "getProfile", "profile", "getGameProfile", "gameProfile");
		if (gp == null && player != null) {
			try { gp = player.getGameProfile(); } catch (Throwable ignored) {}
		}
		UUID id = gpUuid(gp);
		if (id == null && player != null) {
			try {
				Object pid = call(player, "getUUID", "getUuid", "uuid");
				if (pid instanceof UUID u) id = u;
			} catch (Throwable ignored) {}
		}
		String real = gpName(gp);
		Component tab = asComponent(call(src, "getTabListDisplayName", "tabListDisplayName",
				"getDisplayName", "displayName", "tabListName", "getTabListName"));
		if (tab == null && player != null) {
			try { tab = player.getDisplayName(); } catch (Throwable ignored) {}
		}
		String tabText = tab != null ? tab.getString() : null;
		String shown = nickFromDisplayText(tabText);
		String hoverOrig = null;
		if (tab != null) {
			hoverOrig = statsOriginalFromTree(tab, shown == null ? "" : shown);
			if (hoverOrig == null) hoverOrig = originalFromChatHovers(tab, shown == null ? "" : shown);
		}
		String stored = id != null ? UUID_ORIGINAL.get(id) : null;
		String orig = stored;
		if (orig == null || (shown != null && sameNick(orig, shown))) orig = hoverOrig;
		if (orig == null || (shown != null && sameNick(orig, shown))) orig = real;
		if (shown != null && canBeNick(shown) && orig != null && canBeNick(orig)
				&& !sameNick(shown, orig) && !isNickFragment(shown, orig)) {
			if (stored != null || (hoverOrig != null && !sameNick(hoverOrig, shown))) rememberDisplay(shown, orig);
			else rememberDisplayWeak(shown, orig);
		}
		if (id != null && orig != null && canBeNick(orig) && (shown == null || !sameNick(shown, orig))) {
			UUID_ORIGINAL.put(id, orig);
			saveUuidCache();
		}
		String snap = (shown != null && canBeNick(shown)) ? shown : real;
		if (id != null && snap != null && canBeNick(snap)) {
			String prev = LAST_TAB_NICK.put(id, snap);
			if (prev != null && !sameNick(prev, snap)) {
				String keep = UUID_ORIGINAL.get(id);
				if (keep == null) keep = cacheGet(prev);
				if (keep != null && !sameNick(keep, snap) && canBeNick(keep)) {
					rememberDisplay(snap, keep);
					UUID_ORIGINAL.put(id, keep);
					saveUuidCache();
				}
			}
		}
	}

	private static String nickFromDisplayText(String tabText) {
		if (tabText == null || tabText.isBlank()) return null;
		String t = nickFromTilde(tabText);
		if (t != null && canBeNick(t)) return t;
		t = findChatSpeaker(tabText);
		if (t != null && canBeNick(t)) return t;
		t = stripPretty(tabText);
		if (canBeNick(t)) return t;
		return null;
	}

	private static ArrayList<String> reflectStrings(Object o) {
		ArrayList<String> out = new ArrayList<>();
		if (o == null) return out;
		try {
			for (var m : o.getClass().getMethods()) {
				if (m.getParameterCount() != 0) continue;
				if (m.getDeclaringClass() == Object.class) continue;
				Class<?> rt = m.getReturnType();
				String rn = rt.getName();
				boolean ok = rt == String.class || Component.class.isAssignableFrom(rt)
						|| rt == Optional.class || rn.contains("Component");
				if (!ok) continue;
				try {
					Object v = unwrapOpt(m.invoke(o));
					if (v instanceof String s && !s.isBlank()) out.add(s);
					else if (v instanceof Component c) {
						String s = c.getString();
						if (s != null && !s.isBlank()) out.add(s);
					}
				} catch (Throwable ignored) {}
			}
		} catch (Throwable ignored) {}
		return out;
	}

	private static Object unwrapOpt(Object v) {
		if (v instanceof Optional<?> opt) return opt.orElse(null);
		return v;
	}

	private static Object call(Object o, String... methods) {
		if (o == null) return null;
		for (String m : methods) {
			try {
				Object v = unwrapOpt(o.getClass().getMethod(m).invoke(o));
				if (v != null) return v;
			} catch (Throwable ignored) {}
			try {
				Object v = unwrapOpt(o.getClass().getField(m).get(o));
				if (v != null) return v;
			} catch (Throwable ignored) {}
			try {
				var f = o.getClass().getDeclaredField(m);
				f.setAccessible(true);
				Object v = unwrapOpt(f.get(o));
				if (v != null) return v;
			} catch (Throwable ignored) {}
		}
		return null;
	}

	private static Component asComponent(Object o) {
		o = unwrapOpt(o);
		if (o instanceof Component c) return c;
		return null;
	}

	private static String stringify(Object o) {
		if (o == null) return null;
		o = unwrapOpt(o);
		if (o instanceof Component c) return c.getString();
		return o.toString();
	}

	private static boolean displayMatches(String display, String wantLower) {
		if (display == null || wantLower == null || wantLower.isEmpty()) return false;
		String d = stripPretty(display);
		if (d.isEmpty()) return false;
		String want = wantLower.toLowerCase(Locale.ROOT);
		String wantFold = foldNick(want);
		if (d.toLowerCase(Locale.ROOT).contains(want) || (wantFold.length() >= 2 && foldNick(d).contains(wantFold))) return true;
		Matcher m = Pattern.compile("[\\p{L}0-9_]{2,16}", RX).matcher(d);
		while (m.find()) {
			String tok = m.group();
			if (tok.equalsIgnoreCase(want) || foldNick(tok).equals(wantFold)) return true;
		}
		return false;
	}

	private static String gpName(Object gp) {
		if (gp == null) return null;
		for (String method : new String[] {"name", "getName"}) {
			try {
				Object n = gp.getClass().getMethod(method).invoke(gp);
				if (n == null) continue;
				if (n instanceof Optional<?> opt) n = opt.orElse(null);
				if (n == null) continue;
				String s = n instanceof Component c ? c.getString() : n.toString();
				if (s != null && s.startsWith("Optional[")) {
					int a = s.indexOf('[');
					int b = s.lastIndexOf(']');
					if (a >= 0 && b > a) s = s.substring(a + 1, b);
				}
				s = playerNick(s);
				if (s != null) return s;
			} catch (Throwable ignored) {}
		}
		return null;
	}

	private static int scoreAgainst(String plain, String real, String display) {
		int score = 0;
		if (real != null && containsWord(plain, real)) score = 50 + real.length();
		String d = stripPretty(display);
		if (d.length() >= 3 && plain.contains(d)) {
			score = Math.max(score, 80 + Math.min(d.length(), 24));
		}
		Matcher m = Pattern.compile("[\\p{L}0-9_]{3,16}", RX).matcher(d);
		while (m.find()) {
			String tok = m.group();
			String low = tok.toLowerCase(Locale.ROOT);
			if (RANK_JUNK.contains(low) || WORD_JUNK.contains(low) || JUNK.contains(low)) continue;
			if (containsUniWord(plain, tok)) {
				score = Math.max(score, 90 + Math.min(tok.length(), 16));
			}
		}
		return score;
	}

	private static String stripColors(String s) {
		if (s == null) return "";
		String prev;
		do {
			prev = s;
			s = s.replaceAll("[§&][0-9A-FK-ORa-fk-orx]", "");
			s = s.replaceAll("&#[0-9A-Fa-f]{6}", "");
		} while (!s.equals(prev));
		s = s.replace("§", "").replace("&", "");
		return s.replaceAll("[\\u200B-\\u200D\\uFEFF\\u00AD]", "");
	}

	private static String stripPretty(String s) {
		if (s == null) return "";
		s = stripColors(s).trim();
		int n = 0;
		while (n < s.length() && TDC.indexOf(s.charAt(n)) >= 0) n++;
		if (n >= 2 && n < s.length()) return s.substring(2).trim();
		return s;
	}

	private static String dropStolenColor(String n) {
		if (n == null || n.length() < 4) return n;
		char c = Character.toLowerCase(n.charAt(0));
		if ("abcdefklmnor".indexOf(c) < 0) return n;
		String rest = n.substring(1);
		if (!rest.matches("[A-Za-z0-9_]{3,15}")) return n;
		String fullKey = n.toLowerCase(Locale.ROOT);
		String restKey = rest.toLowerCase(Locale.ROOT);
		boolean fullKnown = NICK_CACHE.containsKey(fullKey) || NICK_CACHE.containsValue(n);
		boolean restKnown = NICK_CACHE.containsKey(restKey) || NICK_CACHE.containsValue(rest);
		if (!fullKnown && restKnown) return rest;
		return n;
	}

	private static String cleanNick(String n) {
		if (n == null) return null;
		n = stripPretty(n);
		if (n.startsWith("/")) n = n.substring(1);
		n = dropStolenColor(n);
		if (n.length() < 1 || n.length() > 16) return null;
		if (!n.matches("[" + NICK_CHARS + "]+")) return null;
		if (JUNK.contains(n.toLowerCase(Locale.ROOT))) return null;
		return n;
	}

	private static String playerNick(String n) {
		String c = cleanNick(n);
		if (c != null) return c;
		return menuNick(n);
	}

	private static boolean containsWord(String plain, String nick) {
		if (plain == null || nick == null || nick.length() < 3) return false;
		return Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(nick) + "(?![A-Za-z0-9_])",
				Pattern.CASE_INSENSITIVE).matcher(plain).find();
	}

	private static boolean containsUniWord(String plain, String word) {
		if (plain == null || word == null || word.length() < 2) return false;
		return Pattern.compile("(?<![\\p{L}0-9_])" + Pattern.quote(word) + "(?![\\p{L}0-9_])", RX)
				.matcher(plain).find();
	}

	private static String nickFromTree(Component c) {
		if (c == null) return null;
		try {
			Optional<String> v = c.visit((style, text) -> {
				String n = nickFromStyle(style);
				if (n != null) return Optional.of(n);
				return Optional.empty();
			}, Style.EMPTY);
			if (v != null && v.isPresent()) return v.get();
		} catch (Throwable ignored) {}
		String n = nickFromStyle(c.getStyle());
		if (n != null) return n;
		for (Component s : c.getSiblings()) {
			n = nickFromTree(s);
			if (n != null) return n;
		}
		return null;
	}

	private static String nickFromStyle(Style style) {
		if (style == null) return null;
		ArrayList<String> found = new ArrayList<>();
		collectStyleNicks(style, found);
		if (!found.isEmpty()) {
			String first = found.get(0);
			String mapped = NICK_CACHE.get(first.toLowerCase(Locale.ROOT));
			return mapped != null ? mapped : first;
		}
		HoverEvent he = style.getHoverEvent();
		if (he != null) {
			// 26.3: HoverEvent — интерфейс, toString() не объявлен. Берём текст подсказки.
			String t = hoverText(he);
			if (t != null) {
				Matcher wm = WRITE_NICK.matcher(t);
				if (wm.find()) {
					String n = cleanNick(wm.group(1));
					if (n != null) return n;
				}
			}
		}
		return null;
	}

	private static String nickFromCommand(String cmd) {
		if (cmd == null || cmd.isBlank()) return null;
		String t = cmd.trim();
		if (t.startsWith("/")) t = t.substring(1);
		Matcher m = CMD_NICK.matcher(t);
		if (m.find()) return cleanNick(m.group(1));
		Matcher n = NICK_RE.matcher(t);
		String last = null;
		while (n.find()) {
			String c = cleanNick(n.group(1));
			if (c != null) last = c;
		}
		return last;
	}

	private static String extractNickPlain(String plain) {
		if (plain == null || plain.isBlank()) return null;
		String s = stripColors(plain);
		s = s.replaceAll("/[A-Za-z0-9_\\-]+(?:\\s+[A-Za-z0-9_\\-]+)*", " ");
		s = s.replaceAll("\\[\\d{1,2}:\\d{2}(?::\\d{2})?]", " ");
		s = s.replaceAll("\\[(?:G|L|I|P|!|MSG|PM|CLAN)]", " ");
		s = s.replaceAll("\\([^)]{0,40}\\)", " ");
		s = s.replaceAll("\\[[^\\]]{0,40}]", " ");
		s = s.replaceAll("[❤♥♥\\u2764\\u2665~]+", " ");
		Matcher arrow = ARROW_NICK.matcher(s);
		if (arrow.find()) {
			String n = cleanNick(arrow.group(1));
			if (n != null) return n;
		}
		Matcher m = NICK_RE.matcher(s);
		while (m.find()) {
			String n = cleanNick(m.group(1));
			if (n != null) return n;
		}
		return null;
	}

	private static final Pattern SHOW_RE = Pattern.compile(
			"(?<![\\p{L}0-9_])([~]*[\\p{L}_][\\p{L}0-9_]{1,31})(?![\\p{L}0-9_])", RX);

	private static String displayNick(String plain) {
		if (plain == null || plain.isBlank()) return null;
		String s = plain;
		s = s.replaceAll("\\[\\d{1,2}:\\d{2}(?::\\d{2})?]", " ");
		s = s.replaceAll("\\[(?:G|L|I|P|!|MSG|PM|CLAN)]", " ");
		s = s.replaceAll("\\([^)]{0,40}\\)", " ");
		s = s.replaceAll("\\[[^\\]]{0,40}]", " ");
		s = s.replaceAll("[❤♥\\u2764\\u2665]+", " ");
		Matcher arrow = Pattern.compile("([~]*[\\p{L}_][\\p{L}0-9_]{1,31})\\s*→", RX).matcher(s);
		if (arrow.find()) {
			String n = shownNick(arrow.group(1));
			if (n != null) return n;
		}
		Matcher m = SHOW_RE.matcher(s);
		while (m.find()) {
			String n = shownNick(m.group(1));
			if (n != null) return n;
		}
		return null;
	}

	private static String nickFromTilde(String plain) {
		if (plain == null) return null;
		Matcher m = TILDE_NICK.matcher(stripColors(plain));
		String last = null;
		while (m.find()) {
			String n = shownNick(m.group(1));
			if (n != null) last = n;
		}
		return last;
	}

	/** Отображаемая часть ~~ника — только для /realname, никогда как цель наказания. */
	private static String customDisplayFromTilde(String plain) {
		if (plain == null) return null;
		Matcher m = TILDE_NICK.matcher(stripColors(plain));
		String last = null;
		while (m.find()) {
			String n = stripPretty(m.group(1)).trim();
			if (n.isEmpty() || n.length() > 16) continue;
			if (!n.matches("[" + DISPLAY_CHARS + "]{1,16}")) continue;
			last = n;
		}
		return last;
	}

	private static String shownNick(String n) {
		if (n == null) return null;
		n = stripPretty(n.trim());
		if (n.isEmpty() || n.length() > 16) return null;
		if (JUNK.contains(n.toLowerCase(Locale.ROOT))) return null;
		if (isServerTag(n)) return null;
		return n;
	}

	private static String kind(String raw) {
		if (raw == null) return "mute";
		String s = raw.toLowerCase(Locale.ROOT);
		if (s.contains("бан")) return "ban";
		if (s.contains("пред") || s.contains("варн")) return "warn";
		if (s.contains("кик")) return "kick";
		return "mute";
	}

	/*
	 * Метки, которые ставит сам сервер MineBlaze (CoreProtect, история наказаний).
	 * Свою такую же кнопку поверх серверной не добавляем.
	 */
	private static final java.util.Set<String> SERVER_LABELS = java.util.Set.of(
			"выдать", "по попе", "пощадить", "раненый", "наказать",
			"мут", "бан", "кик", "варн", "жб", "репорт");

	/**
	 * Уже есть кнопка с такой же видимой подписью в этом куске строки?
	 * Спасает от «[Выдать][Выдать]»: одна кнопка пришла от сервера, вторая —
	 * от мода, либо строка обработалась дважды.
	 *
	 * Кнопка — это кусок текста, по которому можно нажать. Обычные слова
	 * сообщения не считаются: раньше из-за слова «выдать» в тексте игрока
	 * кнопка «Выдать» не ставилась, и вместо неё появлялась другая.
	 */
	private static boolean hasSameLabel(Component message, String rawLabel) {
		if (message == null || rawLabel == null) return false;
		String want = labelText(rawLabel);
		if (want.isEmpty()) return false;
		// Подпись кнопки может состоять из нескольких кусков разного цвета с одним
		// и тем же действием и подсказкой — собираем их обратно в одну подпись.
		StringBuilder run = new StringBuilder();
		Object[] button = {null, null}; // действие и подсказка кнопки, которую сейчас собираем
		boolean[] found = {false};
		message.visit((style, text) -> {
			ClickEvent click = style.getClickEvent();
			HoverEvent hover = style.getHoverEvent();
			boolean same = click != null && click.equals(button[0]) && java.util.Objects.equals(hover, button[1]);
			if (!same) {
				if (button[0] != null && runHasLabel(run, want)) {
					found[0] = true;
					return java.util.Optional.of(Boolean.TRUE);
				}
				run.setLength(0);
				button[0] = click;
				button[1] = hover;
			}
			if (click != null) run.append(text);
			return java.util.Optional.empty();
		}, Style.EMPTY);
		return found[0] || (button[0] != null && runHasLabel(run, want));
	}

	/** Собранный текст кнопки (или нескольких кнопок вплотную: «[А][Б]») содержит такую подпись? */
	private static boolean runHasLabel(CharSequence run, String want) {
		String all = run.toString();
		if (labelText(all).equals(want)) return true;
		for (String part : all.split("(?<=])")) {
			if (labelText(part).equals(want)) return true;
		}
		return false;
	}

	/** Своя кнопка: не дублирует уже стоящую такую же (и серверную в том числе). */
	private static MutableComponent clickSafe(String raw, String command, String hover, Component where) {
		if (hasSameLabel(where, raw)) return Component.empty();
		return click(raw, command, hover);
	}

	/**
	 * Своя кнопка рядом с уже поставленными своими же. Пропускается только настоящий
	 * дубль: та же подпись И то же действие. Одинаково подписанные кнопки на разных
	 * игроков («кто выдал» и «кому выдали») — разные кнопки, обе остаются.
	 */
	private static MutableComponent clickOnce(String raw, String command, String hover, Component built) {
		if (hasSameButton(built, raw, command)) return Component.empty();
		return click(raw, command, hover);
	}

	/** Среди кнопок уже есть такая же: с той же подписью и той же командой? */
	private static boolean hasSameButton(Component built, String rawLabel, String command) {
		if (built == null || rawLabel == null || command == null) return false;
		String want = labelText(rawLabel);
		if (want.isEmpty()) return false;
		StringBuilder run = new StringBuilder();
		ClickEvent[] current = {null};
		boolean[] found = {false};
		built.visit((style, text) -> {
			ClickEvent click = style.getClickEvent();
			if (click == null || !click.equals(current[0])) {
				if (isRun(current[0], command) && runHasLabel(run, want)) {
					found[0] = true;
					return java.util.Optional.of(Boolean.TRUE);
				}
				run.setLength(0);
				current[0] = click;
			}
			if (click != null) run.append(text);
			return java.util.Optional.empty();
		}, Style.EMPTY);
		return found[0] || (isRun(current[0], command) && runHasLabel(run, want));
	}

	private static boolean isRun(ClickEvent click, String command) {
		return click instanceof ClickEvent.RunCommand run && command.equals(run.command());
	}

	/** Как в 1.21.4: все &/§ цвета 0–9a–f, жирный &l, курсив &o, подчёркивание &n, зачёркивание &m, сброс &r, &#RRGGBB. */
	private static MutableComponent click(String raw, String command, String hover) {
		Style extra = Style.EMPTY
				.withClickEvent(new ClickEvent.RunCommand(command == null ? "" : command))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal(hover == null ? "" : hover)));
		return legacyAmp(raw, extra);
	}

	private static MutableComponent legacyAmp(String raw, Style extra) {
		if (raw == null || raw.isEmpty()) {
			return Component.literal("").withStyle(extra);
		}
		String s = raw.replace('\u00A7', '&');
		MutableComponent out = Component.empty();
		Style st = Style.EMPTY;
		StringBuilder buf = new StringBuilder();
		int i = 0;
		while (i < s.length()) {
			if (s.charAt(i) == '&' && i + 1 < s.length()) {
				char code = Character.toLowerCase(s.charAt(i + 1));
				if (code == '#' && i + 7 < s.length()) {
					flushLegacy(out, buf, st, extra);
					try {
						int rgb = Integer.parseInt(s.substring(i + 2, i + 8), 16);
						st = Style.EMPTY.withColor(TextColor.fromRgb(rgb));
					} catch (Exception ignored) {
						buf.append(s, i, i + 1);
						i++;
						continue;
					}
					i += 8;
					continue;
				}
				ChatFormatting fmt = ChatFormatting.getByCode(code);
				if (fmt != null) {
					flushLegacy(out, buf, st, extra);
					if (fmt == ChatFormatting.RESET) st = Style.EMPTY;
					// 26.3: ChatFormatting без isColor()/getColor() — цвет определяем по коду.
					// Цветовые коды §0–§f, форматирующие (k–r) идут в applyFormat.
					else if (isColorCode(code)) st = Style.EMPTY.withColor(fmt);
					else st = st.applyFormat(fmt);
					i += 2;
					continue;
				}
			}
			buf.append(s.charAt(i));
			i++;
		}
		flushLegacy(out, buf, st, extra);
		return out;
	}

	private static void flushLegacy(MutableComponent out, StringBuilder buf, Style st, Style extra) {
		if (buf.isEmpty()) return;
		Style merged = st
				.withClickEvent(extra.getClickEvent())
				.withHoverEvent(extra.getHoverEvent());
		out.append(Component.literal(buf.toString()).withStyle(merged));
		buf.setLength(0);
	}

	/** 26.3: ChatFormatting больше не умеет isColor() — цветовые коды §0–§f. */
	private static boolean isColorCode(char code) {
		char c = Character.toLowerCase(code);
		return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
	}
}
