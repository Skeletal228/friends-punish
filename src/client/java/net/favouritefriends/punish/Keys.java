package net.favouritefriends.punish;

import com.mojang.blaze3d.platform.InputConstants;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Клавиши из настроек мода → клавиши игры 26.3.
 *
 * В настройках (keyMenu, keyEditor, keyChest, keyChatLog...) клавиша записана
 * числом в старой нумерации: 80 = P, 78 = N, 67 = C, 70 = F. До 26.3 игра понимала
 * эти числа как есть. В 26.3 у игры другая нумерация клавиш (P = 19), и старое число
 * означает совсем другую клавишу: 80 — стрелка влево, 70 — Print Screen.
 *
 * Поэтому число из настроек сначала превращается в название клавиши
 * («key.keyboard.p»), а код по названию отдаёт уже сама игра. Файл настроек при
 * этом остаётся прежним и подходит обеим версиям мода.
 */
public final class Keys {

	/** Число из настроек → код клавиши игры; -1, если такой клавиши нет. */
	private static final ConcurrentHashMap<Integer, Integer> CACHE = new ConcurrentHashMap<>();

	private Keys() {}

	/**
	 * Код клавиши игры для числа из настроек.
	 *
	 * @param configCode число из настроек (старая нумерация)
	 * @param fallback   клавиша по умолчанию (InputConstants.KEY_*), если число пустое или непонятное
	 */
	public static int of(int configCode, int fallback) {
		if (configCode <= 0) return fallback;
		int code = CACHE.computeIfAbsent(configCode, Keys::resolve);
		return code > 0 ? code : fallback;
	}

	private static Integer resolve(Integer configCode) {
		try {
			String name = name(configCode);
			if (name == null) return -1;
			int code = InputConstants.getKey(name).getValue();
			return code > 0 ? code : -1;
		} catch (Throwable ignored) {
			return -1;
		}
	}

	/** Название клавиши по её числу в старой нумерации. null — такого числа нет. */
	static String name(int old) {
		if (old >= 65 && old <= 90) return "key.keyboard." + (char) (old + 32); // A..Z
		if (old >= 48 && old <= 57) return "key.keyboard." + (char) old;        // 0..9
		if (old >= 290 && old <= 313) return "key.keyboard.f" + (old - 289);     // F1..F24
		if (old >= 320 && old <= 329) return "key.keyboard.keypad." + (old - 320);
		return switch (old) {
			case 32 -> "key.keyboard.space";
			case 39 -> "key.keyboard.apostrophe";
			case 44 -> "key.keyboard.comma";
			case 45 -> "key.keyboard.minus";
			case 46 -> "key.keyboard.period";
			case 47 -> "key.keyboard.slash";
			case 59 -> "key.keyboard.semicolon";
			case 61 -> "key.keyboard.equal";
			case 91 -> "key.keyboard.left.bracket";
			case 92 -> "key.keyboard.backslash";
			case 93 -> "key.keyboard.right.bracket";
			case 96 -> "key.keyboard.grave.accent";
			case 161 -> "key.keyboard.world.1";
			case 162 -> "key.keyboard.world.2";
			case 256 -> "key.keyboard.escape";
			case 257 -> "key.keyboard.enter";
			case 258 -> "key.keyboard.tab";
			case 259 -> "key.keyboard.backspace";
			case 260 -> "key.keyboard.insert";
			case 261 -> "key.keyboard.delete";
			case 262 -> "key.keyboard.right";
			case 263 -> "key.keyboard.left";
			case 264 -> "key.keyboard.down";
			case 265 -> "key.keyboard.up";
			case 266 -> "key.keyboard.page.up";
			case 267 -> "key.keyboard.page.down";
			case 268 -> "key.keyboard.home";
			case 269 -> "key.keyboard.end";
			case 280 -> "key.keyboard.caps.lock";
			case 281 -> "key.keyboard.scroll.lock";
			case 282 -> "key.keyboard.num.lock";
			case 283 -> "key.keyboard.print.screen";
			case 284 -> "key.keyboard.pause";
			case 330 -> "key.keyboard.keypad.decimal";
			case 331 -> "key.keyboard.keypad.divide";
			case 332 -> "key.keyboard.keypad.multiply";
			case 333 -> "key.keyboard.keypad.subtract";
			case 334 -> "key.keyboard.keypad.add";
			case 335 -> "key.keyboard.keypad.enter";
			case 336 -> "key.keyboard.keypad.equal";
			case 340 -> "key.keyboard.left.shift";
			case 341 -> "key.keyboard.left.control";
			case 342 -> "key.keyboard.left.alt";
			case 343 -> "key.keyboard.left.win";
			case 344 -> "key.keyboard.right.shift";
			case 345 -> "key.keyboard.right.control";
			case 346 -> "key.keyboard.right.alt";
			case 347 -> "key.keyboard.right.win";
			case 348 -> "key.keyboard.menu";
			default -> null;
		};
	}
}
