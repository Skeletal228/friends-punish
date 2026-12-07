package net.favouritefriends.punish;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/** HUD: слева название клана градиентом, справа TPS, пинг и FPS. */
public final class PunishHud {
	private PunishHud() {}

	// Свой счётчик кадров — не зависит от маппингов и работает всегда.
	private static int fpsFrames = 0;
	private static long fpsWindowStart = System.nanoTime();
	private static int fpsValue = -1;

	private static int fps() {
		fpsFrames++;
		long now = System.nanoTime();
		long elapsed = now - fpsWindowStart;
		if (elapsed >= 1_000_000_000L) {
			fpsValue = (int) Math.round(fpsFrames * 1_000_000_000.0 / (double) elapsed);
			fpsFrames = 0;
			fpsWindowStart = now;
		}
		return fpsValue;
	}

	private static int fpsColor(int fps) {
		if (fps < 0) return 0xAAAAAA;
		if (fps >= 120) return 0x55FF55;
		if (fps >= 60) return 0x7CFF55;
		if (fps >= 30) return 0xFFFF55;
		return 0xFF5555;
	}

	public static void render(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null || mc.level == null) return;
		if (ChatBridge.hudHidden()) return;
		PunishConfig cfg = PunishClient.CONFIG;
		if (cfg == null) return;
		Font font = mc.font;
		int y = 5;

		if (cfg.hudClanTag) {
			String txt = cfg.hudClanText == null || cfg.hudClanText.isBlank() ? "Friends" : cfg.hudClanText;
			int from = parseColor(cfg.hudColorFrom, 0xFFAA00);
			int to = parseColor(cfg.hudColorTo, 0xFF5555);
			int w = font.width(txt);
			g.fill(2, y - 2, 2 + w + 6, y + 11, 0x66000000);
			int cx = 5;
			int n = txt.length();
			for (int i = 0; i < n; i++) {
				String ch = String.valueOf(txt.charAt(i));
				float f = n <= 1 ? 0f : (float) i / (float) (n - 1);
				int col = mix(from, to, f) | 0xFF000000;
				g.text(font, ch, cx, y, col, true);
				cx += font.width(ch);
			}
		}

		if (cfg.hudCoords) {
			String pos = coordsLine(mc);
			if (!pos.isEmpty()) {
				int w = font.width(pos);
				g.fill(2, y + 12, 2 + w + 6, y + 25, 0x66000000);
				g.text(font, pos, 5, y + 15, 0xFFFFFFFF, true);
			}
		}

		if (cfg.hudPingTps) {
			int ping = ping(mc);
			float tps = TpsTracker.tps();
			int fps = fps();
			String pingVal = ping < 0 ? "—" : String.valueOf(ping);
			String tpsVal = tps < 0f ? "—" : String.format(Locale.ROOT, "%.1f", tps);
			String fpsVal = fps < 0 ? "—" : String.valueOf(fps);
			String[] parts = {"TPS: ", tpsVal, "   Пинг: ", pingVal, " мс   FPS: ", fpsVal};
			int[] colors = {0xFFFFFFFF, tpsColor(tps) | 0xFF000000, 0xFFFFFFFF,
					pingColor(ping) | 0xFF000000, 0xFFFFFFFF, fpsColor(fps) | 0xFF000000};
			int total = 0;
			for (String part : parts) total += font.width(part);
			int x = g.guiWidth() - total - 5;
			g.fill(x - 3, y - 2, g.guiWidth() - 2, y + 11, 0x66000000);
			int cx = x;
			for (int i = 0; i < parts.length; i++) {
				g.text(font, parts[i], cx, y, colors[i], true);
				cx += font.width(parts[i]);
			}
		}

	}

	private static int ping(Minecraft mc) {
		try {
			if (mc.getConnection() != null && mc.player != null) {
				var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
				if (info != null) return info.getLatency();
			}
		} catch (Throwable ignored) {}
		return -1;
	}

	/** «XYZ: 100 64 -200   Юг» — координаты и сторона света. */
	private static String coordsLine(Minecraft mc) {
		try {
			double x = mc.player.getX();
			double y = mc.player.getY();
			double z = mc.player.getZ();
			String dir = side(mc.player.getYRot());
			return String.format(Locale.ROOT, "XYZ: %d %d %d   %s", (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z), dir);
		} catch (Throwable e) {
			return "";
		}
	}

	private static String side(float yaw) {
		float a = yaw % 360f;
		if (a < 0) a += 360f;
		if (a >= 315f || a < 45f) return "Юг";
		if (a < 135f) return "Запад";
		if (a < 225f) return "Север";
		return "Восток";
	}

	private static int pingColor(int ping) {
		if (ping < 0) return 0xAAAAAA;
		if (ping < 80) return 0x55FF55;
		if (ping < 150) return 0xFFFF55;
		if (ping < 300) return 0xFFAA00;
		return 0xFF5555;
	}

	private static int tpsColor(float tps) {
		if (tps < 0f) return 0xAAAAAA;
		if (tps >= 19.0f) return 0x55FF55;
		if (tps >= 16.0f) return 0xFFFF55;
		if (tps >= 10.0f) return 0xFFAA00;
		return 0xFF5555;
	}

	private static int parseColor(String s, int def) {
		if (s == null) return def;
		String t = s.trim();
		if (t.startsWith("#")) t = t.substring(1);
		if (t.startsWith("0x") || t.startsWith("0X")) t = t.substring(2);
		if (t.length() != 6) return def;
		try {
			return Integer.parseInt(t, 16);
		} catch (Exception e) {
			return def;
		}
	}

	private static int mix(int a, int b, float f) {
		int r1 = (a >> 16) & 0xFF, g1 = (a >> 8) & 0xFF, b1 = a & 0xFF;
		int r2 = (b >> 16) & 0xFF, g2 = (b >> 8) & 0xFF, b2 = b & 0xFF;
		int r = Math.round(r1 + (r2 - r1) * f);
		int gg = Math.round(g1 + (g2 - g1) * f);
		int bb = Math.round(b1 + (b2 - b1) * f);
		return 0xFF000000 | (r << 16) | (gg << 8) | bb;
	}

}
