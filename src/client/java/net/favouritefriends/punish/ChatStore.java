package net.favouritefriends.punish;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.fabricmc.loader.api.FabricLoader;
import net.favouritefriends.punish.mixin.ChatComponentAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Чат между запусками игры.
 *
 * Каждое сообщение чата дописывается в файл
 * .minecraft/config/mb-chatlog/chat-history.jsonl (та же папка, что и логи) —
 * целиком: с цветами, кнопками и подсказками. При следующем запуске игры эти
 * сообщения возвращаются в чат, их можно листать и искать как обычно.
 *
 * Сколько хранится:
 *  - не дольше chatKeepDays дней (как логи: старое убирается при запуске игры);
 *  - не больше ChatSearch.MAX_MESSAGES сообщений — столько вмещает сам чат;
 *  - файл не разрастается: одно сообщение занимает не больше MAX_LINE символов,
 *    весь файл — не больше MAX_FILE_BYTES.
 *
 * F3+D очищает чат совсем — вместе с сохранённым.
 *
 * Всё это работает, только когда в настройках включены «Функции ChatPatches» и
 * «Сохранять чат между запусками». Если «Функции ChatPatches» выключены, мод к
 * сохранённому чату не прикасается: не читает его, не дописывает и не стирает —
 * файл лежит как есть и вернётся в чат, когда функции включат снова.
 *
 * Игру запись не тормозит: в момент прихода сообщение только кладётся в очередь,
 * перевод в текст и запись на диск делает отдельный поток.
 */
public final class ChatStore {

	/** Месяц — столько же по умолчанию хранятся логи. */
	public static final int MONTH = 31;
	public static final int THREE_MONTHS = 93;
	public static final int DEFAULT_KEEP_DAYS = MONTH;

	private static final String FILE_NAME = "chat-history.jsonl";
	private static final long DAY_MS = 86_400_000L;
	/** Сколько сообщений может ждать записи, если диск не успевает. */
	private static final int QUEUE_LIMIT = 50_000;
	/** Сообщения идут пачками: ждём столько миллисекунд и пишем пачку за один раз. */
	private static final long BATCH_MS = 250L;
	/** Больше этого за один раз на диск не пишем. */
	private static final int WRITE_CHARS = 1 << 20;
	/** Самая длинная строка файла. Длиннее бывают только сообщения с огромными подсказками. */
	private static final int MAX_LINE = 16_384;
	/** Сколько текста остаётся от сообщения, которое не уместилось даже без подсказок. */
	private static final int MAX_PLAIN = 4_000;
	/** Файл больше этого размера сокращается сразу, не дожидаясь перезапуска игры. */
	private static final long MAX_FILE_BYTES = 64L << 20;
	/** Сколько символов остаётся в файле после сокращения — с запасом до предела, чтобы не сокращать на каждом шагу. */
	private static final long KEEP_CHARS = 24_000_000L;
	/**
	 * «Время появления» для возвращённых сообщений. Оно далеко в прошлом, поэтому
	 * при закрытом чате старые сообщения не всплывают на экране как новые.
	 */
	private static final int OLD_TICK = -1_000_000;
	/**
	 * Сохранённый чат возвращается в окно чата не разом, а частями — по столько
	 * сообщений за тик. Так игра при запуске не замирает даже на долю секунды.
	 */
	private static final int RESTORE_STEP = 512;
	private static final long NO_TIME = -1L;

	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

	/** Команда потоку записи: стереть сохранённый чат. */
	private static final Object CLEAR = new Object();

	/**
	 * Сообщение, которое ждёт записи.
	 *
	 * @param count    сколько раз подряд оно пришло (счётчик (x2) в чате)
	 * @param replaces время прошлой записи, которую эта заменяет (0 — никакую): в чате
	 *                 повтор встал на место прошлого сообщения, и после перезапуска
	 *                 должна вернуться только последняя запись
	 */
	private record Item(long time, int count, long replaces, GuiMessageSource source, GuiMessageTag tag,
			Component content, HolderLookup.Provider registries) {}

	/** Сообщение, прочитанное из файла. */
	private record Entry(long time, GuiMessageSource source, GuiMessageTag tag, Component content) {}

	private static final LinkedBlockingQueue<Object> queue = new LinkedBlockingQueue<>(QUEUE_LIMIT);

	private static volatile Path file;
	private static volatile boolean started;
	/** Прочитанный с диска чат, который ждёт, пока его вставят в окно чата. */
	private static volatile List<Entry> loaded;
	/** Чат очистили (F3+D) раньше, чем он дочитался, — прочитанное не показываем. */
	private static volatile boolean dropLoaded;
	/** Чтобы очистка и конец чтения не пересеклись. */
	private static final Object LOAD_LOCK = new Object();
	private static volatile int keepDays = DEFAULT_KEEP_DAYS;
	private static volatile boolean loadOnStart = true;
	/** При запуске стереть файл: функции чата включены, а сохранение между запусками — нет. */
	private static volatile boolean wipeOnStart;

