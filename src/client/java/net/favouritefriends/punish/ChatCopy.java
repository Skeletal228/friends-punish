package net.favouritefriends.punish;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Копирование сообщения из чата: правая кнопка мыши по сообщению при открытом чате.
 *
 * В буфер попадает само сообщение — так, как его прислал сервер: без добавленных
 * модом элементов, без счётчика (x2) и без времени.
 * С зажатым Shift копируется вместе с датой и временем — удобно для жалоб.
 */
public final class ChatCopy {
	private ChatCopy() {}

	/** Команды кнопок, которые мод сам дописывает к сообщениям. */
	private static final String[] OUR_COMMANDS = {"mbopen ", "mbrule ", "mbpardon ", "mbrealname "};

	/**
	 * Правая кнопка мыши в открытом чате.
	 *
	 * @return true — под курсором было сообщение, и оно скопировано
	 */
	public static boolean click(double mouseX, double mouseY, int screenHeight, boolean withTime) {
		try {
            if (PunishClient.OWO_CONFIG != null && !PunishClient.OWO_CONFIG.quickCopyMessageEnabled()) return false;
			GuiMessage message = messageAt(mouseX, mouseY, screenHeight);
			if (message == null || message.content() == null) return false;
			String text = textOf(message.content(), withTime);
			if (text.isEmpty()) return false;
			return copy(text);
		} catch (Throwable ignored) {
			return false;
		}
	}


	/** Получить сообщение под курсором; используется копированием и быстрыми действиями. */
	public static GuiMessage messageAt(double mouseX, double mouseY, int screenHeight) {
		try {
			ChatComponent chat = ChatBridge.chat();
			if (!(chat instanceof ChatHooks hooks)) return null;
			return hooks.friendsPunish$messageAt(mouseX, mouseY, screenHeight);
		} catch (Throwable ignored) {
			return null;
		}
	}

	/** Положить текст в буфер обмена и показать над панелью предметов, что скопировано. */
	public static boolean copy(String text) {
		if (text == null || text.isEmpty()) return false;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return false;
		try {
			mc.keyboardHandler.setClipboard(text);
		} catch (Throwable e) {
			return false;
		}
		// Надпись над панелью предметов и щелчок — чтобы было видно и слышно, что скопировалось.
		try {
			String shown = text.length() > 36 ? text.substring(0, 36) + "…" : text;
			mc.gui.hud.setOverlayMessage(Component.translatable("text.friends_punish.copied", shown), false);
		} catch (Throwable ignored) {}
		try {
			mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
					net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
		} catch (Throwable ignored) {}
		return true;
	}

	/**
	 * Текст сообщения для буфера обмена.
	 *
	 * @param withTime true — в начале дата и время («[27.11.2026 18:41:39] »)
	 */
	public static String textOf(Component content, boolean withTime) {
		if (content == null) return "";
		// Сообщение по кускам: текст и оформление каждого.
		List<String> texts = new ArrayList<>();
		List<Style> styles = new ArrayList<>();
		content.visit((style, text) -> {
			if (!text.isEmpty()) {
				texts.add(text);
				styles.add(style);
			}
			return Optional.empty();
		}, Style.EMPTY);

		int from = 0;
		int to = texts.size();
		String stamp = "";
		// Время в начале строки.
		if (from < to && ChatTime.isPiece(texts.get(from))) {
			if (withTime) stamp = fullTime(texts.get(from), styles.get(from));
			from++;
		}
		// Счётчик повторов в конце строки.
		if (to > from && ChatCompact.isPiece(texts.get(to - 1))) to--;

		StringBuilder out = new StringBuilder();
		for (int i = from; i < to; i++) {
			if (isOurButton(styles.get(i))) continue;
			out.append(texts.get(i));
		}
		String text = out.toString().strip();
		// Маркер красной подсветки нарушения — тоже не часть сообщения.
		if (text.startsWith("\u25B6")) text = text.substring(1).strip();
		return stamp + text;
	}

	/** «[27.11.2026 18:41:39] » — дата берётся из подсказки, которая всплывает над временем. */
	private static String fullTime(String piece, Style style) {
		try {
			if (style.getHoverEvent() instanceof HoverEvent.ShowText hover) {
				String full = hover.value().getString();
				if (!full.isBlank()) return "[" + full.trim() + "] ";
			}
		} catch (Throwable ignored) {}
		return piece;
	}

	/** Кнопка, которую дописал мод: [Пощадить], [4.6] и подобные. */
	private static boolean isOurButton(Style style) {
		if (!(style.getClickEvent() instanceof ClickEvent.RunCommand run)) return false;
		String command = run.command();
		if (command == null) return false;
		if (command.startsWith("/")) command = command.substring(1);
		for (String ours : OUR_COMMANDS) {
			if (command.startsWith(ours)) return true;
		}
		return false;
	}
}
