package net.favouritefriends.punish;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

public class BlackField extends EditBox {
	public BlackField(Font font, int x, int y, int w, int h, Component title) {
		super(font, x, y, w, h, title);
		this.setBordered(true);
		this.setTextColor(0xFFE0E0E0);   // ARGB: с 1.21.6 альфа 0 = текст невидим
		this.setTextColorUneditable(0xFF707070);
		this.setEditable(true);
		this.active = true;
		this.visible = true;
	}

	/**
	 * 26.3: у EditBox extractWidgetRenderState стал final — переопределить нельзя.
	 * Рисуем рамку в extractRenderState родителя нельзя тоже, поэтому фон
	 * заливается в extractWidgetRenderState наследника не получится;
	 * используем отдельный публичный метод, который вызывает экран.
	 */
	public void friendsPunish$drawBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		int x = this.getX();
		int y = this.getY();
		int w = this.getWidth();
		int h = this.getHeight();
		g.fill(x, y, x + w, y + h, 0xFF000000);
		int border = this.isFocused() ? 0xFFFFFFFF : 0xFFAAAAAA;
		g.fill(x, y, x + w, y + 1, border);
		g.fill(x, y + h - 1, x + w, y + h, border);
		g.fill(x, y, x + 1, y + h, border);
		g.fill(x + w - 1, y, x + w, y + h, border);
	}
}