	// Этими полями пользуется только игровой поток.
	/** Сохранённый чат, который ещё не весь вставлен в окно чата (самое новое — первым). */
	private static List<GuiMessage> pending;
	private static int pendingPos;
	/** Время последней записи: у каждой записи оно своё, даже если сообщения пришли в одну миллисекунду. */
	private static long lastTime;

	// Этими полями пользуется только поток записи.
	private static int linesInFile;
	private static long bytesInFile;
	/** Чат очистили, но файл стереть не удалось — пробуем ещё раз перед следующей записью. */
	private static boolean wipePending;
	/** Уже проверено, что файл кончается переводом строки. */
	private static boolean tailChecked;
	private static DynamicOps<JsonElement> builtin;

	private ChatStore() {}

	// ------------------------------------------------------------------
	//  НАСТРОЙКА
	// ------------------------------------------------------------------

	/**
	 * Вызывается один раз при запуске мода. Диск здесь не читается.
	 *
	 * Что будет с сохранённым чатом при запуске игры:
	 *  - «Функции ChatPatches» выключены — ничего: файл не читается и не стирается;
	 *  - функции включены, «Сохранять чат между запусками» тоже — чат возвращается в окно чата;
	 *  - функции включены, а сохранение выключено — файл стирается.
	 */
	public static void init(PunishConfig cfg) {
		boolean on = cfg != null && cfg.chatPatches;
		boolean keep = on && cfg.chatKeep;
		init(keep, on && !keep, cfg == null ? DEFAULT_KEEP_DAYS : cfg.chatKeepDays);
	}

	/**
	 * @param load true — при запуске вернуть сохранённый чат в окно чата
	 * @param wipe true — при запуске стереть сохранённый чат (сохранение выключено галочкой);
	 *             если оба false, файл остаётся нетронутым
	 */
	private static void init(boolean load, boolean wipe, int days) {
		keepDays = days <= 0 ? 0 : Math.min(3650, days);
		loadOnStart = load;
		wipeOnStart = wipe && !load;
		try {
			Path dir = FabricLoader.getInstance().getConfigDir().resolve("mb-chatlog");
			Files.createDirectories(dir);
			file = dir.resolve(FILE_NAME);
		} catch (Throwable e) {
			file = null;
		}
	}

	/** Подпись срока для кнопки в настройках. */
	public static String label(int days) {
		if (days <= 0) return "без срока";
		if (days == MONTH) return "1 месяц";
		if (days == THREE_MONTHS) return "3 месяца";
		return days + " дн.";
	}

	/** Следующий срок по нажатию кнопки: месяц → три месяца → месяц. */
	public static int nextKeepDays(int days) {
		return days == MONTH ? THREE_MONTHS : MONTH;
	}

	/** Сохраняется ли чат прямо сейчас: включены и «Функции ChatPatches», и сохранение между запусками. */
	private static boolean enabled() {
		PunishConfig cfg = PunishClient.CONFIG;
		return ChatPatches.on() && cfg.chatKeep;
	}

	/** Срок хранения в днях. Берётся из настроек, поэтому кнопка в меню действует сразу. */
	private static int days() {
		PunishConfig cfg = PunishClient.CONFIG;
		int d = cfg == null ? keepDays : cfg.chatKeepDays;
		return d <= 0 ? 0 : Math.min(3650, d);
	}

	// ------------------------------------------------------------------
	//  ИГРОВОЙ ПОТОК
	// ------------------------------------------------------------------

	/** Каждый тик клиента: запустить чтение, когда игра загрузилась, и вернуть чат на место. */
	public static void tick(Minecraft client) {
		try {
			step(client);
		} catch (Throwable ignored) {
			// Что бы ни случилось с сохранённым чатом, игра из-за него падать не должна.
		}
	}

	private static void step(Minecraft client) {
		if (file == null || client == null) return;
		if (!started) {
			// Ждём конца загрузки игры: раньше чат всё равно не показать.
			boolean ready = client.player != null;
			if (!ready) {
				try {
					ready = client.isGameLoadFinished();
				} catch (Throwable ignored) {
					ready = true;
				}
			}
			if (!ready) return;
			started = true;
			Thread t = new Thread(ChatStore::work, "friends-punish-chat");
			t.setDaemon(true);
			t.setPriority(Thread.NORM_PRIORITY - 1);
			t.start();
			return;
		}
		if (!ChatPatches.on()) {
			// Функции чата выключили, пока сохранённый чат ещё возвращался, — дальше не возвращаем.
			if (pending != null || loaded != null) stopRestore();
			return;
		}
		if (pending == null) {
			List<Entry> list = loaded;
			if (list == null) return;
			ChatComponent chat = ChatBridge.chat();
			if (chat == null) return;
			loaded = null;
			try {
				pending = block(chat, list);
				pendingPos = 0;
			} catch (Throwable e) {
				pending = null;
			}
		}
		if (pending != null) {
			try {
				restoreStep();
			} catch (Throwable e) {
				pending = null;
			}
		}
	}

