package net.favouritefriends.punish.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 26.3: доступ к Hud из Gui, чтобы добраться до чата. */
@Mixin(Gui.class)
public interface GuiAccessor {

	@Accessor("hud")
	Hud friendsPunish$hud();
}
