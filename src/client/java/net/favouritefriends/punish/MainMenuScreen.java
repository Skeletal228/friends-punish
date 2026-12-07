package net.favouritefriends.punish;

import io.wispforest.owo.ui.base.BaseOwoScreen;
import io.wispforest.owo.ui.component.ButtonComponent;
import io.wispforest.owo.ui.component.UIComponents;
import io.wispforest.owo.ui.container.FlowLayout;
import io.wispforest.owo.ui.container.UIContainers;
import io.wispforest.owo.ui.core.Insets;
import io.wispforest.owo.ui.core.OwoUIAdapter;
import io.wispforest.owo.ui.core.Sizing;
import io.wispforest.owo.ui.core.Surface;
import io.wispforest.owo.config.ui.ConfigScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

/**
 * Главное меню мода: открывается правым Shift.
 *
 * Здесь собраны все окна мода в одном месте, чтобы не запоминать клавиши.
 * Открыть: правый Shift (в игре). Закрыть: Esc.
 */
public class MainMenuScreen extends BaseOwoScreen<FlowLayout> {

	public MainMenuScreen() {
		super(Component.literal("Friends Client"));
	}

	@Override
	protected @NotNull OwoUIAdapter<FlowLayout> createAdapter() {
		return OwoUIAdapter.create(this, UIContainers::verticalFlow);
	}

	@Override
	protected void build(FlowLayout root) {
		root.surface(Surface.BLANK);
		root.padding(Insets.of(4));

		FlowLayout card = Ui.card(root, this.width, 390);
		card.gap(5);
		// Версия мода — чтобы было видно, какая сборка сейчас запущена.
		card.child(Ui.titleBar("Friends Client", "Esc — закрыть   ·   версия " + version()));

		button(card, "Наказания", "P", () -> new PunishScreen(""));
		button(card, "История чата", "H", () -> new ChatLogScreen(""));
		button(card, "Редактор правил", "N", () -> new PunishEditScreen(this, -1, 0));
		button(card, "Подозрения и утилиты", "N → Подозрения", () -> new PunishEditScreen(this, -1, 3));
		button(card, "Замена текста", "J", ReplacerScreen::new);
		button(card, Component.translatable("text.friends_punish.moderation_settings"), "Внутриигровое меню", () -> PunishClient.OWO_CONFIG == null
				? null : ConfigScreen.create(PunishClient.OWO_CONFIG, this));

		var util = UIContainers.horizontalFlow(Sizing.fill(100), Sizing.content());
		util.gap(4);
		ButtonComponent cb = Ui.button(Component.literal("Подсветка чата"), b -> {
			PunishConfig c = PunishClient.CONFIG;
			if (c != null) {
				c.alertFlash = !c.alertFlash;
				c.save(PunishClient.configFile());
			}
			reopen();
		});
		cb.horizontalSizing(Sizing.fill(100));
		cb.tooltip(java.util.List.of(Component.literal("Красным подсвечивается нарушение в чате. Сейчас: "
				+ (PunishClient.CONFIG != null && PunishClient.CONFIG.alertFlash ? "включено" : "выключено"))));
		util.child(cb);
		card.child(util);

		card.child(hint("Сундуки: открой сундук и нажми C — содержимое уедет в инвентарь. С Shift — наоборот."));
	}

	private static String version() {
		try {
			return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(PunishClient.MOD_ID)
					.map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("?");
		} catch (Throwable e) {
			return "?";
		}
	}

	private void button(FlowLayout card, String title, String key, java.util.function.Supplier<Screen> screen) {
		button(card, Component.literal(title), key, screen);
	}

	private void button(FlowLayout card, Component title, String key, java.util.function.Supplier<Screen> screen) {
		ButtonComponent b = Ui.button(title, x -> {
			Screen s = screen.get();
			if (this.minecraft != null && s != null) this.minecraft.gui.setScreen(s);
		});
		b.horizontalSizing(Sizing.fill(100));
		b.verticalSizing(Sizing.fixed(22));
		b.tooltip(java.util.List.of(Component.literal("Клавиша: " + key)));
		card.child(b);
	}

	private io.wispforest.owo.ui.component.LabelComponent hint(String text) {
		var l = UIComponents.label(Component.literal(text));
		l.shadow(true);
		l.maxWidth(Math.max(200, Math.min(this.width - 40, 340)));
		return l;
	}

	private void reopen() {
		if (this.minecraft != null) this.minecraft.gui.setScreen(new MainMenuScreen());
	}

	@Override
	public void onClose() {
		if (this.minecraft != null) this.minecraft.gui.setScreen(null);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Прозрачный фон: видно мир, без серой заливки и размытия. */
	@Override
	public void extractBackground(net.minecraft.client.gui.GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		// намеренно пусто
	}
}