	/** Новое сообщение в чате — поставить в очередь на запись. */
	public static long add(GuiMessage message) {
		return add(message, 1, 0L);
	}

	/**
	 * Новое сообщение в чате — поставить в очередь на запись.
	 *
	 * @param count    сколько раз подряд оно пришло
	 * @param replaces время записи прошлого такого же сообщения, которое оно заменило в чате (0 — никакое)
	 * @return время, под которым сообщение записано, или 0, если оно не записывается
	 */
	public static long add(GuiMessage message, int count, long replaces) {
		if (file == null || message == null || !enabled()) return 0L;
		Component content = message.content();
		if (content == null) return 0L;
		// Красная подсветка нарушения живёт пару секунд — сохраняем строку в обычном виде.
		content = ChatHighlight.plain(content);
		HolderLookup.Provider registries = null;
		try {
			ClientPacketListener connection = Minecraft.getInstance().getConnection();
			if (connection != null) registries = connection.registryAccess();
		} catch (Throwable ignored) {}
		long time = Math.max(System.currentTimeMillis(), lastTime + 1);
		lastTime = time;
		// Очередь переполнена (диск завис) — сообщение просто не попадёт в файл.
		boolean queued = queue.offer(new Item(time, Math.max(1, count), replaces, message.source(), message.tag(),
				content, registries));
		return queued ? time : 0L;
	}

	/** Сохранённый чат, который ещё не весь вернулся в окно чата, больше не возвращать. Файл не трогается. */
	public static void stopRestore() {
		synchronized (LOAD_LOCK) {
			dropLoaded = true;
			loaded = null;
		}
		pending = null;
	}

	/** Чат очистили через F3+D — стираем и сохранённое. */
	public static void clear() {
		if (file == null) return;
		synchronized (LOAD_LOCK) {
			dropLoaded = true;
			loaded = null;
		}
		pending = null;
		queue.clear();
		queue.offer(CLEAR);
	}

	/** Выход из игры: дописать всё, что ещё в очереди. */
	public static void shutdown() {
		if (!started) return;
		try {
			CountDownLatch done = new CountDownLatch(1);
			if (queue.offer(done)) done.await(3, TimeUnit.SECONDS);
		} catch (Throwable ignored) {}
	}

	/**
	 * Прочитанный чат в том виде, в каком он встанет в окно чата: самое новое
	 * первым, над сообщениями каждого дня — строка с датой, в самом низу — отметка,
	 * что выше идёт сохранённый чат. null — вставлять нечего.
	 */
	private static List<GuiMessage> block(ChatComponent chat, List<Entry> list) {
		if (list.isEmpty()) return null;
		List<GuiMessage> all = ((ChatComponentAccessor) chat).friendsPunish$allMessages();
		int room = ChatSearch.MAX_MESSAGES - all.size();
		if (room < 3) return null;

		List<GuiMessage> block = new ArrayList<>(Math.min(room, list.size() + 64));
		Entry newest = list.get(list.size() - 1);
		block.add(mark("— выше сохранённый чат, до " + STAMP.format(when(newest.time())) + " —"));
		LocalDate day = when(newest.time()).toLocalDate();
		for (int i = list.size() - 1; i >= 0; i--) {
			Entry e = list.get(i);
			LocalDate d = when(e.time()).toLocalDate();
			boolean newDay = !d.equals(day);
			// Место нужно самому сообщению, дате над ним и — если день сменился — дате над прошлым днём.
			if (block.size() + (newDay ? 3 : 2) > room) break;
			if (newDay) {
				block.add(mark("——— " + DAY.format(day) + " ———"));
				day = d;
			}
			block.add(new GuiMessage(OLD_TICK, withTime(e), null, e.source(), e.tag()));
		}
		block.add(mark("——— " + DAY.format(day) + " ———"));
		return block;
	}

	/**
	 * Сообщение, сохранённое ещё без времени (прошлой версией мода или с выключенным
	 * временем), получает его сейчас — время записи известно. Остальные идут как есть.
	 */
	private static Component withTime(Entry e) {
		Component content = e.content();
		try {
			if (!ChatTime.enabled()) return content;
			String text = content.getString();
			if (text.isBlank() || ChatTime.startsWithTime(text)) return content;
			return Component.empty().append(ChatTime.piece(e.time())).append(content);
		} catch (Throwable ignored) {
			return content;
		}
	}

