package net.favouritefriends.punish.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 26.3: Gui больше не отдаёт ChatComponent наружу — он живёт в Hud.
 * Через эти аксессоры мод достаёт чат, чтобы добавлять в него свои строки
 * (кнопки наказаний, подсветка нарушений).
 */
@Mixin(net.minecraft.client.gui.Hud.class)
public interface ChatAccessor {

	@Accessor("chat")
	ChatComponent friendsPunish$chat();
}
