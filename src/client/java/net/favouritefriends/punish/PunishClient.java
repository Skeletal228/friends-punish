package net.favouritefriends.punish;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;

import java.nio.file.Path;

public class PunishClient implements ClientModInitializer {
	public static final String MOD_ID = "friends_punish";
	public static PunishConfig CONFIG;
	/** Дополнительные переключатели и текстовые параметры owo-config. */
	public static PunishOwoConfig OWO_CONFIG;
	private static KeyMapping quickCopyKey;
	private static KeyMapping openKey;
	private static KeyMapping editKey;
	private static KeyMapping replacerKey;
	private static KeyMapping chatLogKey;
	private static boolean mouseWasDown;
	private static final RightClickGate RMB_GATE = new RightClickGate();
	private static boolean pWasDown;
	private static boolean nWasDown;
	private static boolean mmbWasDown;
	private static boolean chatFocused;
	private static boolean chestWasDown;

	private static String hoverNick = "";

	@Override
	public void onInitializeClient() {
		CONFIG = PunishConfig.load(configFile());
		try {
			OWO_CONFIG = PunishOwoConfig.createAndLoad();
		} catch (Throwable error) {
			OWO_CONFIG = null;
			System.err.println("[Friends Punish] Не удалось загрузить owo-config: " + error.getMessage());
		}
		// 26.3: HudRenderCallback убран, вместо него HudElementRegistry.
		net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
				net.minecraft.resources.Identifier.fromNamespaceAndPath("friends_punish", "hud"),
				(graphics, tracker) -> {
					PunishHud.render(graphics);
					// Экран красным не заливаем: подсветка идёт в самом чате (ChatGlow).
				});
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			TpsTracker.reset();
			RMB_GATE.reset();
			ChatModerationFeatures.resetSession();
			NickWatch.reset();
			PunishmentSafety.resetSession();
			PunishCalc.clear();
			AutoExampleSolver.reset();
			PunishExtraButtons.clear();
			StaffList.reset();
		});
		PunishChat.loadNickCache();
		ModeratorNotes.load();
		PunishReplacer.init();
		openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.friends_punish.open",
				InputConstants.Type.KEYBOARD,
				InputConstants.KEY_P,
				KeyMapping.Category.MISC
		));
		editKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.friends_punish.edit",
				InputConstants.Type.KEYBOARD,
				InputConstants.KEY_N,
				KeyMapping.Category.MISC
		));
		replacerKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.friends_punish.replacer",
				InputConstants.Type.KEYBOARD,
				InputConstants.KEY_J,
				KeyMapping.Category.MISC
		));
		chatLogKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.friends_punish.chatlog",
				InputConstants.Type.KEYBOARD,
				InputConstants.KEY_H,
				KeyMapping.Category.MISC
		));
		quickCopyKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.friends_punish.quick_copy",
				InputConstants.Type.KEYBOARD,
				InputConstants.KEY_K,
				KeyMapping.Category.MISC
		));
		ChatLog.init(CONFIG == null ? ChatLog.DEFAULT_KEEP_DAYS : CONFIG.chatLogDays,
				CONFIG == null ? 0 : CONFIG.chatLogMaxMbPerDay);
		// Чат между запусками: хранится столько же, сколько логи, — по умолчанию месяц.
		// Работает только с включёнными «Функциями ChatPatches»; без них сохранённый чат не трогается.
		ChatStore.init(CONFIG);
		ClientTickEvents.END_CLIENT_TICK.register(ChatStore::tick);
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING
				.register(client -> ChatStore.shutdown());
		syncKeys();
		ClientTickEvents.END_CLIENT_TICK.register(PunishClient::tickInput);

		ClientSendMessageEvents.MODIFY_COMMAND.register(cmd -> {
			cmd = withTimeCalc(cmd);
			PunishChat.setLastCommand("/" + cmd);
			logOut(cmd);
			return PunishReplacer.apply(cmd);
		});
		ClientSendMessageEvents.ALLOW_CHAT.register(msg -> {
			String next = PunishReplacer.apply(msg);
			if (next != null && !next.isEmpty() && next.charAt(0) == '/') {
				PunishChat.setLastCommand(next);
				Minecraft mc = Minecraft.getInstance();
				if (mc.player != null && next.length() > 1) {
					sendServerCommand(mc, next);
				}
				return false;
			}
			return true;
		});
		ClientSendMessageEvents.MODIFY_CHAT.register(msg -> {
			msg = withTimeCalc(msg);
			if (msg != null && msg.startsWith("/")) PunishChat.setLastCommand(msg);
			logOut(msg);
			return PunishReplacer.apply(msg);
		});

		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			if (overlay) return true;
			if (CleanChatFilter.shouldHide(message)) {
				ChatModerationFeatures.observeSuppressedMessage(message);
				return false;
			}
			return CONFIG == null || !CONFIG.spamFilter || !PunishChat.isSpam(message);
		});
		ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
			PunishChat.clearPacketNick();
			if (overlay) return message;
			return onGameMessage(message);
		});

		ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signedMessage, sender, params, receptionTimestamp) -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc == null || mc.gui == null || message == null) return true;
			// Пользовательский фильтр должен работать и для подписанных сообщений игроков,
			// а не только для системных строк, проходящих через ALLOW_GAME.
			if (CleanChatFilter.shouldHide(message)) {
				ChatModerationFeatures.observeSuppressedMessage(message);
				return false;
			}
			String incoming = message.getString();
			String nick = profileName(sender);
			// У подписанного сообщения отправитель известен точно — это и есть оригинальный ник.
			logIn(message, nick);
			AutoExampleSolver.observe(message.getString());
			Component moderated = ChatModerationFeatures.process(message, nick);
			Component visible = TriggerWordHighlighter.apply(moderated);
			if (PunishChat.shouldSkip(incoming)) {
				if (visible != message) {
					ChatBridge.addMessage(visible);
					return false;
				}
				return true;
			}
			PunishChat.setPacketSender(profileUuid(sender), nick);
			try {
				Component tagged = PunishChat.decorate(visible);
				if (tagged != null && (tagged != visible || visible != message)) {
					ChatBridge.addMessage(PunishChat.addSuspectButtons(tagged, nick, incoming, true));
					return false;
				}
				if (nick != null && nick.length() >= 3) {
					Component extra = PunishChat.withPopope(nick, visible);
					if (extra != null && (extra != visible || visible != message)) {
						ChatBridge.addMessage(PunishChat.addSuspectButtons(extra, nick, incoming, true));
						return false;
					}
				}
				Component suspectOnly = PunishChat.addSuspectButtons(visible, nick, incoming, true);
				if (suspectOnly != null && (suspectOnly != visible || visible != message)) {
					Component answer = RuleBook.answerFor(mc, incoming);
					ChatBridge.addMessage(answer == null ? suspectOnly : suspectOnly.copy().append(Component.literal("\n")).append(answer));
					return false;
				}
				return true;
			} finally {
				PunishChat.clearPacketNick();
			}
		});

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
			dispatcher.register(ClientCommands.literal("mbrealname")
					.then(ClientCommands.argument("player", StringArgumentType.greedyString())
							.executes(ctx -> {
								Minecraft mc = Minecraft.getInstance();
								if (mc.player == null) return 0;
								String n = StringArgumentType.getString(ctx, "player").trim();
								while (n.startsWith("~")) n = n.substring(1);
								sendServerCommand(mc, "realname " + n);
								return 1;
							})));
			dispatcher.register(ClientCommands.literal("mbopen")
					.then(ClientCommands.argument("player", StringArgumentType.greedyString())
							.executes(ctx -> {
								openOverlay(Minecraft.getInstance(), StringArgumentType.getString(ctx, "player"));
								return 1;
							})));
			dispatcher.register(ClientCommands.literal("mbrule")
				.then(ClientCommands.argument("rule", StringArgumentType.word())
					.then(ClientCommands.argument("player", StringArgumentType.greedyString())
						.executes(ctx -> {
							openRuleOverlay(Minecraft.getInstance(),
								StringArgumentType.getString(ctx, "player"),
								StringArgumentType.getString(ctx, "rule"));
							return 1;
						}))));
			dispatcher.register(ClientCommands.literal("mbpardon")
					.then(ClientCommands.argument("type", StringArgumentType.word())
							.then(ClientCommands.argument("player", StringArgumentType.greedyString())
									.executes(ctx -> pardon(
											StringArgumentType.getString(ctx, "player").trim(),
											StringArgumentType.getString(ctx, "type"))))));
			dispatcher.register(ClientCommands.literal("mbanswer")
					.then(ClientCommands.argument("msg", StringArgumentType.greedyString())
							.executes(ctx -> {
								Minecraft mc = Minecraft.getInstance();
								if (mc.player == null) return 0;
								String msg = StringArgumentType.getString(ctx, "msg").trim();
								if (msg.isEmpty()) return 0;
								sendChatLine(mc, msg);
								return 1;
							})));
			dispatcher.register(ClientCommands.literal("mbchat")
					.executes(ctx -> {
						openChatLog(Minecraft.getInstance(), "");
						return 1;
					})
					.then(ClientCommands.argument("query", StringArgumentType.greedyString())
							.executes(ctx -> {
								openChatLog(Minecraft.getInstance(), StringArgumentType.getString(ctx, "query"));
								return 1;
							})));
			dispatcher.register(ClientCommands.literal("mbhistory")
					.then(ClientCommands.argument("query", StringArgumentType.greedyString())
							.executes(ctx -> {
								openChatLog(Minecraft.getInstance(), StringArgumentType.getString(ctx, "query"));
								return 1;
							})));
			dispatcher.register(ClientCommands.literal("mbstrikes")
					.then(ClientCommands.argument("player", StringArgumentType.word())
						.executes(ctx -> {
							Minecraft mc = Minecraft.getInstance();
							if (mc.player != null) mc.player.sendSystemMessage(Component.literal(
									ChatModerationFeatures.violationSummary(StringArgumentType.getString(ctx, "player"))));
							return 1;
						})));
			dispatcher.register(ClientCommands.literal("mbnote")
					.then(ClientCommands.argument("player", StringArgumentType.word())
						.executes(ctx -> {
							Minecraft mc = Minecraft.getInstance();
							String nick = StringArgumentType.getString(ctx, "player");
							if (mc.player != null) {
								boolean enabled = PunishClient.OWO_CONFIG == null || PunishClient.OWO_CONFIG.playerNotesEnabled();
								String note = enabled ? ModeratorNotes.get(nick) : "Заметки отключены в настройках";
								mc.player.sendSystemMessage(Component.literal(note.isBlank()
									? "Для " + nick + " заметки нет. Добавить: /mbnote " + nick + " текст"
									: "Заметка для " + nick + ": " + note));
							}
							return 1;
						})
						.then(ClientCommands.argument("note", StringArgumentType.greedyString())
							.executes(ctx -> {
								Minecraft mc = Minecraft.getInstance();
								String nick = StringArgumentType.getString(ctx, "player");
								String note = StringArgumentType.getString(ctx, "note");
								boolean enabled = PunishClient.OWO_CONFIG == null || PunishClient.OWO_CONFIG.playerNotesEnabled();
								boolean saved = enabled && ModeratorNotes.set(nick, note);
								if (mc.player != null) mc.player.sendSystemMessage(Component.literal(saved
									? "Локальная заметка для " + nick + " сохранена"
									: "Не удалось сохранить заметку (нужен включённый переключатель и длина до 500 символов)"));
								return saved ? 1 : 0;
							}))));
			dispatcher.register(ClientCommands.literal("mbnotedel")
					.then(ClientCommands.argument("player", StringArgumentType.word())
						.executes(ctx -> {
							Minecraft mc = Minecraft.getInstance();
							String nick = StringArgumentType.getString(ctx, "player");
							boolean deleted = ModeratorNotes.remove(nick);
							if (mc.player != null) mc.player.sendSystemMessage(Component.literal(deleted
								? "Локальная заметка удалена: " + nick : "Не удалось удалить заметку: " + nick));
							return deleted ? 1 : 0;
						})));
			dispatcher.register(ClientCommands.literal("fstaff")
					.executes(ctx -> {
						StaffList.print(Minecraft.getInstance());
						return 1;
					}));
			dispatcher.register(ClientCommands.literal("frule")
					.executes(ctx -> {
						Minecraft mc = Minecraft.getInstance();
						if (mc.player != null) mc.player.sendSystemMessage(
								Component.literal("| Friends | используй: /frule 4.6").withStyle(net.minecraft.ChatFormatting.GOLD));
						return 1;
					})
					.then(ClientCommands.argument("rule", StringArgumentType.word())
							.executes(ctx -> {
								RuleBook.print(Minecraft.getInstance(), StringArgumentType.getString(ctx, "rule"));
								return 1;
							})));
			dispatcher.register(ClientCommands.literal("rn")
					.then(ClientCommands.argument("player", StringArgumentType.greedyString())
							.executes(ctx -> {
								Minecraft mc = Minecraft.getInstance();
								if (mc.player == null) return 0;
								String n = StringArgumentType.getString(ctx, "player").trim();
								while (n.startsWith("~")) n = n.substring(1);
								sendServerCommand(mc, "realname " + n);
								return 1;
							})));
		});
	}

	/** Пересчитать сроки вида «2d+12h» в строке, которую отправляет игрок. */
	private static String withTimeCalc(String s) {
		if (s == null || CONFIG == null || !CONFIG.timeCalc) return s;
		if (!TimeCalc.hasExpr(s)) return s;
		try {
			return TimeCalc.replaceAll(s);
		} catch (Throwable e) {
			return s;
		}
	}

	private static void sendChatLine(Minecraft mc, String text) {
		if (mc == null || mc.player == null || text == null) return;
		try {
			mc.player.connection.sendChat(text);
			return;
		} catch (Throwable ignored) {}
		try {
			Object conn = mc.player.connection;
			for (String m : new String[] {"sendChat", "sendChatMessage"}) {
				try {
					conn.getClass().getMethod(m, String.class).invoke(conn, text);
					return;
				} catch (NoSuchMethodException ignored) {}
			}
		} catch (Throwable ignored) {}
	}

	/**
	 * Как в оригинале 1.21.4 (sendUnsignedCommand): команда уходит серверу
	 * сырой строкой одним пакетом, БЕЗ клиентского разбора Brigadier.
	 * Поэтому ник идёт целиком, как написан (хоть кириллицей), без кавычек.
	 */
	public static void sendServerCommand(Minecraft mc, String cmd) {
		if (mc == null || mc.player == null || cmd == null) return;
		String s = cmd.startsWith("/") ? cmd.substring(1) : cmd;
		if (s.isBlank()) return;
		mc.player.connection.send(new ServerboundChatCommandPacket(s));
	}

	private static int pardon(String nick, String type) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || nick == null || nick.length() < 3) return 0;
		String t = type == null ? "" : type.toLowerCase();
		if (t.contains("jail") || t.contains("джайл") || t.contains("посад")) {
			sendServerCommand(mc, "jail free " + nick);
		} else if (t.contains("ban") || t.contains("бан")) {
			sendServerCommand(mc, "unban " + nick);
		} else if (t.contains("warn") || t.contains("варн") || t.contains("пред")) {
			sendServerCommand(mc, "unwarn " + nick);
		} else if (t.contains("kick") || t.contains("кик")) {
			return 1;
		} else {
			sendServerCommand(mc, "unmute " + nick);
		}
		return 1;
	}

	private static void tickInput(Minecraft client) {
		if (client == null) return;
		// Синхронизируем состояние ПКМ на каждом тике, в том числе когда открыт
		// любой экран или ещё не загружен игрок. Иначе закрытие GUI при зажатой
		// кнопке воспринимается как новый клик по игроку.
		tickRmbPlayer(client);
		if (client.player == null || client.getWindow() == null) return;
		ChestDump.tick(client);
		tickChestKey(client);
		NickWatch.tick(client);
		ChatHighlight.tick();
		ChatSearch.tick(client);
		tickMenuKey(client);
		tickFreezeChat(client);
		if (client.gui.screen() instanceof PunishScreen || client.gui.screen() instanceof PunishEditScreen
				|| client.gui.screen() instanceof ReplacerScreen || client.gui.screen() instanceof ChatLogScreen
				|| client.gui.screen() instanceof MainMenuScreen) {
			while (chatLogKey.consumeClick()) { /* уже в экране истории — не открывать повторно */ }
			while (quickCopyKey.consumeClick()) { /* не выполнять сочетание после закрытия окна */ }
			pWasDown = true;
			nWasDown = true;
			mouseWasDown = true;
			mmbWasDown = true;
			return;
		}
		if (client.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Player pl && pl != client.player) {
			hoverNick = profileName(pl);
			try {
				PunishChat.notePlayer(pl);
			} catch (Throwable ignored) {}
		}
		while (openKey.consumeClick()) openOverlay(client, "");
		while (editKey.consumeClick()) openEditor(client);
		while (replacerKey.consumeClick()) openReplacer(client);
		while (chatLogKey.consumeClick()) openChatLog(client, "");
		if (client.gui.screen() == null && OWO_CONFIG != null && OWO_CONFIG.quickCopyEnabled()) {
			while (quickCopyKey.consumeClick()) {
				if (!QuickPlayerTools.copyTarget(client) && client.gui != null) {
					client.gui.hud.setOverlayMessage(Component.translatable("text.friends_punish.quick_copy_hint"), false);
				}
			}
		} else {
			while (quickCopyKey.consumeClick()) { /* отключено или открыт GUI */ }
		}
	}

	private static boolean chatOpen(Minecraft client) {
		return client.gui.screen() instanceof ChatScreen;
	}

	private static void tickFreezeChat(Minecraft client) {
		boolean open = client.gui.screen() instanceof ChatScreen;
		if (!chatFocused && open) {
			if (CONFIG != null && CONFIG.freezeChatOnFocus && client.gui != null) {
				try {
					// 26.3: чат достаём через ChatBridge (getChat у Gui больше нет),
					// прокрутку держим через resetChatScroll.
					net.minecraft.client.gui.components.ChatComponent chat = ChatBridge.chat();
					if (chat != null) chat.resetChatScroll();
				} catch (Throwable ignored) {}
			}
			chatFocused = true;
		} else if (chatFocused && !open) {
			chatFocused = false;
		}
	}

	/** Клавиша быстрой очистки сундука. KeyMapping не работает при открытом GUI, поэтому читаем клавишу напрямую. */
	private static void tickChestKey(Minecraft client) {
		if (client.gui.screen() == null || !(client.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)) {
			chestWasDown = false;
			return;
		}
		int k = Keys.of(CONFIG == null ? 0 : CONFIG.keyChest, InputConstants.KEY_C);
		boolean down = InputConstants.isKeyDown(k);
		if (down && !chestWasDown) {
			boolean intoChest = InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)
					|| InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
			ChestDump.request(client, intoChest);
		}
		chestWasDown = down;
	}

	private static boolean menuWasDown = false;

	/** Правый Shift — главное меню мода. */
	private static void tickMenuKey(Minecraft client) {
		if (client.getWindow() == null) return;
		boolean down = InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
		if (down && !menuWasDown && client.gui.screen() == null) {
			client.gui.setScreen(new MainMenuScreen());
		}
		menuWasDown = down;
	}

	private static void tickRawKeys(Minecraft client) {
		if (chatOpen(client)) {
			pWasDown = true;
			nWasDown = true;
			return;
		}
		if (client.gui.screen() != null && !(client.gui.screen() instanceof PunishScreen) && !(client.gui.screen() instanceof PunishEditScreen)) {
			pWasDown = false;
			nWasDown = false;
			return;
		}
		long win = client.getWindow().handle();
		int kMenu = Keys.of(CONFIG == null ? 0 : CONFIG.keyMenu, InputConstants.KEY_P);
		int kEdit = Keys.of(CONFIG == null ? 0 : CONFIG.keyEditor, InputConstants.KEY_N);
		boolean p = InputConstants.isKeyDown(kMenu);
		boolean n = InputConstants.isKeyDown(kEdit);
		if (p && !pWasDown) {
			if (client.gui.screen() instanceof PunishScreen) client.gui.setScreen(null);
			else openOverlay(client, "");
		}
		if (n && !nWasDown) {
			if (client.gui.screen() instanceof PunishEditScreen) client.gui.setScreen(null);
			else openEditor(client);
		}
		pWasDown = p;
		nWasDown = n;
	}

	private static void tickRmbPlayer(Minecraft client) {
		if (client == null) return;
		boolean down = client.mouseHandler != null && client.mouseHandler.isRightPressed();
		boolean screenOpen = client.gui == null || client.gui.screen() != null;
		boolean quickCopy = OWO_CONFIG != null && OWO_CONFIG.quickCopyEnabled();
		boolean enabled = (CONFIG != null && CONFIG.rmbOnPlayer) || quickCopy;
		boolean worldReady = client.player != null && client.level != null;

		// Gate всегда запоминает физическое состояние кнопки. Во время любого GUI,
		// загрузки мира или отключённой функции клики только синхронизируются —
		// открыть наказания можно исключительно новым нажатием уже в игровом мире.
		if (!RMB_GATE.shouldActivate(down, screenOpen, worldReady, enabled)) return;
		if (client.hitResult instanceof EntityHitResult hit
				&& hit.getEntity() instanceof Player pl && pl != client.player) {
			boolean shift = InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)
					|| InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
			if (quickCopy && shift) QuickPlayerTools.copyPlayer(pl);
			else if (CONFIG != null && CONFIG.rmbOnPlayer) openOverlay(client, profileName(pl));
		}
	}

	private static String currentNick(Minecraft client) {
		if (client != null && client.gui.screen() instanceof PunishScreen ps) return ps.nickValue();
		return hoverNick == null ? "" : hoverNick;
	}

	private static String profileName(Object who) {
		if (who == null) return null;
		if (who instanceof Player pl) {
			try {
				Object gp = pl.getGameProfile();
				String n = invokeName(gp);
				if (n != null) return n;
			} catch (Throwable ignored) {}
			try {
				String vis = pl.getName().getString();
				if (vis != null && vis.length() >= 3) return vis;
			} catch (Throwable ignored) {}
		}
		return invokeName(who);
	}

	private static java.util.UUID profileUuid(Object who) {
		if (who == null) return null;
		try {
			if (who instanceof Player pl) return pl.getUUID();
		} catch (Throwable ignored) {}
		return PunishChat.uuidOf(who);
	}

	private static String invokeName(Object o) {
		if (o == null) return null;
		for (String method : new String[] {"name", "getName"}) {
			try {
				Object n = o.getClass().getMethod(method).invoke(o);
				if (n == null) continue;
				if (n instanceof java.util.Optional<?> opt) n = opt.orElse(null);
				if (n == null) continue;
				String s = n instanceof Component c ? c.getString() : n.toString();
				if (s != null && s.startsWith("Optional[")) {
					int a = s.indexOf('[');
					int b = s.lastIndexOf(']');
					if (a >= 0 && b > a) s = s.substring(a + 1, b);
				}
				if (s != null) {
					s = s.trim();
					if (s.length() >= 3 && s.length() <= 16
							&& s.matches("[A-Za-z0-9_А-Яа-яЁёІіЇїЄєҐґ]+")) return s;
				}
			} catch (Throwable ignored) {}
		}
		return null;
	}

	public static Path configFile() {
		Path dir = FabricLoader.getInstance().getConfigDir();
		Path now = dir.resolve("friends_punish.json");
		Path old = dir.resolve("mineblaze_punish.json");
		try {
			// переезд со старого имени мода: настройки и правила не теряются
			if (!java.nio.file.Files.exists(now) && java.nio.file.Files.exists(old)) {
				java.nio.file.Files.copy(old, now);
			}
		} catch (Throwable ignored) {}
		return now;
	}

	public static void openOverlay(Minecraft client, String name) {
		if (client == null) return;
		String n = name == null ? "" : PunishChat.resolveForMenu(name);
		client.gui.setScreen(new PunishScreen(n == null ? "" : n));
	}

	public static void openRuleOverlay(Minecraft client, String name, String rule) {
		if (client == null) return;
		String n = name == null ? "" : PunishChat.resolveForMenu(name.trim());
		client.gui.setScreen(new RulePunishScreen(n == null ? "" : n, rule == null ? "" : rule));
	}

	public static void openEditor(Minecraft client) {
		if (client == null) return;
		net.minecraft.client.gui.screens.Screen parent = client.gui.screen() instanceof PunishScreen ? client.gui.screen() : null;
		client.gui.setScreen(new PunishEditScreen(parent));
	}

	public static void openReplacer(Minecraft client) {
		if (client == null) return;
		client.gui.setScreen(new ReplacerScreen());
	}

	public static void openChatLog(Minecraft client, String query) {
		if (client == null) return;
		client.gui.setScreen(new ChatLogScreen(query));
	}

	/**
	 * Сообщение чата пришло с сервера: ставим кнопки и пишем строку в лог.
	 * В лог идёт текст как пришёл, без добавленных модом действий; оригинальный
	 * ник автора извлекается из метаданных исходного сообщения, если они доступны.
	 */
	static Component onGameMessage(Component message) {
		String original = null;
		try {
			Component shown = message;
			if (CONFIG != null && CONFIG.colorAbuse) shown = PunishChat.stripColorAbuse(shown);
			AutoExampleSolver.observe(shown.getString());
			Component moderated = ChatModerationFeatures.process(shown, null);
			Component highlighted = TriggerWordHighlighter.apply(moderated);
			Component decorated = PunishChat.addSuspectButtonsAuto(PunishChat.decorate(highlighted));
			decorated = PunishExtraButtons.decorate(decorated, decorated.getString());
			original = PunishChat.buttonNick(decorated);
			return decorated;
		} finally {
			// Запись в лог — в любом случае, даже если с кнопками что-то пошло не так.
			logIn(message, original);
		}
	}

	/**
	 * Записать пришедшее сообщение в лог.
	 *
	 * @param original оригинальный ник автора, если мод его знает (иначе null)
	 */
	private static void logIn(Object message, String original) {
		try {
			if (CONFIG != null && !CONFIG.chatLogEnabled) return;
			if (message == null) return;
			String text = message instanceof Component c ? c.getString() : String.valueOf(message);
			if (text == null || text.isBlank()) return;
			try {
				// Интерактивные кнопки не должны попадать в текстовый лог.
				text = LogLine.withoutButtons(text);
				text = LogLine.withOriginal(text, original);
			} catch (Throwable ignored) {}
			ChatLog.log(text, "");
		} catch (Throwable ignored) {}
	}

	private static void logOut(String msg) {
		try {
			if (CONFIG != null && !CONFIG.chatLogEnabled) return;
			if (msg == null || msg.isBlank()) return;
			ChatLog.log(msg.startsWith("/") ? msg : msg, "→");
		} catch (Throwable ignored) {}
	}

	public static void syncKeys() {
		if (CONFIG == null) return;
		// В настройках клавиши записаны в старой нумерации — переводим в коды игры 26.3.
		setMap(openKey, Keys.of(CONFIG.keyMenu, InputConstants.KEY_P));
		setMap(editKey, Keys.of(CONFIG.keyEditor, InputConstants.KEY_N));
	}

	private static void setMap(KeyMapping km, int code) {
		if (km == null || code <= 0) return;
		try {
			Object key = InputConstants.Type.KEYBOARD.getOrCreate(code);
			for (String m : new String[] {"setKey", "setBoundKey"}) {
				try {
					km.getClass().getMethod(m, InputConstants.Key.class).invoke(km, key);
					break;
				} catch (Throwable ignored) {}
			}
			for (String m : new String[] {"resetMapping", "updateKeysByCode"}) {
				try {
					KeyMapping.class.getMethod(m).invoke(null);
					break;
				} catch (Throwable ignored) {}
			}
		} catch (Throwable ignored) {}
	}

	public static void reloadConfig() {
		CONFIG = PunishConfig.load(configFile());
		syncKeys();
	}
}