	/** Вставить в окно чата следующую часть сохранённого чата — под уже стоящие там сообщения. */
	private static void restoreStep() {
		ChatComponent chat = ChatBridge.chat();
		if (chat == null) return;
		ChatComponentAccessor access = (ChatComponentAccessor) chat;
		List<GuiMessage> all = access.friendsPunish$allMessages();
		int before = all.size();
		int count = Math.min(RESTORE_STEP, pending.size() - pendingPos);
		// Пока чат возвращался, пришли новые сообщения, и места стало меньше — самое старое не поместится.
		count = Math.min(count, ChatSearch.MAX_MESSAGES - before);
		if (count <= 0) {
			pending = null;
			return;
		}
		all.addAll(pending.subList(pendingPos, pendingPos + count));
		pendingPos += count;
		if (pendingPos >= pending.size()) pending = null;
		try {
			access.friendsPunish$refreshTrimmedMessages();
		} catch (Throwable broken) {
			// Какое-то старое сообщение не удалось показать — эту часть убираем и дальше не вставляем.
			pending = null;
			all.subList(before, all.size()).clear();
			try {
				access.friendsPunish$refreshTrimmedMessages();
			} catch (Throwable ignored) {}
		}
	}

	private static GuiMessage mark(String text) {
		return new GuiMessage(OLD_TICK, Component.literal(text).withStyle(ChatFormatting.GRAY), null,
				GuiMessageSource.SYSTEM_CLIENT, null);
	}

	private static LocalDateTime when(long time) {
		return LocalDateTime.ofInstant(Instant.ofEpochMilli(time), ZoneId.systemDefault());
	}

	// ------------------------------------------------------------------
	//  ПОТОК ЗАПИСИ
	// ------------------------------------------------------------------

	private static void work() {
		try {
			startUp();
		} catch (Throwable ignored) {
			// Не прочитали — чат просто начнётся с чистого листа.
		}
		List<Object> batch = new ArrayList<>();
		StringBuilder text = new StringBuilder();
		while (true) {
			try {
				Object first = queue.poll(1, TimeUnit.SECONDS);
				if (first == null) continue;
				batch.clear();
				batch.add(first);
				if (first instanceof Item) Thread.sleep(BATCH_MS);
				queue.drainTo(batch);
			} catch (InterruptedException e) {
				return;
			}
			try {
				int lines = 0;
				for (Object job : batch) {
					if (job instanceof Item item) {
						String line = toLine(item);
						if (line == null) continue;
						text.append(line).append('\n');
						lines++;
						if (text.length() > WRITE_CHARS) {
							// Пачка большая — пишем по частям, чтобы не держать её всю в памяти.
							flush(text, lines);
							lines = 0;
						}
					} else if (job == CLEAR) {
						// Всё, что было до очистки, уже не нужно.
						text.setLength(0);
						lines = 0;
						linesInFile = 0;
						bytesInFile = 0;
						tailChecked = false;
						wipePending = !wipe();
					} else if (job instanceof CountDownLatch done) {
						flush(text, lines);
						lines = 0;
						done.countDown();
					}
				}
				flush(text, lines);
			} catch (Throwable e) {
				// Что бы ни случилось с одной пачкой, поток записи продолжает работать.
				text = new StringBuilder();
				tailChecked = false;
			}
		}
	}

	/** Что сделать с сохранённым чатом при запуске игры: вернуть в чат, стереть или не трогать. */
	private static void startUp() {
		if (loadOnStart) {
			load();
		} else if (wipeOnStart) {
			wipePending = !wipe(); // сохранение выключено галочкой — на диске ничего не держим
		} else {
			// «Функции ChatPatches» выключены: файл не читаем и не стираем. Размер запоминаем
			// на случай, если функции включат посреди игры и в файл снова пойдут сообщения.
			bytesInFile = size();
		}
	}

	/** Записать накопленные строки и начать копить заново. */
	private static void flush(StringBuilder text, int lines) {
		try {
			write(text, lines);
		} catch (Throwable e) {
			// Диск занят или файл недоступен: эти сообщения пропали, следующие запишутся как обычно.
			tailChecked = false;
		} finally {
			text.setLength(0);
		}
	}

	/** Стереть файл. Если удалить не дают — хотя бы опустошить. */
	private static boolean wipe() {
		try {
			Files.deleteIfExists(file);
			return true;
		} catch (Throwable ignored) {}
		try {
			Files.write(file, new byte[0]);
			return true;
		} catch (Throwable ignored) {}
		return false;
	}

