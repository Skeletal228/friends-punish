package net.favouritefriends.punish;

import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

/**
 * История чата на диск.
 *
 * Куда пишем: .minecraft/config/mb-chatlog/ГГГГ-ММ-ДД.log — отдельный файл на каждый день.
 * Формат строки: ЧЧ:ММ:СС [метка] текст
 *
 * Производительность:
 *  - в момент прихода сообщения игра ТОЛЬКО кладёт строку в очередь (никаких дисковых операций);
 *  - отдельный фоновый поток с низким приоритетом забирает пачку строк, пишет их одним
 *    BufferedWriter и сбрасывает на диск не чаще одного раза в секунду (или сразу, если
 *    в очереди накопилось 400 строк);
 *  - очередь ограничена 200 000 строк: если диск не успевает, старые строки заменяются
 *    счётчиком потерь, чтобы не съесть память и не заморозить игру.
 *
 * Сколько храним: keepDays дней (0 = не удалять никогда), старое удаляется при запуске.
 * Срок меняется в окне истории, там же логи можно очистить.
 *
 * Поиск читает файлы с конца: самые свежие строки находятся сразу, даже если
 * за день набралось несколько сотен тысяч сообщений.
 */
public final class ChatLog {
	/** Сколько дней держим историю по умолчанию. */
	public static final int DEFAULT_KEEP_DAYS = 31;
	/** Максимум результатов поиска. */
	public static final int MAX_RESULTS = 300;
	/** Сроки хранения, между которыми переключает кнопка в окне истории: месяц, три, год, без срока. */
	public static final int[] KEEP_CHOICES = {31, 93, 365, 0};

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");
	private static final DateTimeFormatter HMS = DateTimeFormatter.ofPattern("HH:mm:ss");

	/** Сколько строк максимум держим в очереди на запись. */
	private static final int MAX_QUEUE = 200_000;
	/** Сколько строк пишем за один проход, прежде чем снова проверить очередь. */
	private static final int BATCH = 400;
	/** Как часто максимум сбрасываем буфер на диск, нс (1 секунда). */
	private static final long FLUSH_EVERY_NS = 1_000_000_000L;
	/** Порог, после которого строка обрезается. */
	private static final int MAX_LINE = 500;

