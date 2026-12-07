package net.favouritefriends.punish;

import io.wispforest.owo.ui.base.BaseOwoScreen;
import io.wispforest.owo.ui.component.ButtonComponent;
import io.wispforest.owo.ui.component.LabelComponent;
import io.wispforest.owo.ui.component.TextBoxComponent;
import io.wispforest.owo.ui.component.UIComponents;
import io.wispforest.owo.ui.container.FlowLayout;
import io.wispforest.owo.ui.container.UIContainers;
import io.wispforest.owo.ui.core.Insets;
import io.wispforest.owo.ui.core.OwoUIAdapter;
import io.wispforest.owo.ui.core.Sizing;
import io.wispforest.owo.ui.core.Surface;
import io.wispforest.owo.ui.core.UIComponent;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Окно «История чата»: поиск по сохранённому чату (логам).
 *
 * Открыть: клавиша H (меняется в настройках управления) или команда /mbchat.
 *
 * Копирование: клик по строке (левой или правой кнопкой) кладёт её в буфер
 * обмена, кнопка «Копировать всё» — все показанные строки разом.
 *
 * В списке только текст: кнопок мода ([Пощадить], [Раненный]) здесь нет —
 * ни отдельной кнопкой у строки, ни подписью в самой строке.
 *
 * Справочник команд сервера — отдельно, по кнопке «Команды сервера»: в самой
 * истории его больше нет. Shift+клик по строке с командой подставляет её в чат.
 *
 * Внизу: сколько хранить логи (месяц, 3 месяца, год, всегда) и очистка.
 *
 * Окно не тормозит игру: файлы читает фоновый поток, причём с конца — свежие
 * строки находятся сразу; строки списка добавляются на экран одним разом.
 */
public class ChatLogScreen extends BaseOwoScreen<FlowLayout> {
	private final String initialQuery;
	/** true — показан справочник команд сервера, false — история чата. */
	private final boolean commands;
	private final String playerTarget;
	private final int resultLimit;
	private String query = "";
	private TextBoxComponent field;
	private FlowLayout list;
	private LabelComponent status;
	private LabelComponent dayLabel;
	private ButtonComponent clearButton;
	/** Выбранный день "ГГГГ-ММ-ДД" или "" — все дни. */
	private String day = "";
	private volatile List<String> dayList = new ArrayList<>();
	private boolean dirty = true;
	private long lastRefresh;
	/** Что сейчас показано в списке — для кнопки «Копировать всё». */
	private List<String> shown = new ArrayList<>();
	/** До какого момента кнопка очистки ждёт второго нажатия (0 — не ждёт). */
	private long confirmUntil;
	private volatile boolean cleared;

