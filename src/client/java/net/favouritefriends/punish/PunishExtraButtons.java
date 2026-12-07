package net.favouritefriends.punish;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Быстрые действия под системной строкой: «ещё N наказаний» и «лист истории».
 *
 * Идея взята из MineBlazeUtils (автор tenaiten, лицензия MIT), модули
 * PunishButtons и BlazeCalc: у системных строк бывают полезные кнопки —
 *   [ещё]       → следующее наказание из истории,
 *   [в начало]  → первая страница,
 *
 * Отличие: счётчики и кэш держим на строку, а не на ника, поэтому две
 * одинаковые строки от разных людей не путаются, и кнопки не липнут к
 * сообщениям без даты/срока.
 */
@Environment(EnvType.CLIENT)
public final class PunishExtraButtons {
	private PunishExtraButtons() {}

	/** «Наказания игрока X (3):», «История наказаний X — страница 1/4». */
	private static final Pattern HEADER = Pattern.compile(
			"наказани\\w*\\s+(?:игрока\\s+)?([A-Za-z0-9_А-Яа-яЁёІіЇїЄєҐґ.\\-]{2,16})" +
					".{0,40}?(?:страниц\\w*\\s*)?(\\d{1,3})\\s*(?:/|из)\\s*(\\d{1,3})?",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

	/** «Страница 2 из 5», «[2/5]». */
	private static final Pattern PAGE = Pattern.compile(
			"(?:страниц\\w*\\s*)(\\d{1,3})\\s*(?:/|из)\\s*(\\d{1,3})|\\[(\\d{1,3})/(\\d{1,3})]",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

	/** Добавить кнопки к строке. Возвращает исходную строку, если добавлять нечего. */
	public static Component decorate(Component message, String plain) {
		if (message == null || plain == null) return message;
		PunishConfig cfg = PunishClient.CONFIG;
		if (cfg == null || !cfg.extraButtons) return message;
		String s = PunishCalc.strip(plain);
		if (s.length() < 6) return message;

		// 1. История/список: листаем туда-сюда.
		Matcher page = PAGE.matcher(s);
		if (page.find()) {
			int now = parseInt(page.group(1) != null ? page.group(1) : page.group(3));
			int all = parseInt(page.group(2) != null ? page.group(2) : page.group(4));
			if (now > 0 && all > 0) {
				String nick = looseNick(s);
				String cmd = "hist " + (nick == null ? "" : nick);
				MutableComponent out = Component.empty();
				if (now > 1) {
					out.append(btn("&9<<", cmd + " " + (now - 1), "Предыдущая страница: " + (now - 1) + "/" + all));
					out.append(Component.literal(" "));
				}
				if (now < all) {
					out.append(btn("&9>>", cmd + " " + (now + 1), "Следующая страница: " + (now + 1) + "/" + all));
					out.append(Component.literal(" "));
				}
				if (nick != null && now != 1) {
					out.append(btn("&7[1]", cmd + " 1", "Первая страница"));
					out.append(Component.literal(" "));
				}
				if (out.getString().isBlank()) return message;
				return out.append(message);
			}
		}

		// 2. Стрелки «↻» (срок наказания и «повторить») у строк наказаний больше нет:
		//    она появлялась не там, где нужно, и только мешала.

		// 3. Заголовок истории: «наказания игрока X (3)» → сразу кнопка hist.
		Matcher head = HEADER.matcher(s);
		if (head.find()) {
			String nick = head.group(1);
			if (nick != null && !nick.startsWith("~")) {
				MutableComponent out = Component.empty();
				out.append(btn("&6[история]", "hist " + nick, "История наказаний: " + nick));
				out.append(Component.literal(" "));
				return out.append(message);
			}
		}
		return message;
	}

	private static int parseInt(String s) {
		try {
			return Integer.parseInt(s);
		} catch (Exception e) {
			return 0;
		}
	}

	private static String looseNick(String s) {
		for (String w : s.split("[^A-Za-z0-9_А-Яа-яЁёІіЇїЄєҐґ.\\-]+")) {
			if (w.length() >= 3 && w.length() <= 16 && !w.equalsIgnoreCase("страница")
					&& !w.equalsIgnoreCase("история")) {
				return w;
			}
		}
		return null;
	}

	private static MutableComponent btn(String color, String command, String hover) {
		return Component.literal(color).withStyle(Style.EMPTY
						.withColor(ChatFormatting.GOLD)
						.withClickEvent(new ClickEvent.RunCommand("/" + command))
						.withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))))
				.append(Component.empty());
	}

	/** Вызывается при выходе с сервера. Запоминать здесь больше нечего. */
	public static void clear() {
	}
}
