package net.favouritefriends.punish;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Наблюдение за никами из списка.
 *
 * Список ников хранится в конфиге (watchList). Мод следит за таб-листом:
 * как только наблюдаемый ник появляется в сети — звук и красная вспышка,
 * а в чат мода пишется строка «в сети».
 *
 * Плюс: если наблюдаемый ник пишет в чат — тоже сигнал (настройка watchChat).
 *
 * Сравнение без учёта регистра; поддерживаются списки вида «Nick1, Nick2».
 */
public final class NickWatch {
	private static final Set<String> online = new HashSet<>();
	private static final Set<String> announced = new HashSet<>();
	private static final java.util.Map<String, String> displayNames = new java.util.HashMap<>();
	private static long lastScan = 0L;
	private static long lastChatAlert = 0L;

	private NickWatch() {}

	public static List<String> list() {
		PunishConfig cfg = PunishClient.CONFIG;
		if (cfg == null || cfg.watchList == null) return new ArrayList<>();
		List<String> out = new ArrayList<>();
		for (String s : cfg.watchList) {
			if (s == null) continue;
			String n = s.trim();
			if (!n.isEmpty()) out.add(n);
		}
		return out;
	}

	public static boolean watching(String nick) {
		if (nick == null || nick.isBlank()) return false;
		PunishConfig cfg = PunishClient.CONFIG;
		if (cfg == null || !cfg.watchEnabled) return false;
		String n = nick.trim().toLowerCase(Locale.ROOT);
		for (String w : list()) {
			if (w.toLowerCase(Locale.ROOT).equals(n)) return true;
		}
		return false;
	}

	/** Раз в секунду сверяем таб-лист. Вызывается из тика клиента. */
	public static void tick(Minecraft mc) {
		PunishConfig cfg = PunishClient.CONFIG;
		if (cfg == null || !cfg.watchEnabled || list().isEmpty()) return;
		if (mc == null || mc.player == null || mc.getConnection() == null) return;
		long now = System.currentTimeMillis();
		if (now - lastScan < 1000L) return;
		lastScan = now;
		try {
			Collection<PlayerInfo> players = mc.getConnection().getOnlinePlayers();
			Set<String> cur = new HashSet<>();
			for (PlayerInfo info : players) {
				if (info == null) continue;
				String n = info.getProfile().name();   // authlib 7: GameProfile — record с name()
				if (n != null && !n.isBlank()) {
					String key = n.toLowerCase(Locale.ROOT);
					cur.add(key);
					displayNames.put(key, n);
				}
			}
			// Кто появился.
			for (String key : cur) {
				String n = displayNames.getOrDefault(key, key);
				if (!watching(n)) continue;
				if (!online.contains(key) && !announced.contains(key)) {
					announced.add(key);
					alert(n, "появился в сети");
				}
			}
			// Выход наблюдаемого игрока: отдельное оповещение и сброс флага входа.
			for (String key : new ArrayList<>(online)) {
				if (!cur.contains(key)) {
					announced.remove(key);
					if (watchLeaveAlertsEnabled() && watching(displayNames.getOrDefault(key, key))) {
						alert(displayNames.getOrDefault(key, key), "вышел с сервера");
					}
				}
			}
			online.clear();
			for (String n : cur) online.add(n.toLowerCase(Locale.ROOT));
		} catch (Throwable ignored) {}
	}

	/** Ник написал в чат. Вызывается из обработчика сообщений. */
	public static void onChat(String nick) {
		PunishConfig cfg = PunishClient.CONFIG;
		if (cfg == null || !cfg.watchEnabled || !cfg.watchChat) return;
		if (!watching(nick)) return;
		long now = System.currentTimeMillis();
		if (now - lastChatAlert < 3000L) return;
		lastChatAlert = now;
		alert(nick, "написал в чат");
	}

	private static boolean watchLeaveAlertsEnabled() {
		try { return PunishClient.OWO_CONFIG != null && PunishClient.OWO_CONFIG.watchLeaveAlertsEnabled(); }
		catch (Throwable ignored) { return false; }
	}

	public static void reset() {
		online.clear();
		announced.clear();
		displayNames.clear();
		lastScan = 0L;
		lastChatAlert = 0L;
	}

	private static void alert(String nick, String why) {
		try {
			AlertFlash.triggerLabel(nick + "  ·  " + why);
		} catch (Throwable ignored) {}
	}
}