	// Поиск идёт в фоновом потоке, чтобы окно не замирало на больших логах.
	private static final ExecutorService SEARCH = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "mb-chatlog-search");
		t.setDaemon(true);
		t.setPriority(Thread.NORM_PRIORITY - 1);
		return t;
	});
	private final AtomicInteger searchGen = new AtomicInteger();
	private volatile Found pendingResult;
	private volatile boolean searching;

	/** Готовый результат поиска вместе со сводкой по логам. */
	private record Found(List<ChatLog.Entry> entries, String stats) {}

	public ChatLogScreen() {
		this("");
	}

	public ChatLogScreen(String query) {
		this(query, false);
	}

	public ChatLogScreen(String query, boolean commands) {
		super(Component.literal(commands ? "Команды сервера" : "История чата"));
		this.initialQuery = query == null ? "" : query;
		this.query = this.initialQuery;
		this.commands = commands;
		this.playerTarget = null;
		this.resultLimit = ChatLog.MAX_RESULTS;
	}

	/** Экран истории последних сообщений только указанного автора. */
	public ChatLogScreen(String playerTarget, int resultLimit) {
		super(Component.literal("История игрока: " + (playerTarget == null ? "" : playerTarget)));
		this.initialQuery = "";
		this.query = "";
		this.commands = false;
		this.playerTarget = playerTarget == null ? "" : playerTarget.trim();
		this.resultLimit = Math.max(1, Math.min(100, resultLimit));
	}

	@Override
	protected @NotNull OwoUIAdapter<FlowLayout> createAdapter() {
		return OwoUIAdapter.create(this, UIContainers::verticalFlow);
	}

	@Override
	protected void build(FlowLayout root) {
		root.surface(Surface.BLANK);
		root.padding(Insets.of(4));
		FlowLayout card = Ui.card(root, this.width, 980);
		card.gap(3);
		String title = commands ? "Команды сервера" : playerTarget == null ? "История чата" : "История игрока: " + playerTarget;
		card.child(Ui.titleBar(title, "H — закрыть   ·   Esc — назад"));

		var top = UIContainers.horizontalFlow(Sizing.fill(100), Sizing.content());
		top.gap(4);

		field = UIComponents.textBox(Sizing.fill(55));
		field.setMaxLength(120);
		field.text(query);
		field.onChanged().subscribe(s -> {
			query = s == null ? "" : s;
			dirty = true;
		});
		top.child(field);
		top.child(UIComponents.button(Component.literal("Искать"), b -> refreshNow()));
		// Справочник команд — отдельным окном, а не вперемешку с чатом.
		top.child(UIComponents.button(Component.literal(commands ? "← История чата" : "Команды сервера"), b -> {
			if (this.minecraft != null) this.minecraft.gui.setScreen(new ChatLogScreen(query, !commands));
		}));
		card.child(top);

		if (!commands) {
			var dayRow = UIContainers.horizontalFlow(Sizing.fill(100), Sizing.content());
			dayRow.gap(4);
			dayRow.child(UIComponents.label(Component.literal("День:")).shadow(true));
			dayRow.child(UIComponents.button(Component.literal("◀"), b -> shiftDay(1)));
			dayLabel = UIComponents.label(Component.literal("все дни")).shadow(true);
			dayRow.child(dayLabel);
			dayRow.child(UIComponents.button(Component.literal("▶"), b -> shiftDay(-1)));
			dayRow.child(UIComponents.button(Component.literal("Все дни"), b -> {
				day = "";
				updateDayLabel();
				dirty = true;
			}));
			card.child(dayRow);
		}

		LabelComponent hint = UIComponents.label(Component.literal(commands
				? "Клик по команде — скопировать.  Shift+клик — подставить в чат."
				: "Клик по строке — скопировать её.  Shift+клик — подставить команду из строки в чат.")
				.withStyle(ChatFormatting.GRAY)).shadow(true);
		// На всю ширину окна: длинный текст переносится на следующую строку, а не обрезается.
		hint.horizontalSizing(Sizing.fill(100));
		card.child(hint);

		status = UIComponents.label(Component.literal("")).shadow(true);
		status.horizontalSizing(Sizing.fill(100));
		card.child(status);

		list = UIContainers.verticalFlow(Sizing.fill(100), Sizing.content());
		list.gap(1);
		card.child(UIContainers.verticalScroll(Sizing.fill(100), Sizing.expand(100), list));

		var bottom = UIContainers.horizontalFlow(Sizing.fill(100), Sizing.content());
		bottom.gap(4);
		// На узком экране кнопки не помещаются в один ряд — «Папка» и «Закрыть» уходят во второй.
		var second = this.width < 470 && !commands ? UIContainers.horizontalFlow(Sizing.fill(100), Sizing.content()) : bottom;
		second.gap(4);
		bottom.child(UIComponents.button(Component.literal("Копировать всё"), b -> copyAll()));
		if (!commands) {
			ButtonComponent keep = UIComponents.button(Component.literal("Хранить: " + ChatLog.keepLabel(ChatLog.keepDays())), b -> {
				int next = ChatLog.nextKeepDays(ChatLog.keepDays());
				ChatLog.setKeepDays(next);
				PunishConfig cfg = PunishClient.CONFIG;
				if (cfg != null) {
					cfg.chatLogDays = next;
					cfg.save(PunishClient.configFile());
				}
				b.setMessage(Component.literal("Хранить: " + ChatLog.keepLabel(next)));
				say(next <= 0
						? "Логи хранятся всегда, сами не удаляются."
						: "Логи хранятся " + ChatLog.keepLabel(next) + ". Более старые удалятся при следующем запуске игры.", false);
			});
			// Ширина под самую длинную подпись: надпись на кнопке меняется, а кнопка не прыгает.
			keep.horizontalSizing(Sizing.fixed(114));
			bottom.child(keep);
			clearButton = UIComponents.button(Component.literal(clearLabel()), b -> onClear());
			clearButton.horizontalSizing(Sizing.fixed(98));
			bottom.child(clearButton);
			second.child(UIComponents.button(Component.literal("Папка"), b -> ChatLog.openFolder()));
		}
		second.child(UIComponents.button(Component.literal("Закрыть"), b -> this.onClose()));
		card.child(bottom);
		if (second != bottom) card.child(second);

		refreshNow();
	}

	@Override
	public void tick() {
		super.tick();
		applyPending();
		if (cleared) {
			cleared = false;
			say("Логи стёрты.", true);
			dirty = true;
		}
		if (confirmUntil != 0 && System.nanoTime() > confirmUntil) {
			confirmUntil = 0;
			if (clearButton != null) clearButton.setMessage(Component.literal(clearLabel()));
		}
		if (dirty && !searching && System.nanoTime() - lastRefresh > 300_000_000L) {
			dirty = false;
			refreshNow();
		}
	}

	private void refreshNow() {
		if (list == null) return;
		lastRefresh = System.nanoTime();
		final String q = query;
		final String onlyDay = day;
		final boolean cmds = commands;
		final int gen = searchGen.incrementAndGet();
		searching = true;
		// Свежие строки находятся сразу; поиск слова по всем дням может занять время.
		if (!cmds && q != null && !q.isBlank()) say("ищу…", false);
		SEARCH.execute(() -> {
			List<ChatLog.Entry> found;
			String stats = "";
			try {
				if (cmds) {
					found = ChatLog.searchCommands(q);
				} else {
					String selectedDay = onlyDay == null || onlyDay.isEmpty() ? null : onlyDay;
					found = playerTarget == null
							? ChatLog.search(q, selectedDay, resultLimit, () -> gen != searchGen.get())
							: ChatLog.searchPlayer(playerTarget, q, selectedDay, resultLimit, () -> gen != searchGen.get());
					// Сводка и список дней читают папку с диска — тоже здесь, а не в игровом потоке.
					stats = ChatLog.stats();
					dayList = ChatLog.days();
				}
			} catch (Throwable e) {
				found = List.of();
			}
			if (gen != searchGen.get()) return; // запрос устарел
			pendingResult = new Found(found, stats);
		});
	}

	/** Забрать готовый результат и нарисовать строки (в игровом потоке). */
	private void applyPending() {
		Found found = pendingResult;
		if (found == null || list == null) return;
		pendingResult = null;
		searching = false;
		List<ChatLog.Entry> entries = found.entries();
		if (status != null) {
			String head = commands ? "команд: " + entries.size() : found.stats();
			if (!commands && entries.size() >= resultLimit) {
				head += "   ·   показаны последние " + resultLimit + (playerTarget == null ? " — уточни запрос или выбери день" : " сообщений этого игрока");
			}
			status.text(Component.literal(head));
		}
		List<String> texts = new ArrayList<>(entries.size());
		List<UIComponent> rows = new ArrayList<>(entries.size() + 1);
		if (entries.isEmpty()) {
			rows.add(UIComponents.label(Component.literal("ничего не найдено")).shadow(true));
		}
		for (ChatLog.Entry e : entries) {
			texts.add(e.display());
			rows.add(row(e));
		}
		shown = texts;
		// Строки добавляются одним разом: если по одной, окно пересчитывается после каждой и тормозит.
		list.clearChildren();
		list.children(rows);
	}

	/** Одна строка списка: только текст, клик по нему копирует. Кнопок мода в логах нет. */
	private UIComponent row(ChatLog.Entry e) {
		final String text = e.display();
		LabelComponent label = UIComponents.label(Component.literal(text)).shadow(true);
		label.margins(Insets.of(1));
		label.mouseDown().subscribe((event, doubleClick) -> {
			boolean shift = false;
			try {
				shift = event.hasShiftDown();
			} catch (Throwable ignored) {}
			copyOrInsert(text, shift);
			return true;
		});
		// На всю ширину: длинная строка переносится, а не обрезается краем окна.
		label.horizontalSizing(Sizing.fill(100));
		return label;
	}

	/** Шаг по дням: +1 — старше, -1 — новее. Пусто = все дни. */
	private void shiftDay(int step) {
		List<String> days = dayList;
		if (days.isEmpty()) {
			day = "";
			updateDayLabel();
			return;
		}
		if (day == null || day.isEmpty()) {
			day = step > 0 ? days.get(0) : days.get(days.size() - 1);
		} else {
			int idx = days.indexOf(day);
			if (idx < 0) idx = 0;
			int next = idx + (step > 0 ? 1 : -1);
			if (next < 0 || next >= days.size()) {
				day = "";
			} else {
				day = days.get(next);
			}
		}
		updateDayLabel();
		dirty = true;
	}

	private void updateDayLabel() {
		if (dayLabel == null) return;
		String label = (day == null || day.isEmpty()) ? "все дни" : day;
		List<String> all = dayList;
		String pos = "";
		if (!all.isEmpty() && day != null && !day.isEmpty()) {
			int i = all.indexOf(day);
			if (i >= 0) pos = "  (" + (i + 1) + " из " + all.size() + ")";
		}
		dayLabel.text(Component.literal(label + pos));
		if (clearButton != null && confirmUntil == 0) clearButton.setMessage(Component.literal(clearLabel()));
	}

	// ------------------------------------------------------------------
	//  КОПИРОВАНИЕ
	// ------------------------------------------------------------------

	private void copyOrInsert(String text, boolean insert) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return;
		if (insert) {
			int slash = text.indexOf("/");
			int bang = text.indexOf("!");
			int start = slash < 0 ? bang : (bang < 0 ? slash : Math.min(slash, bang));
			if (start >= 0) {
				String command = text.substring(start).trim();
				int sp = command.indexOf(" - ");
				if (sp > 0) command = command.substring(0, sp).trim();
				mc.gui.setScreen(new ChatScreen(command, false));
				return;
			}
		}
		if (toClipboard(text)) {
			say("Скопировано: " + (text.length() > 70 ? text.substring(0, 70) + "…" : text), true);
		} else {
			say("Не удалось скопировать", false);
		}
	}

	private void copyAll() {
		List<String> lines = shown;
		if (lines.isEmpty()) {
			say("Копировать нечего", false);
			return;
		}
		if (toClipboard(String.join("\n", lines))) say("Скопировано строк: " + lines.size(), true);
		else say("Не удалось скопировать", false);
	}

	private static boolean toClipboard(String text) {
		try {
			Minecraft.getInstance().keyboardHandler.setClipboard(text);
			return true;
		} catch (Throwable e) {
			return false;
		}
	}

	/** Сообщение в строке состояния; ok — зелёное с галочкой. */
	private void say(String text, boolean ok) {
		if (status == null) return;
		status.text(ok
				? Component.literal("✔ " + text).withStyle(ChatFormatting.GREEN)
				: Component.literal(text).withStyle(ChatFormatting.YELLOW));
	}

	// ------------------------------------------------------------------
	//  ОЧИСТКА
	// ------------------------------------------------------------------

	private String clearLabel() {
		return day == null || day.isEmpty() ? "Стереть логи" : "Стереть день";
	}

	/** Первое нажатие спрашивает, второе (в течение 4 секунд) стирает. */
	private void onClear() {
		if (confirmUntil == 0 || System.nanoTime() > confirmUntil) {
			confirmUntil = System.nanoTime() + 4_000_000_000L;
			if (clearButton != null) clearButton.setMessage(Component.literal("Точно? Ещё раз"));
			say(day == null || day.isEmpty()
					? "Стереть ВСЕ логи? Нажми кнопку ещё раз. Сохранённый чат в игре это не трогает."
					: "Стереть логи за " + day + "? Нажми кнопку ещё раз.", false);
			return;
		}
		confirmUntil = 0;
		if (clearButton != null) clearButton.setMessage(Component.literal(clearLabel()));
		ChatLog.clear(day == null || day.isEmpty() ? null : day, () -> cleared = true);
		if (day != null && !day.isEmpty()) {
			day = "";
			updateDayLabel();
		}
		say("Стираю…", false);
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
