package net.favouritefriends.punish;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

import java.util.ArrayDeque;

/**
 * Быстрая очистка сундуков: нажал клавишу (по умолчанию C) при открытом сундуке —
 * мод сам шифт-кликает все предметы из сундука в инвентарь.
 *
 * С Shift — наоборот: выгрузить содержимое инвентаря в сундук.
 *
 * Клики идут по 1–4 за тик (настройка chestClicksPerTick), поэтому античит не срабатывает:
 * это обычные серверные клики по слотам, как будто игрок быстро шифт-кликает руками.
 */
public final class ChestDump {
	private static final ArrayDeque<Integer> queue = new ArrayDeque<>();
	private static int containerId = -1;
	private static int containerSize = -1;

	private ChestDump() {}

	/** Собрать список слотов для переноса. intoChest = true — из инвентаря в сундук. */
	public static void request(Minecraft mc, boolean intoChest) {
		queue.clear();
		containerId = -1;
		containerSize = -1;
		if (mc == null || mc.player == null || mc.gameMode == null) return;
		if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;

		AbstractContainerMenu menu = screen.getMenu();
		containerId = menu.containerId;
		int total = 0;
		for (int i = 0; i < menu.slots.size(); i++) {
			Slot slot = menu.slots.get(i);
			boolean isPlayer = slot.container instanceof Inventory;
			if (!isPlayer) total++;
			if (!slot.hasItem()) continue;
			if (intoChest) {
				if (isPlayer) queue.add(i);          // из инвентаря в контейнер
			} else {
				if (!isPlayer) queue.add(i);         // из контейнера в инвентарь
			}
		}
		containerSize = total;
	}

	public static boolean running() {
		return !queue.isEmpty();
	}

	/** Выполнить несколько кликов за тик. */
	public static void tick(Minecraft mc) {
		if (queue.isEmpty()) return;
		if (mc == null || mc.player == null || mc.gameMode == null) {
			queue.clear();
			return;
		}
		// экран закрыли или открыли другой контейнер — прекращаем
		if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen) || screen.getMenu().containerId != containerId) {
			queue.clear();
			return;
		}
		PunishConfig cfg = PunishClient.CONFIG;
		int perTick = cfg == null ? 2 : Math.max(1, Math.min(6, cfg.chestClicksPerTick));
		for (int i = 0; i < perTick && !queue.isEmpty(); i++) {
			int idx = queue.pollFirst();
			if (idx < 0 || idx >= screen.getMenu().slots.size()) continue;
			Slot slot = screen.getMenu().slots.get(idx);
			if (!slot.hasItem()) continue;
			try {
				mc.gameMode.handleContainerInput(containerId, idx, 0, ContainerInput.QUICK_MOVE, mc.player);
			} catch (Throwable ignored) {}
		}
	}
}
