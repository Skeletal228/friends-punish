package net.favouritefriends.punish;

import net.minecraft.client.gui.components.ChatComponent;

/**
 * Общий выключатель «функций ChatPatches» — галочка в настройках мода.
 *
 * Включено — чат как в моде ChatPatches:
 *  - хранит до ChatSearch.MAX_MESSAGES сообщений вместо 100 и не стирается при выходе с сервера;
 *  - в окне чата есть поле поиска;
 *  - перед сообщением стоит время, одинаковые сообщения подряд склеены в одно со счётчиком (x2);
 *  - правая кнопка мыши копирует сообщение;
 *  - чат сохраняется между запусками игры.
 * Время, счётчик и сохранение при этом можно выключить по отдельности своими галочками.
 *
 * Выключено (так по умолчанию) — мод к самому чату не прикасается: чат ведёт себя как в игре без мода.
 * Кнопки мода в сообщениях и логи чата от этой галочки не зависят.
 */
public final class ChatPatches {
	private ChatPatches() {}

	/** Столько сообщений хранит чат самой игры. */
	public static final int VANILLA_MESSAGES = 100;

	/** Включены ли функции. */
	public static boolean on() {
		PunishConfig cfg = PunishClient.CONFIG;
		return cfg != null && cfg.chatPatches;
	}

	/**
	 * Галочку переключили в настройках: чат сразу приводится к новому виду, игру перезапускать не нужно.
	 *
	 * Выключили — в чате остаются 100 последних сообщений, как в обычной игре; новые приходят без
	 * времени и счётчика. Включили — чат начинает копиться и сохраняться с этого момента
	 * (сохранённый раньше чат вернётся при следующем запуске игры).
	 */
	public static void apply() {
		try {
			ChatSearch.set("");
		} catch (Throwable ignored) {}
		try {
			if (!on()) ChatStore.stopRestore();
		} catch (Throwable ignored) {}
		try {
			ChatComponent chat = ChatBridge.chat();
			if (chat instanceof ChatHooks hooks) hooks.friendsPunish$modeChanged();
		} catch (Throwable ignored) {}
	}
}
