package net.favouritefriends.punish;

import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.network.chat.Component;

/**
 * Поле поиска по чату.
 *
 * В него попадают только кликом мыши. Клавишами (Tab, стрелки) фокус сюда не
 * переходит: иначе стрелка «вверх», которой листают отправленные сообщения,
 * уводила бы набор текста из строки чата в поиск.
 */
public class ChatSearchBox extends EditBox {

	public ChatSearchBox(Font font, int x, int y, int width, int height) {
		super(font, x, y, width, height, Component.literal("Поиск по чату"));
		setMaxLength(64);
		setHint(Component.literal("Поиск...").withStyle(EditBox.SEARCH_HINT_STYLE));
	}

	@Override
	public ComponentPath nextFocusPath(FocusNavigationEvent event) {
		return null;
	}
}