	private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "mb-chatlog");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		return t;
	});

	/** Очередь строк. Пишет только игровой поток, читает только поток логгера. */
	private static final ArrayDeque<String> queue = new ArrayDeque<>();
	private static final Object queueLock = new Object();
	private static final AtomicInteger queued = new AtomicInteger();
	private static final AtomicLong dropped = new AtomicLong();
	private static volatile boolean workerStarted = false;

	private static Path dir;
	private static LocalDate openDay;
	private static BufferedWriter writer;
	private static long bytesToday;
	private static long lastFlush = System.nanoTime();
	private static volatile int keepDays = DEFAULT_KEEP_DAYS;
	/** Просьба потоку записи стереть логи: "*" — все, "ГГГГ-ММ-ДД" — один день. */
	private static volatile String clearRequest;
	private static volatile Runnable clearDone;
	/** Лимит мегабайт на день, 0 = без лимита. */
	private static volatile int maxMbPerDay = 0;
	private static List<String> commandCache;

	private ChatLog() {}

	/** Одна найденная строка. */
	public static final class Entry {
		public final String day;
		public final String time;
		public final String text;
		public final boolean command;

		Entry(String day, String time, String text, boolean command) {
			this.day = day;
			this.time = time;
			this.text = text;
			this.command = command;
		}

		public String display() {
			if (command) return text;
			String d = day == null || day.length() < 10 ? day : day.substring(5);
			return "[" + d + " " + time + "] " + text;
		}
	}

	public static synchronized void init(int days) {
		init(days, 0);
	}

	public static synchronized void init(int days, int mbPerDay) {
		// 0 = хранить вечно, иначе от 1 дня до 10 лет
		keepDays = days <= 0 ? 0 : Math.max(1, Math.min(3650, days));
		maxMbPerDay = Math.max(0, Math.min(10_000, mbPerDay));
		if (dir == null) {
			try {
				Path base = FabricLoader.getInstance().getConfigDir().resolve("mb-chatlog");
				Files.createDirectories(base);
				dir = base;
			} catch (Throwable e) {
				dir = null;
				return;
			}
		}
		startWorker();
		IO.execute(ChatLog::prune);
	}

	public static boolean ready() {
		return dir != null;
	}

	public static Path folder() {
		return dir;
	}

	// ------------------------------------------------------------------
	//  ЗАПИСЬ
	// ------------------------------------------------------------------

	/** Записать строку чата. tag: "G" общий, "C" клан, "→" своё сообщение и т.п. */
	public static void log(String text, String tag) {
		if (dir == null || text == null) return;
		String clean;
		try {
			clean = clean(text);
		} catch (Throwable e) {
			return;
		}
		if (clean.isEmpty()) return;
		if (clean.length() > MAX_LINE) clean = clean.substring(0, MAX_LINE) + "…";
		String head = LocalTime.now().format(HMS) + " "
				+ (tag == null || tag.isEmpty() ? "" : "[" + tag + "] ");
		String line = head + clean;

		synchronized (queueLock) {
			if (queued.get() >= MAX_QUEUE) {
				String evicted = queue.pollFirst();
				if (evicted != null) queued.decrementAndGet();
				dropped.incrementAndGet();
			}
			queue.addLast(line);
			queued.incrementAndGet();
			queueLock.notifyAll();
		}
		// Всё. Никаких дисковых операций в игровом потоке.
	}

	private static void startWorker() {
		if (workerStarted) return;
		workerStarted = true;
		Thread t = new Thread(ChatLog::loop, "mb-chatlog-writer");
		t.setDaemon(true);
		t.setPriority(Thread.NORM_PRIORITY - 1);
		t.start();
	}

	/** Фоновый поток: ждёт строки, пишет пачками, редко сбрасывает на диск. */
	private static void loop() {
		List<String> batch = new ArrayList<>(BATCH);
		while (true) {
			try {
				String wipe = clearRequest;
				if (wipe != null) {
					clearRequest = null;
					doClear(wipe);
				}
				synchronized (queueLock) {
					if (queue.isEmpty() && clearRequest == null) {
						queueLock.wait(1000L);
					}
					while (!queue.isEmpty() && batch.size() < BATCH) {
						batch.add(queue.pollFirst());
					}
					if (!batch.isEmpty()) queued.addAndGet(-batch.size());
				}
				if (!batch.isEmpty()) {
					writeBatch(batch);
					batch.clear();
				}
				// сброс не чаще раза в секунду
				if (System.nanoTime() - lastFlush > FLUSH_EVERY_NS) flush();
			} catch (InterruptedException ie) {
				return;
			} catch (Throwable e) {
				// диск занят/файл удалили — закрываем и пробуем заново со следующей пачки
				safeClose();
				try { Thread.sleep(200L); } catch (InterruptedException ie) { return; }
			}
		}
	}

	private static void writeBatch(List<String> lines) {
		LocalDate today = LocalDate.now();
		ensureWriter(today);
		if (writer == null) return;
		try {
			for (String line : lines) {
				if (maxMbPerDay > 0 && bytesToday >= (long) maxMbPerDay * 1024L * 1024L) return;
				writer.write(line);
				writer.newLine();
				bytesToday += line.length() + 1L;
			}
			if (queued.get() >= BATCH || System.nanoTime() - lastFlush > FLUSH_EVERY_NS) flush();
		} catch (Throwable e) {
			safeClose();
		}
	}

	private static void ensureWriter(LocalDate today) {
		try {
			if (writer != null && today.equals(openDay)) return;
			safeClose();
			openDay = today;
			Path file = dir.resolve(today.format(DAY) + ".log");
			bytesToday = Files.exists(file) ? Files.size(file) : 0L;
			writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8,
					StandardOpenOption.CREATE, StandardOpenOption.APPEND);
			lastFlush = System.nanoTime();
		} catch (Throwable e) {
			safeClose();
		}
	}

	private static void flush() {
		try {
			if (writer != null) writer.flush();
		} catch (Throwable e) {
			safeClose();
		}
		lastFlush = System.nanoTime();
	}

	/** Дописать всё из очереди (вызывается при выходе из игры). */
	public static void shutdown() {
		try {
			List<String> rest = new ArrayList<>();
			synchronized (queueLock) {
				while (!queue.isEmpty()) rest.add(queue.pollFirst());
				queued.set(0);
			}
			if (!rest.isEmpty()) writeBatch(rest);
			flush();
			safeClose();
		} catch (Throwable ignored) {}
	}

	private static void safeClose() {
		try {
			if (writer != null) {
				writer.flush();
				writer.close();
			}
		} catch (Throwable ignored) {}
		writer = null;
		openDay = null;
	}

	// ------------------------------------------------------------------
	//  ХРАНЕНИЕ
	// ------------------------------------------------------------------

	/** Сколько дней сейчас хранятся логи (0 — без срока). */
	public static int keepDays() {
		return keepDays;
	}

	/** Подпись срока для кнопки в окне истории. */
	public static String keepLabel(int days) {
		if (days <= 0) return "всегда";
		if (days == 31) return "1 месяц";
		if (days == 93) return "3 месяца";
		if (days == 365) return "1 год";
		return days + " дн.";
	}

	/** Следующий срок по нажатию кнопки: месяц → 3 месяца → год → всегда → месяц. */
	public static int nextKeepDays(int days) {
		for (int i = 0; i < KEEP_CHOICES.length; i++) {
			if (KEEP_CHOICES[i] == days) return KEEP_CHOICES[(i + 1) % KEEP_CHOICES.length];
		}
		return KEEP_CHOICES[0];
	}

	/**
	 * Сменить срок хранения. Сразу ничего не удаляется: кнопка в окне истории
	 * перебирает сроки по кругу, и случайное нажатие не должно стоить старых логов.
	 * Лишние дни удаляются, как и раньше, при следующем запуске игры.
	 */
	public static synchronized void setKeepDays(int days) {
		keepDays = days <= 0 ? 0 : Math.max(1, Math.min(3650, days));
	}

	/**
	 * Стереть логи: все (day == null) или за один день ("ГГГГ-ММ-ДД").
	 * Делается в потоке записи, игра не ждёт; done вызывается, когда стёрто.
	 */
	public static void clear(String day, Runnable done) {
		if (dir == null) return;
		clearDone = done;
		clearRequest = day == null || day.isBlank() ? "*" : day.trim();
		synchronized (queueLock) {
			queueLock.notifyAll();
		}
	}

	/** Выполняется в потоке записи: только он держит открытым сегодняшний файл. */
	private static void doClear(String what) {
		try {
			boolean all = "*".equals(what);
			if (all) {
				// То, что ещё не записано, тоже стирается.
				synchronized (queueLock) {
					queue.clear();
					queued.set(0);
				}
			}
			safeClose();
			for (Path p : filesNewestFirst()) {
				String name = p.getFileName().toString();
				String day = name.substring(0, Math.max(0, name.length() - 4));
				if (!all && !day.equals(what)) continue;
				try {
					Files.deleteIfExists(p);
				} catch (Throwable busy) {
					// Удалить не дали — хотя бы опустошаем.
					try {
						Files.write(p, new byte[0]);
					} catch (Throwable ignored) {}
				}
			}
			bytesToday = 0L;
		} catch (Throwable ignored) {
		} finally {
			Runnable done = clearDone;
			clearDone = null;
			if (done != null) {
				try {
					done.run();
				} catch (Throwable ignored) {}
			}
		}
	}

	private static synchronized void prune() {
		try {
			if (dir == null || !Files.isDirectory(dir)) return;
			if (keepDays <= 0) return; // хранить вечно
			LocalDate cut = LocalDate.now().minusDays(keepDays - 1L);
			try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.log")) {
				for (Path p : ds) {
					String name = p.getFileName().toString();
					if (name.length() < 5) continue;
					String base = name.substring(0, name.length() - 4);
					try {
						LocalDate d = LocalDate.parse(base, DAY);
						if (d.isBefore(cut)) Files.deleteIfExists(p);
					} catch (Throwable ignored) {}
				}
			}
		} catch (Throwable ignored) {}
	}

	/** Доступные дни (ГГГГ-ММ-ДД), новые первыми. Для фильтра в окне истории. */
	public static List<String> days() {
		List<String> out = new ArrayList<>();
		for (Path p : filesNewestFirst()) {
			String name = p.getFileName().toString();
			out.add(name.substring(0, Math.max(0, name.length() - 4)));
		}
		return out;
	}

	/** Файлы от новых к старым. */
	private static List<Path> filesNewestFirst() {
		List<Path> files = new ArrayList<>();
		if (dir == null || !Files.isDirectory(dir)) return files;
		try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.log")) {
			for (Path p : ds) {
				String name = p.getFileName().toString();
				if (name.length() < 5) continue;
				try {
					LocalDate.parse(name.substring(0, name.length() - 4), DAY);
					files.add(p);
				} catch (Throwable ignored) {}
			}
		} catch (Throwable ignored) {}
		files.sort(Collections.reverseOrder());
		return files;
	}

	// ------------------------------------------------------------------
	//  ПОИСК
	// ------------------------------------------------------------------

	/**
	 * Поиск по истории чата. Пустой запрос = самые свежие строки.
	 * Результат — от новых к старым, не больше max строк.
	 *
	 * Файлы читаются с конца и по кускам, поэтому свежие строки находятся сразу
	 * и целый день в память не берётся. Звать из фонового потока.
	 *
	 * @param day       "ГГГГ-ММ-ДД" — только этот день; null или пусто — все дни
	 * @param cancelled поиск бросается, как только это вернёт true (запрос устарел)
	 */
	public static List<Entry> search(String query, String day, int max, BooleanSupplier cancelled) {
		List<Entry> out = new ArrayList<>();
		String[] tokens = tokens(query);
		String onlyDay = day == null ? "" : day.trim();
		int seen = 0;
		for (Path f : filesNewestFirst()) {
			if (out.size() >= max) break;
			String name = f.getFileName().toString();
			String fday = name.substring(0, Math.max(0, name.length() - 4));
			if (!onlyDay.isEmpty() && !onlyDay.equals(fday)) continue;
			try (TailReader reader = new TailReader(f)) {
				String line;
				while ((line = reader.next()) != null) {
					if ((++seen & 1023) == 0 && cancelled != null && cancelled.getAsBoolean()) return out;
					if (line.length() < 10) continue;
					if (!matches(line, tokens)) continue;
					// Подписи кнопок мода в начале строки (в старых записях) не показываем и по ним не ищем.
					String rest = line.substring(9);
					String text = LogLine.withoutButtons(rest);
					if (text.length() != rest.length() && !matches(line.substring(0, 9) + text, tokens)) continue;
					out.add(new Entry(fday, line.substring(0, 8), text, false));
					if (out.size() >= max) break;
				}
			} catch (Throwable e) {
				// Файл занят или испорчен — идём к следующему дню.
			}
		}
		return out;
	}

	/** Последние сообщения указанного автора; поиск выполняется по файлам с конца. */
	public static List<Entry> searchPlayer(String player, String query, String day, int max, BooleanSupplier cancelled) {
		List<Entry> out = new ArrayList<>();
		if (player == null || player.isBlank() || max <= 0) return out;
		String[] tokens = tokens(query);
		String onlyDay = day == null ? "" : day.trim();
		int seen = 0;
		for (Path f : filesNewestFirst()) {
			if (out.size() >= max) break;
			String name = f.getFileName().toString();
			String fday = name.substring(0, Math.max(0, name.length() - 4));
			if (!onlyDay.isEmpty() && !onlyDay.equals(fday)) continue;
			try (TailReader reader = new TailReader(f)) {
				String line;
				while ((line = reader.next()) != null) {
					if ((++seen & 1023) == 0 && cancelled != null && cancelled.getAsBoolean()) return out;
					if (line.length() < 10) continue;
					String rest = line.substring(9);
					String text = LogLine.withoutButtons(rest);
					if (!LogLine.isFromPlayer(text, player) || !matches(text, tokens)) continue;
					out.add(new Entry(fday, line.substring(0, 8), text, false));
					if (out.size() >= max) break;
				}
			} catch (Throwable ignored) {
				// Повреждённый или временно недоступный файл пропускаем.
			}
		}
		return out;
	}

	/** Поиск по справочнику команд сервера. Пустой запрос = весь справочник. */
	public static List<Entry> searchCommands(String query) {
		List<Entry> out = new ArrayList<>();
		String[] tokens = tokens(query);
		for (String line : commands()) {
			if (matches(line, tokens)) out.add(new Entry("команды", "", line, true));
		}
		return out;
	}

	private static String[] tokens(String query) {
		String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
		return q.isEmpty() ? new String[0] : q.split("\\s+");
	}

	private static boolean matches(String line, String[] tokens) {
		if (tokens.length == 0) return true;
		String low = line.toLowerCase(Locale.ROOT);
		for (String t : tokens) {
			if (!low.contains(t)) return false;
		}
		return true;
	}

	/**
	 * Читает файл с конца: отдаёт строки от последней к первой.
	 * За раз берёт кусок в 64 КБ, поэтому на файле любого размера не тратит память.
	 */
	private static final class TailReader implements AutoCloseable {
		private static final int CHUNK = 64 * 1024;
		/** Длиннее строк в логах не бывает (они обрезаются при записи); это защита от испорченного файла. */
		private static final int MAX_CARRY = 1024 * 1024;

		private final FileChannel channel;
		private long position;
		/** Начало строки, конец которой уже прочитан: оно лежит в куске левее. */
		private byte[] carry = new byte[0];
		private final ArrayDeque<String> ready = new ArrayDeque<>();

		TailReader(Path file) throws IOException {
			this.channel = FileChannel.open(file, StandardOpenOption.READ);
			this.position = channel.size();
		}

		/** Следующая непустая строка (от конца файла к началу) или null, если файл кончился. */
		String next() throws IOException {
			while (ready.isEmpty()) {
				if (position <= 0) {
					if (carry.length == 0) return null;
					String first = decode(carry, 0, carry.length);
					carry = new byte[0];
					return first.isEmpty() ? null : first;
				}
				int n = (int) Math.min(CHUNK, position);
				position -= n;
				byte[] data = new byte[n + carry.length];
				ByteBuffer buf = ByteBuffer.wrap(data, 0, n);
				long at = position;
				while (buf.hasRemaining()) {
					int got = channel.read(buf, at);
					if (got < 0) break;
					at += got;
				}
				System.arraycopy(carry, 0, data, n, carry.length);

				int end = data.length;
				int firstBreak = -1;
				for (int i = data.length - 1; i >= 0; i--) {
					if (data[i] != '\n') continue;
					if (i + 1 < end) {
						String line = decode(data, i + 1, end);
						if (!line.isEmpty()) ready.addLast(line); // пустые строки не нужны
					}
					end = i;
					firstBreak = i;
				}
				// Всё, что левее самого первого перевода строки, — хвост строки из куска левее.
				int left = firstBreak < 0 ? data.length : firstBreak;
				if (left > MAX_CARRY) left = 0; // строка без конца — файл испорчен, выбрасываем её
				carry = java.util.Arrays.copyOfRange(data, 0, left);
			}
			return ready.pollFirst();
		}

		private static String decode(byte[] data, int from, int to) {
			if (to > from && data[to - 1] == '\r') to--;
			return new String(data, from, to - from, StandardCharsets.UTF_8);
		}

		@Override
		public void close() throws IOException {
			channel.close();
		}
	}

	/** Справочник команд из ресурсов мода. */
	public static synchronized List<String> commands() {
		if (commandCache != null) return commandCache;
		List<String> out = new ArrayList<>();
		try (InputStream in = ChatLog.class.getResourceAsStream("/assets/friends_punish/commands.txt")) {
			if (in != null) {
				BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
				String line;
				while ((line = br.readLine()) != null) {
					line = line.trim();
					if (line.isEmpty() || line.startsWith("#")) continue;
					out.add(line);
				}
			}
		} catch (Throwable ignored) {}
		commandCache = out;
		return out;
	}

	public static String stats() {
		int count = 0;
		long size = 0;
		for (Path p : filesNewestFirst()) {
			count++;
			try {
				size += Files.size(p);
			} catch (Throwable ignored) {}
		}
		String human = size < 1024L * 1024L
				? String.format("%.0f КБ", size / 1024.0)
				: String.format("%.1f МБ", size / (1024.0 * 1024.0));
		String keep = keepDays <= 0 ? "хранятся всегда" : ("хранятся " + keepLabel(keepDays));
		long lost = dropped.get();
		return "Логи " + keep + ": дней " + count + ", занято " + human
				+ (lost > 0 ? ", пропущено при переполнении: " + lost : "");
	}

	/** Сколько строк ещё не записано на диск (для отладки настройки). */
	public static int pending() {
		return queued.get();
	}

	public static void openFolder() {
		if (dir == null) return;
		try {
			String os = System.getProperty("os.name", "").toLowerCase();
			if (os.contains("win")) new ProcessBuilder("explorer", dir.toAbsolutePath().toString()).start();
			else if (os.contains("mac")) new ProcessBuilder("open", dir.toAbsolutePath().toString()).start();
			else new ProcessBuilder("xdg-open", dir.toAbsolutePath().toString()).start();
		} catch (Throwable ignored) {}
	}

	private static String clean(String s) {
		if (s == null) return "";
		StringBuilder sb = new StringBuilder(s.length());
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c == '§') {
				i++;
				continue;
			}
			if (c < 0x20) {
				if (c == '\t') sb.append(' ');
				continue;
			}
			sb.append(c);
		}
		return sb.toString().replaceAll("\\s+", " ").trim();
	}
}
