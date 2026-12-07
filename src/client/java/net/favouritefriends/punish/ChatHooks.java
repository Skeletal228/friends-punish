package net.favouritefriends.punish;

import net.minecraft.client.multiplayer.chat.GuiMessage;

/** То, что мод добавляет к самому чату игры (см. ChatComponentMixin). */
public interface ChatHooks {

	/**
	 * Сообщение чата под курсором.
	 *
	 * @param mouseX       курсор по горизонтали, в координатах экрана
	 * @param mouseY       курсор по вертикали, в координатах экрана
	 * @param screenHeight высота экрана
	 * @return сообщение или null, если курсор не на строке чата
	 */
	GuiMessage friendsPunish$messageAt(double mouseX, double mouseY, int screenHeight);

	/**
	 * «Функции ChatPatches» включили или выключили: чат перестраивается под новый режим.
	 * Выключили — остаются 100 последних сообщений, как в обычной игре.
	 */
	void friendsPunish$modeChanged();

	/**
	 * Пересобрать строки чата на экране, не сдвигая его: если чат пролистан вверх, он остаётся
	 * пролистанным туда же. Нужно, когда мод меняет вид уже стоящего сообщения — гасит красную
	 * подсветку нарушения.
	 */
	void friendsPunish$refreshInPlace();
}
