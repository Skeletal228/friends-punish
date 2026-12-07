package net.favouritefriends.punish.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.favouritefriends.punish.ChatCopy;
import net.favouritefriends.punish.ChatPatches;
import net.favouritefriends.punish.PunishClient;
import net.favouritefriends.punish.PunishChat;
import net.favouritefriends.punish.QuickPlayerTools;
import net.favouritefriends.punish.ChatSearch;
import net.favouritefriends.punish.ChatSearchBox;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Поле поиска на экране чата.
 *
 * Стоит справа над строкой ввода: там ничего нет — ни самого чата, ни
 * подсказок команд, ни панели быстрого доступа.
 *
 * Клик по полю — печатаем в поиск. Enter, Tab или клик мимо поля — снова
 * печатаем в чат. Закрыли чат — поиск сброшен, все сообщения на месте.
 *
 * Ещё здесь копирование: правая кнопка мыши по сообщению кладёт его в буфер
 * обмена (с Shift — вместе с датой и временем).
 *
 * И поиск, и копирование — часть «функций ChatPatches»: пока эта галочка в настройках
 * выключена, поля поиска нет, а правая кнопка мыши работает как в обычной игре.
 */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin extends Screen {

	@Shadow
	protected EditBox input;

	@Unique
	private ChatSearchBox friendsPunish$search;

	protected ChatScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "init()V", at = @At("TAIL"))
	private void friendsPunish$addSearch(CallbackInfo ci) {
		this.friendsPunish$search = null;
		if (!ChatPatches.on()) return;
		try {
			// Ширина подобрана так, чтобы поле не доставало до панели быстрого доступа
			// и ячейки второй руки рядом с ней.
			int w = Math.max(60, Math.min(160, this.width / 2 - 123));
			ChatSearchBox box = new ChatSearchBox(this.font, this.width - 2 - w, this.height - 30, w, 14);
			box.setValue(ChatSearch.get());
			box.setResponder(ChatSearch::apply);
			this.friendsPunish$search = box;
			this.addRenderableWidget(box);
		} catch (Throwable ignored) {
			this.friendsPunish$search = null;
		}
	}

	@Inject(method = "keyPressed(Lnet/minecraft/client/input/KeyEvent;)Z", at = @At("HEAD"), cancellable = true)
	private void friendsPunish$searchKeys(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		ChatSearchBox box = this.friendsPunish$search;
		if (box == null || this.getFocused() != box) return;
		try {
			// Enter и Tab возвращают в строку чата. Без этого Enter отправил бы
			// сообщение из строки чата и закрыл чат.
			if (event.isConfirmation() || event.isCycleFocus()) {
				this.setFocused(this.input);
				cir.setReturnValue(true);
				return;
			}
			// Esc закрывает чат как обычно, PageUp/PageDown листают как обычно.
			if (event.isEscape()) return;
			// Стрелки вверх/вниз в поиске ничего не делают — иначе они листали бы
			// отправленные сообщения в строке чата.
			if (event.isUp() || event.isDown()) {
				cir.setReturnValue(true);
				return;
			}
			if (box.keyPressed(event)) cir.setReturnValue(true);
		} catch (Throwable ignored) {}
	}

	/** Правая кнопка мыши по сообщению — скопировать его. */
	@Inject(method = "mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z", at = @At("HEAD"), cancellable = true)
	private void friendsPunish$copyMessage(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
		try {
			ChatSearchBox box = this.friendsPunish$search;
			if (box != null && box.isMouseOver(event.x(), event.y())) return;
			if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT && event.hasShiftDown()
					&& PunishClient.OWO_CONFIG != null && PunishClient.OWO_CONFIG.quickCopyEnabled()) {
				if (QuickPlayerTools.copyFromMessage(ChatCopy.messageAt(event.x(), event.y(), this.height))) {
					cir.setReturnValue(true);
					return;
				}
			}
			if (!ChatPatches.on() || event.button() != InputConstants.MOUSE_BUTTON_RIGHT) return;
			if (ChatCopy.click(event.x(), event.y(), this.height, event.hasShiftDown())) cir.setReturnValue(true);
		} catch (Throwable ignored) {}
	}

	/** Shift+ЛКМ по нику вставляет warn-шаблон, Alt+ЛКМ — mute-шаблон. */
	@Inject(method = "mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z", at = @At("HEAD"), cancellable = true)
	private void friendsPunish$quickAction(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
		try {
			if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || PunishClient.OWO_CONFIG == null
					|| !PunishClient.OWO_CONFIG.quickActionsEnabled() || (!event.hasShiftDown() && !event.hasAltDown())) return;
			ChatSearchBox box = this.friendsPunish$search;
			if (box != null && box.isMouseOver(event.x(), event.y())) return;
			var message = ChatCopy.messageAt(event.x(), event.y(), this.height);
			if (message == null || message.content() == null) return;
			String nick = PunishChat.resolveQuickActionNick(message.content());
			if (nick == null || nick.isBlank() || this.input == null) return;
			String template = event.hasShiftDown()
					? PunishClient.OWO_CONFIG.quickWarnTemplate()
					: PunishClient.OWO_CONFIG.quickMuteTemplate();
			if (template == null || template.isBlank()) return;
			String command = template.replace("%name%", nick).replace("%player%", nick).replace("{nick}", nick).stripLeading();
			if (!command.startsWith("/")) command = "/" + command;
			this.input.setValue(command);
			this.input.setCursorPosition(command.length());
			this.setFocused(this.input);
			cir.setReturnValue(true);
		} catch (Throwable ignored) {}
	}

	@Inject(method = "mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z", at = @At("HEAD"))
	private void friendsPunish$leaveSearch(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
		ChatSearchBox box = this.friendsPunish$search;
		if (box == null || this.getFocused() != box) return;
		try {
			if (!box.isMouseOver(event.x(), event.y())) this.setFocused(this.input);
		} catch (Throwable ignored) {}
	}

	/**
	 * Клик попал в поле поиска — убираем курсор из строки чата, иначе он мигал бы
	 * в двух полях сразу. Строка чата устроена так, что сама фокус не отдаёт.
	 */
	@Inject(method = "mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z", at = @At("RETURN"))
	private void friendsPunish$takeFocus(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
		ChatSearchBox box = this.friendsPunish$search;
		EditBox line = this.input;
		if (box == null || line == null || this.getFocused() != box || !line.isFocused()) return;
		try {
			line.setCanLoseFocus(true);
			line.setFocused(false);
		} catch (Throwable ignored) {
		} finally {
			line.setCanLoseFocus(false);
		}
	}

	@Inject(method = "removed()V", at = @At("HEAD"))
	private void friendsPunish$closeSearch(CallbackInfo ci) {
		try {
			ChatSearch.apply("");
		} catch (Throwable ignored) {}
	}
}
