package net.favouritefriends.punish;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

/**
 * Сигнал о нарушении: красная вспышка на несколько секунд + звук.
 * Нужен, когда модератор не смотрит в чат: сообщение ушло наверх, а сигнал всё равно заметен.
 *
 * Настройки в конфиге: alertSound, alertFlash, alertFlashSeconds (по умолчанию 3 с).
 */
public final class AlertFlash {
	private static long lastTriggerNs;
	private static String lastKey = "";
	private static String label = "";

	private AlertFlash() {}

	/** Вызвать при обнаружении нарушения. Повторные вызовы в пределах 1,2 с игнорируются. */
	public static void trigger(String who, List<String> rules) {
		PunishConfig cfg = PunishClient.CONFIG;
		if (cfg == null || rules == null || rules.isEmpty()) return;
		String ids = String.join(", ", rules);
		String text = (who == null || who.isBlank()) ? ("правило " + ids) : (who + "  ·  правило " + ids);
		triggerLabel(text, (who == null ? "" : who) + "|" + ids);
	}

	/** Свой текст вспышки: наблюдение за никами, ручные пометки и т.п. */
	public static void triggerLabel(String text) {
		triggerLabel(text, text);
	}

	private static void triggerLabel(String text, String key) {
		PunishConfig cfg = PunishClient.CONFIG;
		if (cfg == null) return;
		long now = System.nanoTime();
		if (now - lastTriggerNs < 1_200_000_000L) return;
		if (key.equals(lastKey) && now - lastTriggerNs < 6_000_000_000L) return;
		lastKey = key;
		lastTriggerNs = now;

		label = text;

		if (cfg.alertSound) playSound();
	}

	private static void playSound() {
		try {
			Minecraft mc = Minecraft.getInstance();
			LocalPlayer p = mc.player;
			if (p == null || mc.getSoundManager() == null) return;
			// Два коротких сигнала: второй — с задержкой, без засыпания игрового потока.
			mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.55f, 0.9f));
			mc.getSoundManager().playDelayed(
					SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.95f, 0.9f), 170);
		} catch (Throwable ignored) {}
	}

	/**
	 * Экран больше НЕ заливается красным — по просьбе: подсвечивается само
	 * нарушение в чате (см. ChatGlow). Метод оставлен пустым, чтобы старые
	 * вызовы не падали.
	 */
	public static void render(net.minecraft.client.gui.GuiGraphicsExtractor g) {
		// намеренно пусто
	}

	public static boolean active() {
		return false;
	}
}
