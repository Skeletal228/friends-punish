package net.favouritefriends.punish.mixin;

import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/**
 * Доступ к списку сообщений чата и к пересборке отрисованных строк.
 * Нужно, чтобы подсветку нарушения можно было снять через несколько секунд.
 */
@Mixin(ChatComponent.class)
public interface ChatComponentAccessor {

	@Accessor("allMessages")
	List<GuiMessage> friendsPunish$allMessages();

	@Invoker("refreshTrimmedMessages")
	void friendsPunish$refreshTrimmedMessages();
}
