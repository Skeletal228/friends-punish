package net.favouritefriends.punish;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Сроки наказаний в чате: «сколько прошло», «сколько осталось» и кнопка «повторить».
 *
 * Идея взята из MineBlazeUtils (автор tenaiten, лицензия MIT, модуль BlazeCalc):
 * считать остаток от даты выдачи и предлагать повтор одной кнопкой.
 *
 * Здесь переписано под формат сервера, который мы видим в чате:
 *   • «Вася забанен Модератором 14.11.2026 12:30 [4.1] 3d»
 *   • «Вася замучен 15.11.2026 10:00 [4.6] 1d»
 *   • «Вася предупреждён 20.11.2026 [4.8]»
 *   • «Истекает через 2д 3ч», «Осталось 5ч 12м»
 * Дата берётся прямо из строки, поэтому «на глаз» ничего не придумываем.
 */
public final class PunishCalc {
	private PunishCalc() {}

	private static final ZoneId MSK = ZoneId.of("Europe/Moscow");
	private static final DateTimeFormatter DT_FULL = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
	private static final DateTimeFormatter DT_FULL2 = DateTimeFormatter.ofPattern("dd.MM.yy HH:mm");

	/** Глагол наказания в любой форме, которую пишет сервер. */
	private static final Pattern VERB = Pattern.compile(
			"(забанен[ао]?|замучен[ао]?|предупрежд[её]н[ао]?|кикнут[ао]?)",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

	/** Слово перед глаголом — это ник жертвы. */
	private static final Pattern NICK_BEFORE = Pattern.compile(
			"([A-Za-z0-9_А-Яа-яЁёІіЇїЄєҐґ.\\-]{2,16})\\s*$");

	/** Служебные слова, которые не ник. */
	private static final Pattern NOT_NICK = Pattern.compile(
			"^(игрок|игрока|игроку|был|была|было|модератор|модератором|хелпер|хелпером|администратор|" +
					"администратором|донатер|донатером|стажер|стажёр|гл|модер|модером|днем|дня|дней)$",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

	private static final Pattern DATE = Pattern.compile(
			"(\\d{2}\\.\\d{2}\\.\\d{2,4})(?:\\s+(\\d{1,2}:\\d{2}))?");

	private static final Pattern DUR = Pattern.compile(
			"(?<![\\d.])(\\d{1,4})\\s*([dhmдчм])(?![a-zа-я])",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

	private static final Pattern LEFT = Pattern.compile(
			"(?:истека\\w*|осталось|остался|осталась)\\s*(?:через)?\\s*((?:\\d+\\s*[dhmдчм][a-zа-я]*\\s*){1,4})",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

	private static final Pattern RULE = Pattern.compile("\\[(\\d{1,2}\\.\\d{1,2})]");

	private static final Pattern RUS_DUR = Pattern.compile(
			"(\\d+)\\s*(год\\w*|лет|месяц\\w*|недел\\w*|день|дня|дней|час\\w*|минут\\w*|секунд\\w*)",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

	private static final Map<String, Info> CACHE = new ConcurrentHashMap<>();

	public static final class Info {
		public final String victim;
		public final String action;       // ban / mute / warn
		public final long totalMinutes;   // 0 = навсегда или неизвестно
		public final long leftMinutes;    // -1 = неизвестно
		public final String rule;
		public final String command;

		Info(String victim, String action, long total, long left, String rule, String command) {
			this.victim = victim;
			this.action = action;
			this.totalMinutes = total;
			this.leftMinutes = left;
			this.rule = rule;
			this.command = command;
		}
	}

	public static Info parse(String plain) {
		if (plain == null) return null;
		String s = strip(plain);
		if (s.length() < 6) return null;
		Info hit = CACHE.get(s);
		if (hit != null) return hit;

		Info info = null;
		Matcher verb = VERB.matcher(s);
		if (verb.find()) {
			String word = verb.group(1).toLowerCase(Locale.ROOT);
			String action = word.startsWith("забан") ? "ban"
					: word.startsWith("замуч") ? "mute"
					: word.startsWith("предупр") ? "warn" : null;
			if (action != null) {
				String before = s.substring(0, verb.start()).trim();
				String nick = lastNick(before);
				Matcher dm = DATE.matcher(s);
				String date = null;
				String time = null;
				int dateEnd = -1;
				while (dm.find()) {
					date = dm.group(1);
					time = dm.group(2);
					dateEnd = dm.end();
				}
				String tail = dateEnd > 0 ? s.substring(dateEnd) : "";
				long total = 0L;
				boolean forever = tail.toLowerCase(Locale.ROOT).contains("навсегда")
						|| tail.toLowerCase(Locale.ROOT).contains("перманент")
						|| s.toLowerCase(Locale.ROOT).contains("навсегда");
				if (!forever) {
					Matcher dur = DUR.matcher(tail);
					long best = 0L;
					while (dur.find()) {
						long v = minutes(dur.group(1), dur.group(2));
						if (v > 0) best = v;   // берём последнее число со временем
					}
					total = best;
				}
				long passed = date == null ? -1 : minutesSince(date, time);
				long left = (total > 0 && passed >= 0) ? Math.max(0, total - passed) : -1;
				if (nick != null) {
					String rule = firstRule(s);
					String cmd = buildRepeat(action, nick, left, rule);
					info = new Info(nick, action, total, left, rule, cmd);
				}
			}
		}

		if (info == null) {
			Matcher l = LEFT.matcher(s);
			if (l.find()) {
				long left = parseDur(l.group(1));
				if (left > 0) {
					String nick = lastNick(s.substring(0, l.start()).trim());
					info = new Info(nick, guessAction(s), left, left, firstRule(s), null);
				}
			}
		}

		if (info != null) {
			if (CACHE.size() > 500) CACHE.clear();
			CACHE.put(s, info);
		}
		return info;
	}

	/** Подсказка к строке: срок, прошло, осталось, правило. */
	public static Component hover(Info info) {
		if (info == null) return Component.empty();
		MutableComponent out = Component.empty();
		out.append(Component.literal("Жертва: ").withStyle(ChatFormatting.GRAY));
		out.append(Component.literal(info.victim == null ? "?" : info.victim).withStyle(ChatFormatting.WHITE));
		out.append(Component.literal("\nСрок: ").withStyle(ChatFormatting.GRAY));
		if (info.totalMinutes > 0) {
			out.append(Component.literal(human(info.totalMinutes)).withStyle(ChatFormatting.WHITE));
			if (info.leftMinutes >= 0) {
				long passed = Math.max(0, info.totalMinutes - info.leftMinutes);
				out.append(Component.literal("   прошло: ").withStyle(ChatFormatting.GRAY));
				out.append(Component.literal(human(passed)).withStyle(ChatFormatting.YELLOW));
			}
		} else {
			out.append(Component.literal("навсегда").withStyle(ChatFormatting.DARK_RED));
		}
		if (info.totalMinutes > 0 && info.leftMinutes >= 0) {
			out.append(Component.literal("\nОсталось: ").withStyle(ChatFormatting.GRAY));
			out.append(Component.literal(info.leftMinutes == 0 ? "истёк" : human(info.leftMinutes))
					.withStyle(info.leftMinutes == 0 ? ChatFormatting.DARK_GREEN : ChatFormatting.RED));
		}
		if (info.rule != null) {
			out.append(Component.literal("\nПравило: ").withStyle(ChatFormatting.GRAY));
			out.append(Component.literal("[" + info.rule + "]").withStyle(ChatFormatting.AQUA));
		}
		if (info.command != null) {
			out.append(Component.literal("\nЛКМ — повторить с этим сроком").withStyle(ChatFormatting.DARK_GRAY));
		}
		return out;
	}

	/** Кнопка «↻» — повторить наказание с остатком. */
	public static MutableComponent repeatButtonLive(Info info) {
		if (info == null || info.command == null || info.command.isBlank()) return null;
		if (info.totalMinutes > 0 && info.leftMinutes == 0) return null;
		return Component.literal(" \u21bb").withStyle(Style.EMPTY
				.withColor(ChatFormatting.GOLD)
				.withBold(true)
				.withClickEvent(new ClickEvent.RunCommand(info.command))
				.withHoverEvent(new HoverEvent.ShowText(hover(info))));
	}

	private static String buildRepeat(String action, String nick, long left, String rule) {
		if (nick == null) return null;
		String base = switch (action) {
			case "ban" -> "ban ";
			case "mute" -> "mute ";
			default -> "warn ";
		};
		StringBuilder cmd = new StringBuilder("/").append(base).append(nick);
		if ("warn".equals(action)) {
			if (rule != null) cmd.append(" [").append(rule).append(']');
			return cmd.toString();
		}
		if (left > 0) cmd.append(' ').append(humanCmd(left));
		if (rule != null) cmd.append(" [").append(rule).append(']');
		return cmd.toString();
	}

	/** Срок для команды — латиницей, как понимает сервер: «2d3h». */
	public static String humanCmd(long minutes) {
		if (minutes <= 0) return "0m";
		long d = minutes / 1440L;
		long h = (minutes % 1440L) / 60L;
		long m = minutes % 60L;
		StringBuilder sb = new StringBuilder();
		if (d > 0) sb.append(d).append('d');
		if (h > 0) sb.append(h).append('h');
		if (m > 0) sb.append(m).append('m');
		return sb.length() == 0 ? "0m" : sb.toString();
	}

	/** Срок по-русски для подсказки: «2д 3ч 12м». */
	public static String human(long minutes) {
		if (minutes <= 0) return "0м";
		long d = minutes / 1440L;
		long h = (minutes % 1440L) / 60L;
		long m = minutes % 60L;
		StringBuilder sb = new StringBuilder();
		if (d > 0) sb.append(d).append("д ");
		if (h > 0) sb.append(h).append("ч ");
		if (m > 0) sb.append(m).append("м");
		return sb.toString().trim();
	}

	private static long minutes(String digits, String unit) {
		long n;
		try {
			n = Long.parseLong(digits);
		} catch (Exception e) {
			return 0L;
		}
		return switch (Character.toLowerCase(unit.charAt(0))) {
			case 'd', 'д' -> n * 1440L;
			case 'h', 'ч' -> n * 60L;
			default -> n;
		};
	}

	public static long parseDur(String raw) {
		if (raw == null) return 0L;
		String s = raw.toLowerCase(Locale.ROOT);
		if (s.contains("навсегда") || s.contains("перманент")) return 0L;
		long total = 0L;
		Matcher m = DUR.matcher(s);
		while (m.find()) total += minutes(m.group(1), m.group(2));
		if (total > 0) return total;
		Matcher r = RUS_DUR.matcher(s);
		while (r.find()) {
			long n = Long.parseLong(r.group(1));
			String u = r.group(2);
			if (u.startsWith("год") || u.equals("лет")) total += n * 525_600L;
			else if (u.startsWith("месяц")) total += n * 43_200L;
			else if (u.startsWith("недел")) total += n * 10_080L;
			else if (u.startsWith("день") || u.startsWith("дня") || u.startsWith("дней")) total += n * 1_440L;
			else if (u.startsWith("час")) total += n * 60L;
			else if (u.startsWith("минут")) total += n;
			else if (u.startsWith("секунд")) total += Math.max(1L, n / 60L);
		}
		return total;
	}

	private static long minutesSince(String date, String time) {
		if (date == null) return -1L;
		String stamp = time == null || time.isBlank() ? date + " 00:00" : date + " " + time;
		String[] fmts = {"dd.MM.yyyy HH:mm", "dd.MM.yy HH:mm"};
		for (String f : fmts) {
			try {
				LocalDateTime t = LocalDateTime.parse(stamp, DateTimeFormatter.ofPattern(f));
				long min = Duration.between(t.atZone(MSK), ZonedDateTime.now(MSK)).toMinutes();
				return Math.max(0L, min);
			} catch (Exception ignored) {}
		}
		try {
			LocalDate d = LocalDate.parse(date, DateTimeFormatter.ofPattern("dd.MM.yyyy"));
			return Math.max(0L, Duration.between(d.atStartOfDay(MSK), ZonedDateTime.now(MSK)).toMinutes());
		} catch (Exception ignored) {}
		return -1L;
	}

	/** Слово перед глаголом — ник; служебные слова отбрасываем. */
	private static String lastNick(String before) {
		if (before == null || before.isBlank()) return null;
		Matcher m = NICK_BEFORE.matcher(before);
		if (!m.find()) return null;
		String nick = m.group(1);
		if (NOT_NICK.matcher(nick).matches()) return null;
		if (nick.startsWith("~")) return null;
		if (nick.equalsIgnoreCase("игрок")) return null;
		return nick;
	}

	private static String firstRule(String s) {
		Matcher m = RULE.matcher(s);
		return m.find() ? m.group(1) : null;
	}

	private static String guessAction(String s) {
		String l = s.toLowerCase(Locale.ROOT);
		if (l.contains("забан") || l.contains("бан ")) return "ban";
		if (l.contains("мут")) return "mute";
		return "warn";
	}

	/** Метка времени события в МСК по тексту «5 минут назад». */
	public static String moscowStamp(String durationText) {
		long ms = 0L;
		Matcher r = RUS_DUR.matcher(strip(durationText == null ? "" : durationText).toLowerCase(Locale.ROOT));
		while (r.find()) {
			long n = Long.parseLong(r.group(1));
			String u = r.group(2);
			if (u.startsWith("час")) ms += n * 3_600_000L;
			else if (u.startsWith("минут")) ms += n * 60_000L;
			else if (u.startsWith("секунд")) ms += n * 1_000L;
			else if (u.startsWith("день") || u.startsWith("дня") || u.startsWith("дней")) ms += n * 86_400_000L;
			else if (u.startsWith("недел")) ms += n * 604_800_000L;
		}
		ZonedDateTime t = ZonedDateTime.now(MSK).minus(Duration.ofMillis(ms));
		return t.format(DateTimeFormatter.ofPattern("dd.MM.yy HH:mm"));
	}

	public static String strip(String s) {
		if (s == null) return "";
		return s.replaceAll("(?i)\u00a7x(\u00a7[0-9a-f]){6}", "")
				.replaceAll("(?i)\u00a7[0-9a-fk-or]", "")
				.replace('\u00a7', ' ')
				.replaceAll("\\s+", " ")
				.trim();
	}

	public static void clear() {
		CACHE.clear();
	}
}
