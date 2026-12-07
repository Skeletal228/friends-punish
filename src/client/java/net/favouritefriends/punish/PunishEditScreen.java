package net.favouritefriends.punish;

import io.wispforest.owo.ui.base.BaseOwoScreen;
import io.wispforest.owo.ui.component.ButtonComponent;
import io.wispforest.owo.ui.component.ColorPickerComponent;
import io.wispforest.owo.ui.component.SmallCheckboxComponent;
import io.wispforest.owo.ui.component.TextBoxComponent;
import io.wispforest.owo.ui.component.UIComponents;
import io.wispforest.owo.ui.container.FlowLayout;
import io.wispforest.owo.ui.container.UIContainers;
import io.wispforest.owo.ui.core.Color;
import io.wispforest.owo.ui.core.Insets;
import io.wispforest.owo.ui.core.OwoUIAdapter;
import io.wispforest.owo.ui.core.Sizing;
import io.wispforest.owo.ui.core.Surface;
import io.wispforest.owo.ui.core.VerticalAlignment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class PunishEditScreen extends BaseOwoScreen<FlowLayout> {
	private final Screen parent;
	private int editorPage = -1;
	private int extraMode;
	private final List<RuleBoxes> boxes = new ArrayList<>();
	private final List<PairBoxes> pairs = new ArrayList<>();
	private final List<ReplyBoxes> replyBoxes = new ArrayList<>();
	private TextBoxComponent prefixPunishBox;
	private TextBoxComponent chatNickBox;
	private TextBoxComponent chatTimeBox;
	private TextBoxComponent prefixPardonBox;
	private TextBoxComponent prefixVictimBox;
	private TextBoxComponent prefixRealnameBox;
	private final List<TriggerWordBoxes> triggerEntryBoxes = new ArrayList<>();
	private int selectedTriggerColorIndex = -1;
	private String pendingTriggerColor;
	private TextBoxComponent cpUserBox, cpTimeBox, cpRadiusBox, cpActionBox, cpIncludeBox, cpExcludeBox, cpFilterBox, cpHashtagBox, cpCustomBox;
	/** Ширина карточки, посчитанная при сборке окна. */
	private int cardW = 720;
	/** Ширина боковой колонки. */
	private static final int SIDE_W = 232;

	private static class RuleBoxes {
		int index;
		TextBoxComponent id;
		TextBoxComponent description;
		final List<TextBoxComponent> labels = new ArrayList<>();
		final List<TextBoxComponent> commands = new ArrayList<>();
	}

	private static class PairBoxes {
		int index;
		TextBoxComponent label;
		TextBoxComponent command;
	}

	private static class ReplyBoxes {
		int index;
		TextBoxComponent label;
		TextBoxComponent text;
	}

	private static class TriggerWordBoxes {
		int index;
		TextBoxComponent word;
	}

	public PunishEditScreen(Screen parent) {
		this(parent, -1, 0);
	}

	public PunishEditScreen(Screen parent, int page) {
		this(parent, page, 0);
	}

	public PunishEditScreen(Screen parent, int page, int mode) {
		this(parent, page, mode, -1);
	}

	private PunishEditScreen(Screen parent, int page, int mode, int selectedColorIndex) {
		super(Component.literal("Редактор"));
		this.parent = parent;
		this.editorPage = page;
		this.extraMode = mode;
		this.selectedTriggerColorIndex = selectedColorIndex;
	}

	private PunishConfig cfg() {
		return PunishClient.CONFIG;
	}

	@Override
	protected @NotNull OwoUIAdapter<FlowLayout> createAdapter() {
		return OwoUIAdapter.create(this, UIContainers::verticalFlow);
	}

	@Override
	protected void build(FlowLayout root) {
		// Как было раньше: обычный затемнённый мир, без серой заливки на весь экран.
		root.surface(Surface.BLANK);
		root.padding(Insets.of(4));
		PunishConfig c = cfg();
		if (c == null) return;
		boxes.clear();
		pairs.clear();
		replyBoxes.clear();
		triggerEntryBoxes.clear();
		if (c.rules == null) c.rules = new ArrayList<>();
		if (c.quick == null) c.quick = new ArrayList<>();
		if (c.extras == null) c.extras = new ArrayList<>();

		this.cardW = Math.max(320, Math.min(this.width - 20, 1000));
		FlowLayout card = Ui.card(root, this.width, 1000);
		card.gap(4);
		card.child(Ui.titleBar("Редактор правил", "N — закрыть   ·   P — наказания"));
		card.child(tabRows(c));

		var body = UIContainers.horizontalFlow(Sizing.fill(100), Sizing.expand(100));
		body.gap(6);

		// Левая часть — прокрутка во всю оставшуюся ширину, правая — фиксированная колонка.
		if (extraMode == 3) {
			body.child(UIContainers.verticalScroll(Sizing.expand(100), Sizing.fill(100), suspectPanel(c)));
		} else if (extraMode == 4) {
			body.child(UIContainers.verticalScroll(Sizing.expand(100), Sizing.fill(100), quickReplyList()));
		} else if (extraMode == 5) {
			body.child(UIContainers.verticalScroll(Sizing.expand(100), Sizing.fill(100), coreProtectPanel()));
		} else if (extraMode == 6) {
			body.child(UIContainers.verticalScroll(Sizing.expand(100), Sizing.fill(100), triggerWordsPanel()));
		} else if (extraMode == 1 || extraMode == 2) {
			body.child(UIContainers.verticalScroll(Sizing.expand(100), Sizing.fill(100), pairList(c)));
		} else {
			var rulesCol = UIContainers.verticalFlow(Sizing.content(), Sizing.content());
			rulesCol.gap(6);
			List<Integer> idxs = ruleIndexes(c);
			int per = Math.max(1, c.rulesPerPage <= 0 ? 6 : c.rulesPerPage);
			int maxPage = Math.max(0, (Math.max(1, idxs.size()) - 1) / per);
			if (editorPage < 0) editorPage = Math.max(0, c.overlayPage);
			if (editorPage > maxPage) editorPage = maxPage;
			c.overlayPage = editorPage;
			int start = editorPage * per;
			int end = Math.min(idxs.size(), start + per);
			for (int k = start; k < end; k++) {
				int i = idxs.get(k);
				PunishRule r = c.rules.get(i);
				if (r.actions == null) r.actions = new ArrayList<>();
				rulesCol.child(ruleBlock(i, r));
			}
			body.child(UIContainers.verticalScroll(Sizing.expand(100), Sizing.fill(100), rulesCol));
		}
		body.child(UIContainers.verticalScroll(Sizing.fixed(SIDE_W), Sizing.fill(100), sidebar(c)));
		card.child(body);
	}

	/** Вкладки в два ряда — чтобы даже на узком окне ничего не срезалось справа. */
	private FlowLayout tabRows(PunishConfig c) {
		var wrap = UIContainers.verticalFlow(Sizing.fill(100), Sizing.content());
		wrap.gap(3);

		var r1 = UIContainers.horizontalFlow(Sizing.fill(100), Sizing.content());
		r1.gap(4);
		r1.child(UIComponents.button(Component.literal("Сохранить"), b -> {
			flush();
			removeEmptyRules();
			c.save(PunishClient.configFile());
			reload();
		}));
		if (extraMode <= 4) r1.child(UIComponents.button(Component.literal("Добавить"), b -> onAdd()));
		wrap.child(r1);

		var r2 = UIContainers.horizontalFlow(Sizing.fill(100), Sizing.content());
		r2.gap(4);
		r2.child(tabBtn("Верх", extraMode == 1, 1));
		r2.child(tabBtn("Действия", extraMode == 2, 2));
		r2.child(tabBtn("Правила", extraMode == 0, 0));
		r2.child(tabBtn("Подозрения", extraMode == 3, 3));
		r2.child(tabBtn("Быстрые ответы", extraMode == 4, 4));
		r2.child(tabBtn("Звуковые триггеры", extraMode == 6, 6));
		wrap.child(r2);
		return wrap;
	}

	private ButtonComponent tabBtn(String text, boolean active, int mode) {
		ButtonComponent b = UIComponents.button(Component.literal(active ? "[" + text + "]" : text), x -> {
			flush();
			extraMode = mode;
			reload();
		});
		b.horizontalSizing(Sizing.fixed(mode == 4 ? 132 : mode == 5 ? 102 : mode == 6 ? 126 : 96));
		b.active = !active;
		return b;
	}

	private FlowLayout ruleBlock(int index, PunishRule r) {
		int mainW = Math.max(300, cardW - SIDE_W - 64);
		int idW = 140;
		int labW = 118;
		int plusW = 20;
		int cmdW = Math.max(140, mainW - idW - labW - plusW - 16);
		int descW = idW + 4 + labW + 2 + cmdW;

		RuleBoxes rb = new RuleBoxes();
		rb.index = index;
		var block = UIContainers.verticalFlow(Sizing.content(), Sizing.content());
		block.gap(2);
		var row = UIContainers.horizontalFlow(Sizing.content(), Sizing.content());
		row.gap(4);
		row.verticalAlignment(VerticalAlignment.CENTER);

		// Явные стрелки перемещения правила вверх/вниз, как в старом редакторе.
		List<Integer> orderedRuleIndexes = ruleIndexes(cfg());
		int orderPosition = orderedRuleIndexes.indexOf(index);
		var move = UIContainers.verticalFlow(Sizing.fixed(20), Sizing.content());
		move.gap(1);
		ButtonComponent up = tinyBtn("↑", b -> moveRule(index, -1));
		up.active = orderPosition > 0;
		ButtonComponent down = tinyBtn("↓", b -> moveRule(index, 1));
		down.active = orderPosition >= 0 && orderPosition < orderedRuleIndexes.size() - 1;
		move.child(up);
		move.child(down);
		row.child(move);

		rb.id = box(Sizing.fixed(idW), 24, nz(r.id));
		row.child(rb.id);
		var acts = UIContainers.verticalFlow(Sizing.content(), Sizing.content());
		acts.gap(1);
		for (PunishAction a : r.actions) {
			var ar = UIContainers.horizontalFlow(Sizing.content(), Sizing.content());
			ar.gap(2);
			ar.verticalAlignment(VerticalAlignment.CENTER);
			var lab = box(Sizing.fixed(labW), 48, a == null ? "" : nz(a.label));
			var cmd = box(Sizing.fixed(cmdW), 300, a == null ? "" : nz(a.command));
			rb.labels.add(lab);
			rb.commands.add(cmd);
			ar.child(lab);
			ar.child(cmd);
			acts.child(ar);
		}
		row.child(acts);
		final int idx = index;
		ButtonComponent plus = tinyBtn("+", b -> addAction(idx));
		row.child(plus);
		block.child(row);
		rb.description = box(Sizing.fixed(descW), 400, nz(r.description));
		block.child(rb.description);
		this.boxes.add(rb);
		return block;
	}

	/** Вкладка "Подозрения": детектор мата и галочки правил для кнопок [4.x] после сообщений. */
	private FlowLayout suspectPanel(PunishConfig c) {
		var col = UIContainers.verticalFlow(Sizing.content(), Sizing.content());
		col.gap(5);
		col.child(UIComponents.label(Component.literal("Подозрения — кнопки [4.x] после сообщений игроков")).shadow(true));
		col.child(check(c.suspectButtons, "Включить кнопки подозрений в чате", v -> c.suspectButtons = v));
		col.child(check(c.alertSound, "Звук, когда мод нашёл нарушение", v -> c.alertSound = v));
		col.child(check(c.alertFlash, "Красная подсветка нарушения в чате", v -> c.alertFlash = v));
		col.child(UIComponents.label(Component.literal("Быстрая очистка сундуков: при открытом сундуке нажми C — всё уедет в инвентарь. С Shift — наоборот.")).shadow(true));
		col.child(UIComponents.label(Component.literal("— Утилиты —")).shadow(true));
		col.child(check(c.hudCoords, "Координаты XYZ в HUD", v -> c.hudCoords = v));
		col.child(check(c.watchEnabled, "Следить за никами из списка", v -> c.watchEnabled = v));
		col.child(check(c.watchChat, "Сигнал, когда наблюдаемый ник пишет в чат", v -> c.watchChat = v));
		col.child(UIComponents.label(Component.literal("Список ников — watchList в config/friends_punish.json. Пример: [\"Nick1\", \"Nick2\"]")).shadow(true));
		col.child(UIComponents.label(Component.literal("Мод замечает только злоупотребление матом и ставит после сообщения кнопку [4.6].")).shadow(true));
		col.child(UIComponents.label(Component.literal("Клик по кнопке открывает отдельную панель этого правила. Здесь можно менять и сами правила галочками ниже.")).shadow(true));
		col.child(UIComponents.label(Component.literal("Подозрения по правилам (клик вкл/выкл):")).shadow(true));
		if (c.rules != null) {
			var row = UIContainers.horizontalFlow(Sizing.content(), Sizing.content());
			row.gap(3);
			int inRow = 0;
			for (PunishRule r : c.rules) {
				if (r == null || r.id == null || c.isActionsRule(r)) continue;
				final String rid = r.id.replace("[", "").replace("]", "").trim();
				if (rid.isEmpty()) continue;
				boolean on = c.suspectEnabled(rid);
				ButtonComponent tb = UIComponents.button(Component.literal(rid + (on ? " ✓" : " ✗")), b -> {
					flush();
					cfg().toggleSuspect(rid);
					cfg().save(PunishClient.configFile());
					reload();
				});
				tb.horizontalSizing(Sizing.fixed(86));
				tb.verticalSizing(Sizing.fixed(18));
				row.child(tb);
				inRow++;
				if (inRow >= 6) { col.child(row); row = UIContainers.horizontalFlow(Sizing.content(), Sizing.content()); row.gap(3); inRow = 0; }
			}
			if (inRow > 0) col.child(row);
		}
		col.child(UIComponents.label(Component.literal("Текст кнопки задаётся в конфиге: suspectButton, например &e&l[%rule%]")).shadow(true));
		return col;
	}

	private FlowLayout pairList(PunishConfig c) {
		var col = UIContainers.verticalFlow(Sizing.content(), Sizing.content());
		col.gap(4);
		col.child(UIComponents.label(Component.literal(extraMode == 1
				? "Верхние кнопки P (homes, doninfo, jail free…)"
				: "Действия — кнопки справа на P")).shadow(true));
		List<PunishAction> list = extraMode == 1 ? c.quick : c.extras;
		if (list == null) list = new ArrayList<>();
		int mainW = Math.max(300, cardW - SIDE_W - 40);
		int labW = 140;
		int cmdW = Math.max(160, mainW - labW - 64);
		for (int i = 0; i < list.size(); i++) {
			PunishAction a = list.get(i);
			PairBoxes pb = new PairBoxes();
			pb.index = i;
			var row = UIContainers.horizontalFlow(Sizing.content(), Sizing.content());
			row.gap(4);
			row.verticalAlignment(VerticalAlignment.CENTER);
			var move = UIContainers.verticalFlow(Sizing.fixed(20), Sizing.content());
			move.gap(1);
			final int idx = i;
			ButtonComponent up = tinyBtn("↑", b -> movePair(idx, -1));
			up.active = idx > 0;
			ButtonComponent down = tinyBtn("↓", b -> movePair(idx, 1));
			down.active = idx < list.size() - 1;
			move.child(up);
			move.child(down);
			row.child(move);
			pb.label = box(Sizing.fixed(labW), 48, a == null ? "" : nz(a.label));
			pb.command = box(Sizing.fixed(cmdW), 300, a == null ? "" : nz(a.command));
			pairs.add(pb);
			row.child(pb.label);
			row.child(pb.command);
			row.child(tinyBtn("x", b -> {
				flush();
				List<PunishAction> cur = extraMode == 1 ? cfg().quick : cfg().extras;
				if (cur != null && idx >= 0 && idx < cur.size()) cur.remove(idx);
				cfg().save(PunishClient.configFile());
				reload();
			}));
			col.child(row);
		}
		return col;
	}

	private void movePair(int index, int direction) {
		flush();
		PunishConfig c = cfg();
		if (c == null) return;
		List<PunishAction> list = extraMode == 1 ? c.quick : c.extras;
		int to = index + Integer.signum(direction);
		if (list == null || index < 0 || to < 0 || index >= list.size() || to >= list.size()) return;
		PunishAction item = list.get(index);
		list.set(index, list.get(to));
		list.set(to, item);
		c.save(PunishClient.configFile());
		reload();
	}


	/** Редактор быстрых ответов: подпись кнопки и текст, который вставляется в чат. */
	private FlowLayout quickReplyList() {
		var col = UIContainers.verticalFlow(Sizing.content(), Sizing.content());
		col.gap(5);
		col.child(UIComponents.label(Component.literal("Быстрые ответы — подпись кнопки и готовый текст для чата")).shadow(true));
		String raw = readQuickReplies();
		int mainW = Math.max(300, cardW - SIDE_W - 40);
		int labelW = 150;
		int textW = Math.max(140, mainW - labelW - 40);
		int replyIndex = 0;
		for (String line : raw.split("\\R", -1)) {
			int sep = line.indexOf('|');
			if (sep < 0) continue;
			ReplyBoxes rb = new ReplyBoxes();
			rb.index = replyIndex;
			rb.label = box(Sizing.fixed(labelW), 48, line.substring(0, sep));
			rb.text = box(Sizing.fixed(textW), 500, line.substring(sep + 1));
			replyBoxes.add(rb);
			var row = UIContainers.horizontalFlow(Sizing.content(), Sizing.content());
			row.gap(4);
			row.verticalAlignment(VerticalAlignment.CENTER);
			var move = UIContainers.verticalFlow(Sizing.fixed(20), Sizing.content());
			move.gap(1);
			final int idx = replyIndex;
			ButtonComponent up = tinyBtn("↑", b -> moveQuickReply(idx, -1));
			up.active = idx > 0;
			ButtonComponent down = tinyBtn("↓", b -> moveQuickReply(idx, 1));
			move.child(up);
			move.child(down);
			row.child(move);
			row.child(rb.label);
			row.child(rb.text);
			replyIndex++;
			row.child(tinyBtn("x", b -> {
				flush();
				removeQuickReply(idx);
				reload();
			}));
			col.child(row);
		}
		if (replyBoxes.isEmpty()) {
			col.child(UIComponents.label(Component.literal("Пока нет ответов. Нажми «Добавить» сверху.")).shadow(true));
		}
		col.child(UIComponents.label(Component.literal("Лимит отображения в меню наказаний — 8 кнопок. Пустые строки сохраняться не будут.")).shadow(true));
		return col;
	}


	private void removeQuickReply(int index) {
		String[] lines = readQuickReplies().split("\\R", -1);
		List<String> next = new ArrayList<>();
		int current = 0;
		for (String line : lines) {
			if (line.indexOf('|') < 0) continue;
			if (current++ != index) next.add(line);
		}
		writeQuickReplies(String.join("\n", next));
	}

	private void moveQuickReply(int index, int direction) {
		flush();
		List<String> entries = new ArrayList<>();
		for (String line : readQuickReplies().split("\\R")) {
			if (line.indexOf('|') > 0) entries.add(line.trim());
		}
		int to = index + Integer.signum(direction);
		if (index < 0 || to < 0 || index >= entries.size() || to >= entries.size()) return;
		String item = entries.get(index);
		entries.set(index, entries.get(to));
		entries.set(to, item);
		writeQuickReplies(String.join("\n", entries));
		if (PunishClient.OWO_CONFIG != null) PunishClient.OWO_CONFIG.save();
		reload();
	}

	private String readQuickReplies() {
		try {
			return PunishClient.OWO_CONFIG == null ? "" : nz(PunishClient.OWO_CONFIG.quickReplies());
		} catch (Throwable ignored) { return ""; }
	}

	private void writeQuickReplies(String value) {
		try {
			if (PunishClient.OWO_CONFIG == null) return;
			// Generated owo-config wrapper exposes a property setter; reflection keeps
			// this editor compatible with the generated wrapper without hard-coding internals.
			try {
				java.lang.reflect.Method setter = PunishClient.OWO_CONFIG.getClass().getMethod("quickReplies", String.class);
				setter.invoke(PunishClient.OWO_CONFIG, value);
			} catch (NoSuchMethodException missingSetter) {
				Class<?> wrapper = Class.forName("io.wispforest.owo.config.ConfigWrapper");
				java.lang.reflect.Field instance = wrapper.getDeclaredField("instance");
				instance.setAccessible(true);
				Object model = instance.get(PunishClient.OWO_CONFIG);
				java.lang.reflect.Field field = model.getClass().getField("quickReplies");
				field.set(model, value);
			}
			PunishClient.OWO_CONFIG.save();
		} catch (Throwable error) {
			try {
				Minecraft mc = Minecraft.getInstance();
				if (mc != null && mc.player != null) mc.player.sendSystemMessage(Component.literal("Не удалось сохранить быстрые ответы: " + error.getClass().getSimpleName()));
			} catch (Throwable ignored) {}
		}
	}

	/** Настройка отдельных слов/фраз, цветов и громкости колокольчика. */
	private FlowLayout triggerWordsPanel() {
		var col = UIContainers.verticalFlow(Sizing.content(), Sizing.content());
		col.gap(6);
		col.child(UIComponents.label(Component.literal("Звуковые триггеры чата")).shadow(true));
		col.child(UIComponents.label(Component.literal("Каждое слово или фраза задаётся отдельной строкой. Для каждого триггера можно выбрать свой цвет.")).shadow(true));
		boolean enabled = true;
		int volume = 100;
		try {
			if (PunishClient.OWO_CONFIG != null) {
				enabled = PunishClient.OWO_CONFIG.triggerWordsEnabled();
				volume = Math.max(0, Math.min(100, PunishClient.OWO_CONFIG.triggerSoundVolume()));
			}
		} catch (Throwable ignored) {}
		SmallCheckboxComponent toggle = UIComponents.smallCheckbox(Component.literal("Включить звуковые триггеры"));
		toggle.checked(enabled);
		toggle.onChanged().subscribe(v -> {
			try { if (PunishClient.OWO_CONFIG != null) { PunishClient.OWO_CONFIG.triggerWordsEnabled(v); PunishClient.OWO_CONFIG.save(); } }
			catch (Throwable ignored) {}
		});
		col.child(toggle);

		List<TriggerWordHighlighter.Entry> entries = TriggerWordHighlighter.loadEntries();
		if (selectedTriggerColorIndex >= entries.size()) selectedTriggerColorIndex = -1;
		col.child(UIComponents.label(Component.literal("Слова и фразы:")).shadow(true));
		var addRow = UIContainers.horizontalFlow(Sizing.content(), Sizing.content());
		addRow.verticalAlignment(VerticalAlignment.CENTER);
		addRow.child(UIComponents.button(Component.literal("+ Добавить слово"), b -> {
			flushTriggerEntries();
			List<TriggerWordHighlighter.Entry> next = TriggerWordHighlighter.loadEntries();
			next.add(new TriggerWordHighlighter.Entry("", "#FFFF55"));
			TriggerWordHighlighter.saveEntries(next);
			selectedTriggerColorIndex = next.size() - 1;
			reload();
		}));
		col.child(addRow);

		int wordWidth = Math.max(180, cardW - SIDE_W - 170);
		for (int i = 0; i < entries.size(); i++) {
			final int index = i;
			TriggerWordHighlighter.Entry entry = entries.get(i);
			TriggerWordBoxes tb = new TriggerWordBoxes();
			tb.index = index;
			var row = UIContainers.horizontalFlow(Sizing.content(), Sizing.content());
			row.gap(4);
			row.verticalAlignment(VerticalAlignment.CENTER);
			tb.word = box(Sizing.fixed(wordWidth), 180, entry.word());
			row.child(tb.word);
			row.child(UIComponents.button(Component.literal("Цвет " + entry.color()), b -> {
				flushTriggerEntries();
				selectedTriggerColorIndex = selectedTriggerColorIndex == index ? -1 : index;
				reload();
			}));
			row.child(tinyBtn("X", b -> {
				flushTriggerEntries();
				List<TriggerWordHighlighter.Entry> next = TriggerWordHighlighter.loadEntries();
				if (index >= 0 && index < next.size()) next.remove(index);
				TriggerWordHighlighter.saveEntries(next);
				if (selectedTriggerColorIndex == index) selectedTriggerColorIndex = -1;
				else if (selectedTriggerColorIndex > index) selectedTriggerColorIndex--;
				reload();
			}));
			triggerEntryBoxes.add(tb);
			col.child(row);
		}

		if (selectedTriggerColorIndex >= 0 && selectedTriggerColorIndex < entries.size()) {
			TriggerWordHighlighter.Entry selected = entries.get(selectedTriggerColorIndex);
			col.child(UIComponents.label(Component.literal("Цвет для: " + selected.word())).shadow(true));
			ColorPickerComponent picker = new ColorPickerComponent();
			picker.horizontalSizing(Sizing.fixed(260));
			picker.verticalSizing(Sizing.fixed(190));
			picker.selectedColor(Color.ofRgb(TriggerWordHighlighter.rgb(selected.color())));
			picker.onChanged().subscribe(color -> {
				pendingTriggerColor = String.format(java.util.Locale.ROOT, "#%06X", color.rgb() & 0xFFFFFF);
			});
			col.child(picker);
			col.child(UIComponents.button(Component.literal("Сохранить цвет"), b -> {
				flushTriggerEntries();
				pendingTriggerColor = null;
				reload();
			}));
		}

		var volumeRow = UIContainers.horizontalFlow(Sizing.content(), Sizing.content());
		volumeRow.gap(4);
		volumeRow.verticalAlignment(VerticalAlignment.CENTER);
		volumeRow.child(UIComponents.label(Component.literal("Громкость колокольчика: " + volume + "%")).shadow(true));
		ButtonComponent minus = tinyBtn("-", b -> changeTriggerVolume(-5));
		ButtonComponent plus = tinyBtn("+", b -> changeTriggerVolume(5));
		minus.active = volume > 0;
		plus.active = volume < 100;
		volumeRow.child(minus);
		volumeRow.child(plus);
		col.child(volumeRow);
		col.child(UIComponents.label(Component.literal("0% — без звука; 100% — максимальная громкость. Цвет и настройки каждого слова сохраняются отдельно.")).shadow(true));
		return col;
	}

	private List<TriggerWordHighlighter.Entry> triggerEntryValues() {
		List<TriggerWordHighlighter.Entry> result = new ArrayList<>();
		List<TriggerWordHighlighter.Entry> stored = TriggerWordHighlighter.loadEntries();
		for (TriggerWordBoxes box : triggerEntryBoxes) {
			String word = box.word == null || box.word.getValue() == null ? "" : box.word.getValue().trim();
			String color = box.index >= 0 && box.index < stored.size() ? stored.get(box.index).color() : "#FFFF55";
			if (box.index == selectedTriggerColorIndex && pendingTriggerColor != null) color = pendingTriggerColor;
			result.add(new TriggerWordHighlighter.Entry(word, color));
		}
		return result;
	}

	private void flushTriggerEntries() {
		if (extraMode == 6 && PunishClient.OWO_CONFIG != null) {
			try {
				TriggerWordHighlighter.saveEntries(triggerEntryValues());
				pendingTriggerColor = null;
			} catch (Throwable error) { System.err.println("[FriendsPunish] Не удалось сохранить звуковые триггеры: " + error.getMessage()); }
		}
	}

	private void changeTriggerVolume(int delta) {
		flush();
		try {
			if (PunishClient.OWO_CONFIG == null) return;
			int value = Math.max(0, Math.min(100, PunishClient.OWO_CONFIG.triggerSoundVolume() + delta));
			PunishClient.OWO_CONFIG.triggerSoundVolume(value);
			PunishClient.OWO_CONFIG.save();
		} catch (Throwable error) {
			System.err.println("[FriendsPunish] Не удалось сохранить громкость триггера: " + error.getMessage());
		}
		reload();
	}

	/** Командная панель CoreProtect. Команды вставляются в чат для проверки перед отправкой. */
	private FlowLayout coreProtectPanel() {
		var col = UIContainers.verticalFlow(Sizing.content(), Sizing.content());
		col.gap(5);
		col.child(UIComponents.label(Component.literal("CoreProtect — команды и поиск по журналу мира")).shadow(true));
		col.child(UIComponents.label(Component.literal("Команды вставляются в чат, но не отправляются автоматически. Проверь параметры и нажми Enter. Доступность зависит от версии плагина и прав на сервере.")).shadow(true));
		int w = Math.max(260, cardW - SIDE_W - 42);
		cpUserBox = cpField(col, "Пользователь (u:)", "");
		cpTimeBox = cpField(col, "Период (t:, например 1h или 2d5h)", "1h");
		cpRadiusBox = cpField(col, "Радиус или мир (r:, например 20 или #global; пусто = весь мир для lookup)", "");
		cpActionBox = cpField(col, "Тип действия (a:, например -block, chat, container)", "");
		cpIncludeBox = cpField(col, "Включить блоки/предметы/сущности (i:)", "");
		cpExcludeBox = cpField(col, "Исключить (e:)", "");
		cpFilterBox = cpField(col, "Фильтр текста для чата/команд/табличек (f:)", "");
		cpHashtagBox = cpField(col, "Доп. режим (#preview, #count, #summary, #verbose, #silent)", "");

		var queries = UIContainers.horizontalFlow(Sizing.content(), Sizing.content());
		queries.gap(4);
		queries.child(coButton("Поиск (lookup)", "lookup", false));
		queries.child(coButton("Откат — предпросмотр", "rollback", true));
		queries.child(coButton("Восстановление — предпросмотр", "restore", true));
		col.child(queries);

		var tools = UIContainers.horizontalFlow(Sizing.content(), Sizing.content());
		tools.gap(4);
		tools.child(coQuickButton("Справка", "/co help"));
		tools.child(coQuickButton("Инспектор", "/co inspect"));
		tools.child(coQuickButton("Рядом (near)", "/co near"));
		tools.child(coQuickButton("Статус", "/co status"));
		tools.child(coQuickButton("Отменить последнее (undo)", "/co undo"));
		tools.child(coQuickButton("Инспектор (i)", "/co i"));
		col.child(tools);

		var aliases = UIContainers.horizontalFlow(Sizing.content(), Sizing.content());
		aliases.gap(4);
		aliases.child(coQuickButton("Lookup (l)", "/co l"));
		aliases.child(coQuickButton("Rollback (rb)", "/co rb"));
		aliases.child(coQuickButton("Restore (rs)", "/co rs"));
		col.child(aliases);

		col.child(UIComponents.label(Component.literal("Администрирование")).shadow(true));
		var admin = UIContainers.horizontalFlow(Sizing.content(), Sizing.content());
		admin.gap(4);
		admin.child(coQuickButton("Очистка старых данных (purge)", "/co purge t:30d"));
		admin.child(coQuickButton("Перезагрузить конфиг", "/co reload"));
		admin.child(coQuickButton("Consumer (консоль)", "/co consumer"));
		admin.child(coQuickButton("Миграция БД (консоль)", "/co migrate-db"));
		col.child(admin);
		col.child(UIComponents.label(Component.literal("Внимание: purge безвозвратно удаляет старые записи; кнопка только вставляет команду — перед Enter проверь период и параметры. consumer и migrate-db являются консольными командами. Для lookup пустой радиус означает глобальный поиск; rollback без r: использует радиус 10.")).shadow(true));

		col.child(UIComponents.label(Component.literal("Произвольная команда CoreProtect (без начального / можно):")).shadow(true));
		cpCustomBox = box(Sizing.fixed(w), 300, "co lookup ");
		col.child(cpCustomBox);
		col.child(UIComponents.button(Component.literal("Вставить произвольную команду в чат"), b -> {
			String command = cpCustomBox == null ? "" : nz(cpCustomBox.getValue()).trim();
			if (command.isBlank()) return;
			command = command.replace('\n', ' ').replace('\r', ' ').trim();
			if (!command.startsWith("/")) command = "/" + command;
			ChatModerationFeatures.insertReply(command);
		}));
		col.child(UIComponents.label(Component.literal("Параметры поддерживаются CoreProtect: u: пользователь, t: время, r: радиус/мир, a: действие, i: включить, e: исключить, f: фильтр; хэштеги #preview/#count/#summary/#verbose/#silent.")).shadow(true));
		return col;
	}

	private TextBoxComponent cpField(FlowLayout col, String label, String initial) {
		col.child(UIComponents.label(Component.literal(label)).shadow(true));
		TextBoxComponent field = box(Sizing.fixed(Math.max(260, cardW - SIDE_W - 42)), 300, initial);
		col.child(field);
		return field;
	}

	private ButtonComponent coButton(String title, String command, boolean preview) {
		return UIComponents.button(Component.literal(title), b -> {
			String built = coreProtectCommand(command, preview);
			if (built != null) ChatModerationFeatures.insertReply(built);
		});
	}

	private ButtonComponent coQuickButton(String title, String command) {
		return UIComponents.button(Component.literal(title), b -> ChatModerationFeatures.insertReply(command));
	}

	private String coreProtectCommand(String subcommand, boolean forcePreview) {
		List<String> params = new ArrayList<>();
		addCpParam(params, "u:", cpUserBox);
		addCpParam(params, "t:", cpTimeBox);
		addCpParam(params, "r:", cpRadiusBox);
		addCpParam(params, "a:", cpActionBox);
		addCpParam(params, "i:", cpIncludeBox);
		addCpParam(params, "e:", cpExcludeBox);
		addCpParam(params, "f:", cpFilterBox);
		String extra = cpHashtagBox == null ? "" : nz(cpHashtagBox.getValue()).trim();
		if (forcePreview && !extra.toLowerCase(java.util.Locale.ROOT).contains("#preview")) {
			extra = (extra + " #preview").trim();
		}
		if (!extra.isBlank()) {
			for (String tag : extra.split("[,;\\s]+")) {
				if (tag.isBlank()) continue;
				params.add(tag.startsWith("#") ? tag : "#" + tag);
			}
		}
		return "/co " + subcommand + (params.isEmpty() ? "" : " " + String.join(" ", params));
	}

	private static void addCpParam(List<String> params, String prefix, TextBoxComponent field) {
		if (field == null) return;
		String value = nz(field.getValue()).trim();
		if (value.isBlank()) return;
		if (value.startsWith(prefix)) value = value.substring(prefix.length()).trim();
		if (!value.isBlank()) params.add(prefix + value.replace('\n', ' ').replace('\r', ' '));
	}

	private FlowLayout sidebar(PunishConfig c) {
		var side = UIContainers.verticalFlow(Sizing.fill(100), Sizing.content());
		side.gap(3);

		side.child(plusMinus("Правил в столбце: " + c.rulesPerColumn, () -> {
			c.rulesPerColumn = Math.min(8, Math.max(1, c.rulesPerColumn) + 1);
		}, () -> {
			c.rulesPerColumn = Math.max(1, c.rulesPerColumn - 1);
		}, c.rulesPerColumn >= 8, c.rulesPerColumn <= 1));
		int per = Math.max(1, c.rulesPerPage <= 0 ? 6 : c.rulesPerPage);
		int maxPage = Math.max(0, (Math.max(1, ruleIndexes(c).size()) - 1) / per);
		side.child(plusMinus("Страница: " + editorPage, () -> {
			editorPage = Math.min(maxPage, editorPage + 1);
			c.overlayPage = editorPage;
		}, () -> {
			editorPage = Math.max(0, editorPage - 1);
			c.overlayPage = editorPage;
		}, editorPage >= maxPage, editorPage <= 0));

		side.child(check(c.rmbOnPlayer, "ПКМ по игроку", v -> c.rmbOnPlayer = v));
		side.child(check(c.viaChat, "Через чат", v -> c.viaChat = v));
		side.child(check(c.freezeChatOnFocus, "Фиксация чата при фокусе", v -> c.freezeChatOnFocus = v));
		// ── «Функции ChatPatches»: одна галочка включает и выключает всё разом. ──
		// По умолчанию выключено: чат как в игре без мода, а галочки ниже спрятаны.
		SmallCheckboxComponent patches = check(c.chatPatches, "Функции ChatPatches", v -> {
			flush();
			cfg().chatPatches = v;
			// Чат перестраивается сразу, игру перезапускать не нужно.
			ChatPatches.apply();
			cfg().save(PunishClient.configFile());
			reload();
		});
		patches.tooltip(List.<Component>of(
				Component.literal("Чат как в моде ChatPatches:"),
				Component.literal("• хранит до " + ChatSearch.MAX_MESSAGES + " сообщений вместо 100"),
				Component.literal("• не стирается при выходе с сервера"),
				Component.literal("• поиск по чату"),
				Component.literal("• время перед сообщением"),
				Component.literal("• правая кнопка мыши копирует сообщение"),
				Component.literal("• чат сохраняется между запусками игры"),
				Component.literal("Выключено — чат как в обычной игре.")));
		side.child(patches);
		// Счётчик одинаковых сообщений настраивается независимо от полного ChatPatches.
		boolean stackerOn = false;
		try { stackerOn = PunishClient.OWO_CONFIG != null && PunishClient.OWO_CONFIG.chatStackerEnabled(); }
		catch (Throwable ignored) {}
		side.child(checkOwo(stackerOn, "Счётчик одинаковых сообщений", v -> {
			if (PunishClient.OWO_CONFIG != null) {
				PunishClient.OWO_CONFIG.chatStackerEnabled(v);
				PunishClient.OWO_CONFIG.save();
				ChatCompact.enabled(); // Сбросить накопленный xN и применить новый режим сразу.
			}
		}));
		if (c.chatPatches) {
			// Чат между запусками игры: срок как у логов, меняется кнопкой.
			side.child(inner(check(c.chatKeep, "Сохранять чат между запусками", v -> c.chatKeep = v)));
			ButtonComponent keepBtn = UIComponents.button(
					Component.literal("Хранить чат: " + ChatStore.label(c.chatKeepDays)), b -> {
						flush();
						cfg().chatKeepDays = ChatStore.nextKeepDays(cfg().chatKeepDays);
						cfg().save(PunishClient.configFile());
						reload();
					});
			keepBtn.horizontalSizing(Sizing.fixed(182));
			keepBtn.verticalSizing(Sizing.fixed(18));
			side.child(inner(keepBtn));
			side.child(inner(check(c.chatTime, "Время перед сообщением [ЧЧ:ММ:СС]", v -> c.chatTime = v)));
		}
		// Старое меню наказаний закреплено как обязательное — переключатель скрыт.
		c.oldBanMenu = true;
		side.child(check(c.spamFilter, "Спам фильтр", v -> c.spamFilter = v));
		side.child(check(c.autoSolveExamples, "Авто пример (Chat Game)", v -> c.autoSolveExamples = v));
		side.child(check(c.colorAbuse, "КолорАбьюз", v -> c.colorAbuse = v));
		side.child(check(c.timeCalc, "Сроки в командах (2d+12h)", v -> c.timeCalc = v));
		side.child(check(c.extraButtons, "Кнопки «<< >>» и «история»", v -> c.extraButtons = v));
		side.child(check(c.rulesAnswers, "Ответ на «за что бан?»", v -> c.rulesAnswers = v));
		side.child(check(c.maskedDetect, "Ловить мат через * и рекламу", v -> c.maskedDetect = v));
		// ── Цвета чата (как ChatPatches) ────────────────────────────
		side.child(check(c.chatColorNick, "Цвет ника в общем чате", v -> c.chatColorNick = v));
		chatNickBox = box(Sizing.fill(100), 48, nz(c.chatColorNickHex));
		side.child(chatNickBox);
		side.child(check(c.chatColorTime, "Цвет времени [ЧЧ:ММ:СС]", v -> c.chatColorTime = v));
		chatTimeBox = box(Sizing.fill(100), 48, nz(c.chatColorTimeHex));
		side.child(chatTimeBox);
		side.child(check(c.hudClanTag, "HUD: название клана слева", v -> c.hudClanTag = v));
		side.child(check(c.hudPingTps, "HUD: пинг и TPS справа", v -> c.hudPingTps = v));

		side.child(plusMinus("Пресет: " + c.preset,
				() -> c.switchPreset(Math.min(PunishConfig.MAX_PRESET, c.preset + 1), PunishClient.configFile()),
				() -> c.switchPreset(Math.max(1, c.preset - 1), PunishClient.configFile()),
				c.preset >= PunishConfig.MAX_PRESET, c.preset <= 1));

		side.child(UIComponents.label(Component.literal("Наказать:")).shadow(true));
		prefixPunishBox = box(Sizing.fill(100), 48, nz(c.prefixPunish));
		side.child(prefixPunishBox);
		side.child(UIComponents.label(Component.literal("Снять:")).shadow(true));
		prefixPardonBox = box(Sizing.fill(100), 48, nz(c.prefixPardon));
		side.child(prefixPardonBox);
		side.child(UIComponents.label(Component.literal("Пострадавший:")).shadow(true));
		prefixVictimBox = box(Sizing.fill(100), 48, nz(c.prefixVictim));
		side.child(prefixVictimBox);
		side.child(UIComponents.label(Component.literal("Realname:")).shadow(true));
		prefixRealnameBox = box(Sizing.fill(100), 48, nz(c.prefixRealname));
		side.child(prefixRealnameBox);
		return side;
	}

	private ButtonComponent tinyBtn(String t, java.util.function.Consumer<ButtonComponent> p) {
		ButtonComponent b = UIComponents.button(Component.literal(t), p);
		b.horizontalSizing(Sizing.fixed(18));
		b.verticalSizing(Sizing.fixed(16));
		return b;
	}

	private FlowLayout plusMinus(String text, Runnable plus, Runnable minus, boolean plusOff, boolean minusOff) {
		var row = UIContainers.horizontalFlow(Sizing.content(), Sizing.content());
		row.gap(4);
		row.verticalAlignment(VerticalAlignment.CENTER);
		row.child(UIComponents.label(Component.literal(text)).shadow(true));
		ButtonComponent plusBtn = tinyBtn("+", b -> {
			flush();
			plus.run();
			cfg().save(PunishClient.configFile());
			reload();
		});
		plusBtn.active = !plusOff;
		ButtonComponent minusBtn = tinyBtn("-", b -> {
			flush();
			minus.run();
			cfg().save(PunishClient.configFile());
			reload();
		});
		minusBtn.active = !minusOff;
		row.child(plusBtn);
		row.child(minusBtn);
		return row;
	}

	/** Настройка, которая относится к галочке над ней: стоит с отступом. */
	private static <T extends io.wispforest.owo.ui.core.UIComponent> T inner(T component) {
		component.margins(Insets.left(8));
		return component;
	}

	private SmallCheckboxComponent checkOwo(boolean on, String text, java.util.function.Consumer<Boolean> set) {
		var cb = UIComponents.smallCheckbox(Component.literal(text));
		cb.checked(on);
		cb.onChanged().subscribe(set::accept);
		return cb;
	}

	private SmallCheckboxComponent check(boolean on, String text, java.util.function.Consumer<Boolean> set) {
		var cb = UIComponents.smallCheckbox(Component.literal(text));
		cb.checked(on);
		cb.onChanged().subscribe(v -> {
			set.accept(v);
			cfg().save(PunishClient.configFile());
		});
		return cb;
	}

	private void onAdd() {
		flush();
		PunishConfig c = cfg();
		if (extraMode == 1) {
			if (c.quick == null) c.quick = new ArrayList<>();
			c.quick.add(new PunishAction("", ""));
		} else if (extraMode == 2) {
			if (c.extras == null) c.extras = new ArrayList<>();
			c.extras.add(new PunishAction("", ""));
		} else if (extraMode == 4) {
			String old = readQuickReplies();
			writeQuickReplies((old.isBlank() ? "" : old + "\n") + "Новая кнопка|Введите текст ответа");
		} else {
			c.rules.add(new PunishRule("", "", new PunishAction("", "")));
		}
		c.save(PunishClient.configFile());
		reload();
	}

	private void moveRule(int index, int direction) {
		flush();
		PunishConfig c = cfg();
		if (c == null || c.rules == null || direction == 0) return;
		List<Integer> ordered = ruleIndexes(c);
		int position = ordered.indexOf(index);
		int targetPosition = position + Integer.signum(direction);
		if (position < 0 || targetPosition < 0 || targetPosition >= ordered.size()) return;
		int targetIndex = ordered.get(targetPosition);
		PunishRule moving = c.rules.get(index);
		c.rules.set(index, c.rules.get(targetIndex));
		c.rules.set(targetIndex, moving);
		int perPage = Math.max(1, c.rulesPerPage <= 0 ? 6 : c.rulesPerPage);
		this.editorPage = targetPosition / perPage;
		c.overlayPage = this.editorPage;
		c.save(PunishClient.configFile());
		reload();
	}

	private void addAction(int index) {
		flush();
		PunishConfig c = cfg();
		if (index < 0 || index >= c.rules.size()) return;
		if (c.rules.get(index).actions == null) c.rules.get(index).actions = new ArrayList<>();
		c.rules.get(index).actions.add(new PunishAction("", ""));
		c.save(PunishClient.configFile());
		reload();
	}

	private void flush() {
		PunishConfig c = cfg();
		if (c == null) return;
		if (prefixPunishBox != null) c.prefixPunish = prefixPunishBox.getValue();
		if (chatNickBox != null) c.chatColorNickHex = normHex(chatNickBox.getValue(), c.chatColorNickHex);
		if (chatTimeBox != null) c.chatColorTimeHex = normHex(chatTimeBox.getValue(), c.chatColorTimeHex);
		if (prefixPardonBox != null) c.prefixPardon = prefixPardonBox.getValue();
		if (prefixVictimBox != null) c.prefixVictim = prefixVictimBox.getValue();
		if (prefixRealnameBox != null) c.prefixRealname = prefixRealnameBox.getValue();
		if (extraMode == 6) {
			flushTriggerEntries();
			c.save(PunishClient.configFile());
			return;
		}
		if (extraMode == 5) {
			c.save(PunishClient.configFile());
			return;
		}
		if (extraMode == 4) {
			StringBuilder raw = new StringBuilder();
			for (ReplyBoxes rb : replyBoxes) {
				String label = rb.label.getValue() == null ? "" : rb.label.getValue().trim();
				String text = rb.text.getValue() == null ? "" : rb.text.getValue().trim();
				if (label.isEmpty() || text.isEmpty()) continue;
				if (raw.length() > 0) raw.append('\n');
				raw.append(label.replace("\n", " ")).append('|').append(text.replace("\r", " ").replace("\n", " "));
			}
			writeQuickReplies(raw.toString());
			return;
		}
		if (extraMode == 1 || extraMode == 2) {
			List<PunishAction> next = new ArrayList<>();
			for (PairBoxes pb : pairs) {
				String lab = pb.label.getValue() == null ? "" : pb.label.getValue().trim();
				String cmd = pb.command.getValue() == null ? "" : pb.command.getValue().trim();
				if (lab.isEmpty() && cmd.isEmpty()) continue;
				next.add(new PunishAction(lab, cmd));
			}
			if (extraMode == 1) c.quick = next;
			else c.extras = next;
			c.save(PunishClient.configFile());
			return;
		}
		for (RuleBoxes rb : boxes) {
			if (rb.index < 0 || rb.index >= c.rules.size()) continue;
			PunishRule r = c.rules.get(rb.index);
			r.id = rb.id.getValue().trim();
			r.description = rb.description.getValue();
			r.title = r.description;
			r.actions = new ArrayList<>();
			int n = Math.min(rb.labels.size(), rb.commands.size());
			for (int i = 0; i < n; i++) {
				String lab = rb.labels.get(i).getValue().trim();
				String cmd = rb.commands.get(i).getValue().trim();
				if (lab.isEmpty() && cmd.isEmpty()) continue;
				r.actions.add(new PunishAction(lab, cmd));
			}
		}
		c.save(PunishClient.configFile());
	}

	/** Удаляет только полностью пустые правила, не трогая заполненные настройки. */
	private void removeEmptyRules() {
		PunishConfig c = cfg();
		if (c == null || c.rules == null) return;
		c.rules.removeIf(r -> {
			if (r == null) return true;
			boolean text = (r.id != null && !r.id.isBlank())
					|| (r.title != null && !r.title.isBlank())
					|| (r.description != null && !r.description.isBlank());
			if (text) return false;
			if (r.actions == null) return true;
			for (PunishAction a : r.actions) {
				if (a != null && ((a.label != null && !a.label.isBlank())
						|| (a.command != null && !a.command.isBlank()))) return false;
			}
			return true;
		});
	}

	private static List<Integer> ruleIndexes(PunishConfig c) {
		ArrayList<Integer> idx = new ArrayList<>();
		if (c == null || c.rules == null) return idx;
		for (int i = 0; i < c.rules.size(); i++) {
			if (!c.isActionsRule(c.rules.get(i))) idx.add(i);
		}
		return idx;
	}

	private void reload() {
		if (this.minecraft != null) this.minecraft.gui.setScreen(new PunishEditScreen(this.parent, this.editorPage, this.extraMode, this.selectedTriggerColorIndex));
	}

	private static TextBoxComponent box(Sizing sizing, int max, String value) {
		TextBoxComponent t = UIComponents.textBox(sizing);
		t.setMaxLength(Math.max(16, max));
		t.text(value == null ? "" : value);
		return t;
	}

	/** Цвет только в виде #RRGGBB; иначе оставляем прежний. */
	private static String normHex(String v, String fallback) {
		if (v == null) return fallback;
		String h = v.trim();
		if (!h.startsWith("#")) h = "#" + h;
		return h.matches("#[0-9A-Fa-f]{6}") ? h.toUpperCase(java.util.Locale.ROOT) : fallback;
	}

	private static String nz(String s) {
		return s == null ? "" : s;
	}

	@Override
	public void onClose() {
		flush();
		removeEmptyRules();
		if (cfg() != null) cfg().save(PunishClient.configFile());
		if (this.minecraft == null) return;
		String nick = "";
		if (this.parent instanceof PunishScreen ps) nick = ps.nickValue();
		if (this.parent instanceof PunishScreen) {
			this.minecraft.gui.setScreen(new PunishScreen(nick == null ? "" : nick));
		} else {
			this.minecraft.gui.setScreen(this.parent);
		}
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