	/**
	 * Дописать пачку строк в конец файла. Файл открывается только на время записи:
	 * если его удалить или заменить, пока идёт игра, следующая пачка создаст его заново.
	 */
	private static void write(StringBuilder text, int lines) throws IOException {
		if (lines <= 0 || text.isEmpty()) return;
		if (wipePending) {
			// Чат очистили, а стереть файл тогда не дали — в старый файл не дописываем.
			wipePending = !wipe();
			if (wipePending) throw new IOException("файл чата занят");
		}
		Files.createDirectories(file.getParent());
		String out = text.toString();
		if (!tailChecked) {
			// Последняя строка оборвана (игра вылетела посреди записи) — начинаем с новой строки.
			if (endsWithoutNewline()) out = "\n" + out;
			tailChecked = true;
		}
		byte[] bytes = out.getBytes(StandardCharsets.UTF_8);
		// Пачка уходит в файл одним куском: даже если запущены две игры сразу,
		// их строки не перемешаются посередине.
		try (FileChannel ch = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
				StandardOpenOption.APPEND)) {
			ByteBuffer buf = ByteBuffer.wrap(bytes);
			while (buf.hasRemaining()) ch.write(buf);
		}
		linesInFile += lines;
		bytesInFile += bytes.length;
		// Игру давно не перезапускали, и файл вырос вдвое — убираем из него старое.
		if (linesInFile >= ChatSearch.MAX_MESSAGES * 2 || bytesInFile > MAX_FILE_BYTES) {
			int kept = ChatSearch.MAX_MESSAGES;
			try {
				kept = trimFile(cutoff(), ChatSearch.MAX_MESSAGES, null, true);
			} catch (Throwable ignored) {}
			// Даже если сократить не вышло, следующая попытка будет не сразу,
			// а когда наберётся ещё столько же: файл не перечитывается на каждой пачке.
			linesInFile = Math.min(kept, ChatSearch.MAX_MESSAGES);
			bytesInFile = Math.min(size(), MAX_FILE_BYTES / 2);
		}
	}

	private static long size() {
		try {
			return Files.size(file);
		} catch (Throwable e) {
			return 0L; // файла нет
		}
	}

	private static boolean endsWithoutNewline() {
		try {
			long size = Files.size(file);
			if (size <= 0) return false;
			try (SeekableByteChannel ch = Files.newByteChannel(file, StandardOpenOption.READ)) {
				ch.position(size - 1);
				ByteBuffer one = ByteBuffer.allocate(1);
				return ch.read(one) == 1 && one.get(0) != '\n';
			}
		} catch (Throwable e) {
			return false; // файла ещё нет
		}
	}

	/** Сообщения старше этого момента больше не храним. 0 — срока нет. */
	private static long cutoff() {
		int d = days();
		return d <= 0 ? 0L : System.currentTimeMillis() - d * DAY_MS;
	}

	/** Прочитать сохранённый чат, заодно выбросив из файла всё старое. */
	private static void load() {
		List<Entry> out = new ArrayList<>();
		if (Files.isRegularFile(file)) {
			try {
				linesInFile = trimFile(cutoff(), ChatSearch.MAX_MESSAGES, out, true);
			} catch (Throwable e) {
				// Убрать из файла старое не вышло (например, на диске нет места) — тогда просто читаем.
				out = new ArrayList<>();
				try {
					linesInFile = trimFile(cutoff(), ChatSearch.MAX_MESSAGES, out, false);
				} catch (Throwable unreadable) {
					out = new ArrayList<>(); // файл не читается — чат начнётся с чистого листа
				}
			}
			bytesInFile = size();
		}
		synchronized (LOAD_LOCK) {
			if (!dropLoaded) loaded = out;
		}
	}

	/**
	 * Оставить в файле только то, что ещё нужно: строки не старше cutoff, не больше
	 * max самых новых и не больше KEEP_CHARS символов. Файл читается построчно
	 * и целиком в память не берётся.
	 *
	 * @param into    если не null — оставшиеся сообщения заодно разбираются и кладутся сюда
	 * @param replace false — сам файл не трогать, только прочитать
	 * @return сколько сообщений осталось
	 */
	private static int trimFile(long cutoff, int max, List<Entry> into, boolean replace) throws IOException {
		// Первый проход: какие строки подходят по сроку и сколько места они занимают.
		int total = 0;
		int good = 0;
		int replaced = 0; // сколько записей заменено следующими (повторы со счётчиком)
		int[] sizes = new int[1024];
		try (BufferedReader in = reader()) {
			String line;
			while ((line = in.readLine()) != null) {
				total++;
				long t = timeOf(line);
				if (t == NO_TIME || t < cutoff) continue;
				if (good == sizes.length) sizes = Arrays.copyOf(sizes, good * 2);
				sizes[good++] = line.length() + 1;
				if (replacesOf(line) != 0L) replaced++;
			}
		}
		// Сколько самых новых оставить: считаем с конца файла.
		int keep = 0;
		long chars = 0;
		while (keep < good && keep < max) {
			chars += sizes[good - 1 - keep];
			if (chars > KEEP_CHARS && keep > 0) break;
			keep++;
		}
		int skip = good - keep;
		// При чтении (into != null) заодно выбрасываем из файла записи, заменённые повторами.
		boolean rewrite = replace && (good != total || skip > 0 || (into != null && replaced > 0));
		if (!rewrite && into == null) return good;

		// Второй проход: переписываем подходящие строки в новый файл.
		Path tmp = file.resolveSibling(FILE_NAME + ".tmp");
		int kept = 0;
		BufferedWriter out = rewrite ? Files.newBufferedWriter(tmp, StandardCharsets.UTF_8) : null;
		// Строка пишется в новый файл с задержкой на одну: если следующая её заменяет, она не нужна.
		String held = null;
		long heldTime = 0L;
		try (BufferedReader in = reader()) {
			String line;
			while ((line = in.readLine()) != null) {
				long t = timeOf(line);
				if (t == NO_TIME || t < cutoff) continue;
				if (skip > 0) {
					skip--;
					continue;
				}
				long replaces = replacesOf(line);
				if (into != null) {
					Entry e = parse(line, t);
					if (e == null) continue; // строка испорчена — выбрасываем
					// Повтор со счётчиком встаёт на место прошлой записи — как это было в чате.
					if (replaces != 0L && !into.isEmpty() && into.get(into.size() - 1).time() == replaces) {
						into.remove(into.size() - 1);
					}
					into.add(e);
				}
				if (out != null) {
					if (held != null) {
						if (replaces != 0L && replaces == heldTime) {
							kept--;
						} else {
							out.write(held);
							out.write('\n');
						}
					}
					held = line;
					heldTime = t;
				}
				kept++;
			}
			if (out != null && held != null) {
				out.write(held);
				out.write('\n');
			}
		} finally {
			if (out != null) out.close();
		}
		if (out != null) {
			try {
				if (kept == 0) {
					Files.deleteIfExists(tmp);
					Files.deleteIfExists(file);
				} else {
					// Старый файл заменяется новым только когда новый записан целиком.
					try {
						Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
					} catch (IOException e) {
						Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
					}
				}
				tailChecked = true; // новый файл записан целыми строками
			} catch (IOException busy) {
				// Заменить файл не дали (занят другой программой) — остаётся старый,
				// лишнее уберётся в следующий раз. Прочитанный чат при этом не пропадает.
				try {
					Files.deleteIfExists(tmp);
				} catch (IOException ignored) {}
			}
		}
		return kept;
	}

	/** Чтение, которое не падает на испорченных байтах: они просто заменяются значком. */
	private static BufferedReader reader() throws IOException {
		return new BufferedReader(new InputStreamReader(Files.newInputStream(file), StandardCharsets.UTF_8), 1 << 16);
	}

	/** Время сообщения из начала строки: {"t":1760450000000,... Без разбора всей строки. */
	private static long timeOf(String line) {
		int n = line.length();
		if (n < 10 || !line.startsWith("{\"t\":") || line.charAt(n - 1) != '}') return NO_TIME;
		long v = 0;
		int i = 5;
		while (i < n && i < 24) {
			char ch = line.charAt(i);
			if (ch < '0' || ch > '9') break;
			v = v * 10 + (ch - '0');
			i++;
		}
		return i == 5 ? NO_TIME : v;
	}

	/**
	 * Время записи, которую заменяет эта строка: {"t":…,"n":3,"r":1760450000000,…
	 * 0 — строка ничего не заменяет. Без разбора всей строки.
	 */
	private static long replacesOf(String line) {
		int n = line.length();
		int i = 5;
		while (i < n && isDigit(line.charAt(i))) i++;
		if (line.startsWith(",\"n\":", i)) {
			i += 5;
			while (i < n && isDigit(line.charAt(i))) i++;
		}
		if (!line.startsWith(",\"r\":", i)) return 0L;
		i += 5;
		long v = 0;
		int digits = 0;
		while (i < n && digits < 19 && isDigit(line.charAt(i))) {
			v = v * 10 + (line.charAt(i) - '0');
			i++;
			digits++;
		}
		return digits == 0 ? 0L : v;
	}

	private static boolean isDigit(char ch) {
		return ch >= '0' && ch <= '9';
	}

	// ------------------------------------------------------------------
	//  СООБЩЕНИЕ <-> СТРОКА ФАЙЛА
	// ------------------------------------------------------------------

	/** Строка файла: время, источник, метка и само сообщение в том виде, как его хранит игра. */
	private static String toLine(Item item) {
		try {
			JsonObject o = new JsonObject();
			o.addProperty("t", item.time());
			// Счётчик повторов и время заменённой записи идут сразу за временем — их читают без разбора строки.
			if (item.count() > 1) o.addProperty("n", item.count());
			if (item.replaces() != 0L) o.addProperty("r", item.replaces());
			if (item.source() == GuiMessageSource.PLAYER) o.addProperty("s", "P");
			else if (item.source() == GuiMessageSource.SYSTEM_CLIENT) o.addProperty("s", "C");
			String tag = tagCode(item.tag());
			if (!tag.equals("p")) o.addProperty("g", tag);
			DynamicOps<JsonElement> ops = ops(item.registries());
			o.add("c", encode(item.content(), ops));
			String line = GSON.toJson(o);
			if (line.length() > MAX_LINE) {
				// Обычно столько места занимают подсказки (предмет с длинным описанием) — сохраняем без них.
				JsonElement lighter = tryEncode(strip(item.content(), ops, NO_HOVERS), ops);
				if (lighter != null) {
					o.add("c", lighter);
					line = GSON.toJson(o);
				}
			}
			if (line.length() > MAX_LINE) {
				String text = item.content().getString();
				if (text.length() > MAX_PLAIN) text = text.substring(0, MAX_PLAIN) + "…";
				o.add("c", new JsonPrimitive(text));
				line = GSON.toJson(o);
			}
			return line;
		} catch (Throwable e) {
			return null;
		}
	}

	private static Entry parse(String line, long time) {
		try {
			JsonObject o = JsonParser.parseString(line).getAsJsonObject();
			JsonElement c = o.get("c");
			if (c == null || c.isJsonNull()) return null;
			GuiMessageSource source = GuiMessageSource.SYSTEM_SERVER;
			if (o.has("s")) {
				String s = o.get("s").getAsString();
				if (s.equals("P")) source = GuiMessageSource.PLAYER;
				else if (s.equals("C")) source = GuiMessageSource.SYSTEM_CLIENT;
			}
			GuiMessageTag tag = tagOf(o.has("g") ? o.get("g").getAsString() : "p");
			return new Entry(time, source, tag, decode(c));
		} catch (Throwable e) {
			return null;
		}
	}

	/** Метка сообщения (цветная полоска слева при открытом чате) одной буквой. */
	private static String tagCode(GuiMessageTag tag) {
		if (tag == null) return "0";
		if (tag.equals(GuiMessageTag.systemSinglePlayer())) return "p";
		if (tag.equals(GuiMessageTag.system())) return "s";
		if (tag.equals(GuiMessageTag.chatNotSecure())) return "n";
		if (tag.equals(GuiMessageTag.chatError())) return "e";
		return "0";
	}

	private static GuiMessageTag tagOf(String code) {
		return switch (code) {
			case "p" -> GuiMessageTag.systemSinglePlayer();
			case "s" -> GuiMessageTag.system();
			case "n" -> GuiMessageTag.chatNotSecure();
			case "e" -> GuiMessageTag.chatError();
			default -> null;
		};
	}

	private static DynamicOps<JsonElement> ops(HolderLookup.Provider registries) {
		if (registries != null) {
			try {
				return registries.createSerializationContext(JsonOps.INSTANCE);
			} catch (Throwable ignored) {}
		}
		return builtinOps();
	}

	/** Без сервера доступно только то, что встроено в саму игру. */
	private static DynamicOps<JsonElement> builtinOps() {
		DynamicOps<JsonElement> ops = builtin;
		if (ops == null) {
			try {
				ops = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY)
						.createSerializationContext(JsonOps.INSTANCE);
			} catch (Throwable e) {
				ops = JsonOps.INSTANCE;
			}
			builtin = ops;
		}
		return ops;
	}

	/** Что убирать из сообщения, которое не удалось записать как есть. */
	private static final int ONLY_BROKEN = 0; // только те подсказки и клики, которые не записываются
	private static final int NO_HOVERS = 1;   // ещё и все подсказки при наведении
	private static final int NO_EVENTS = 2;   // все подсказки и все клики

	/**
	 * Сообщение в том же виде, в каком игра передаёт текст по сети. Если что-то
	 * в нём записать нельзя (например, «открыть файл» у строки про скриншот),
	 * убираем только это; не помогло — все подсказки и клики; в крайнем случае
	 * остаётся один текст.
	 */
	static JsonElement encode(Component content, DynamicOps<JsonElement> ops) {
		JsonElement json = tryEncode(content, ops);
		if (json == null) json = tryEncode(strip(content, ops, ONLY_BROKEN), ops);
		if (json == null) json = tryEncode(strip(content, ops, NO_EVENTS), ops);
		if (json == null) json = new JsonPrimitive(content.getString());
		return json;
	}

	private static JsonElement tryEncode(Component content, DynamicOps<JsonElement> ops) {
		try {
			return ComponentSerialization.CODEC.encodeStart(ops, content).result().orElse(null);
		} catch (Throwable e) {
			return null;
		}
	}

	/** Копия сообщения без лишнего: что именно убирать, говорит mode. */
	private static Component strip(Component node, DynamicOps<JsonElement> ops, int mode) {
		Style style = node.getStyle();
		HoverEvent hover = style.getHoverEvent();
		if (hover != null && (mode != ONLY_BROKEN || !fits(HoverEvent.CODEC, hover, ops))) {
			style = style.withHoverEvent(null);
		}
		ClickEvent click = style.getClickEvent();
		if (click != null && (mode == NO_EVENTS || !fits(ClickEvent.CODEC, click, ops))) {
			style = style.withClickEvent(null);
		}
		ComponentContents contents = node.getContents();
		if (contents instanceof TranslatableContents tr) {
			Object[] args = tr.getArgs();
			Object[] clean = new Object[args.length];
			for (int i = 0; i < args.length; i++) {
				clean[i] = args[i] instanceof Component arg ? strip(arg, ops, mode) : args[i];
			}
			contents = new TranslatableContents(tr.getKey(), tr.getFallback(), clean);
		}
		MutableComponent out = MutableComponent.create(contents).setStyle(style);
		for (Component child : node.getSiblings()) out.append(strip(child, ops, mode));
		return out;
	}

	/** Можно ли записать эту подсказку или этот клик. */
	private static <T> boolean fits(Codec<T> codec, T value, DynamicOps<JsonElement> ops) {
		try {
			return codec.encodeStart(ops, value).result().isPresent();
		} catch (Throwable e) {
			return false;
		}
	}

	/**
	 * Обратно из файла в сообщение. Подсказка может ссылаться на то, чего без
	 * сервера нет (например, зачарованный предмет), — тогда убираем только её:
	 * текст, цвета, кнопки и остальные подсказки остаются.
	 */
	static Component decode(JsonElement json) {
		Component content = tryDecode(json);
		if (content != null) return content;
		JsonElement copy = json.deepCopy();
		if (dropEvents(copy, false)) {
			content = tryDecode(copy);
			if (content != null) return content;
		}
		if (dropEvents(copy, true)) {
			content = tryDecode(copy);
			if (content != null) return content;
		}
		StringBuilder text = new StringBuilder();
		plainText(json, text);
		return Component.literal(text.toString());
	}

	private static Component tryDecode(JsonElement json) {
		try {
			return ComponentSerialization.CODEC.parse(builtinOps(), json).result().orElse(null);
		} catch (Throwable e) {
			return null;
		}
	}

	/**
	 * Убрать из записи подсказки и клики, на любой глубине.
	 *
	 * @param all false — только те, которые не читаются; true — все
	 */
	private static boolean dropEvents(JsonElement node, boolean all) {
		boolean changed = false;
		if (node.isJsonArray()) {
			for (JsonElement child : node.getAsJsonArray()) changed |= dropEvents(child, all);
		} else if (node.isJsonObject()) {
			JsonObject o = node.getAsJsonObject();
			// Сначала вглубь: у подсказки внутри может быть свой текст со своими подсказками.
			for (String key : new ArrayList<>(o.keySet())) changed |= dropEvents(o.get(key), all);
			changed |= dropEvent(o, "hover_event", HoverEvent.CODEC, all);
			changed |= dropEvent(o, "click_event", ClickEvent.CODEC, all);
		}
		return changed;
	}

	private static boolean dropEvent(JsonObject o, String key, Codec<?> codec, boolean all) {
		JsonElement value = o.get(key);
		if (value == null) return false;
		if (!all) {
			try {
				if (codec.parse(builtinOps(), value).result().isPresent()) return false;
			} catch (Throwable ignored) {}
		}
		o.remove(key);
		return true;
	}

	/** Просто текст сообщения — на случай, если прочитать его как следует не вышло. */
	private static void plainText(JsonElement node, StringBuilder out) {
		if (node == null || node.isJsonNull()) return;
		if (node.isJsonPrimitive()) {
			out.append(node.getAsString());
		} else if (node.isJsonArray()) {
			for (JsonElement child : node.getAsJsonArray()) plainText(child, out);
		} else {
			JsonObject o = node.getAsJsonObject();
			if (o.has("text")) plainText(o.get("text"), out);
			else if (o.has("fallback")) plainText(o.get("fallback"), out);
			else if (o.has("translate")) plainText(o.get("translate"), out);
			if (o.has("extra")) plainText(o.get("extra"), out);
		}
	}
}
