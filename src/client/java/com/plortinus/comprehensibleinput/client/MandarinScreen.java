package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.ActionLog;
import com.plortinus.comprehensibleinput.ActionLog.Filter;
import com.plortinus.comprehensibleinput.AnkiCard;
import com.plortinus.comprehensibleinput.AnkiConnect;
import com.plortinus.comprehensibleinput.AnkiQueue;
import com.plortinus.comprehensibleinput.HskGuide;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** History, explicit lookups and Anki share a sentence detail view. */
final class MandarinScreen extends LearningMenu {
	enum View { HISTORY, LEARNED, LOOKUP, DETAIL, SETUP, PENDING }
	private static final int PAGE_SIZE = 5;
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT);
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("MMM d, HH:mm:ss", Locale.ENGLISH);
	private Filter filter = Filter.ALL;
	private EditBox search;
	private String query = "";
	private ActionLog.Entry selectedEntry;
	private final AnkiQueue queue;
	private final ArrayDeque<View> previous = new ArrayDeque<>();
	private View view;
	private int page, learnedPage, deckIndex, pendingIndex;
	private boolean answer, confirm, busy, showResult;
	private AnkiCard selected;
	private AnkiConnect.Setup choices;
	private CompletableFuture<byte[]> replay;
	private String feedback = "";

	MandarinScreen(ComprehensibleInputClient mod, Screen parent, View initial) {
		super(mod, parent, switch (initial) {
			case HISTORY -> "recent";
			case LOOKUP -> "lookup";
			case SETUP -> "settings";
			case PENDING -> "pending";
			default -> throw new IllegalArgumentException("Invalid entry " + initial);
		});
		view = initial;
		queue = mod.anki;
	}

	private void show(View next) {
		if (view != next) previous.push(view);
		display(next);
	}

	private void display(View next) {
		view = next;
		showResult = false;
		replay = null;
		confirm = false;
		feedback = "";
		rebuildWidgets();
	}

	private void run(Runnable task) {
		feedback = "";
		showResult = true;
		task.run();
		busy = true;
		rebuildWidgets();
	}

	@Override
	protected void buildMenu() {
		switch (view) {
			case HISTORY -> history();
			case LEARNED -> understoodList();
			case LOOKUP -> lookup();
			case DETAIL -> detail();
			case SETUP -> setup();
			case PENDING -> pending();
		}
		if (view == View.DETAIL || view == View.SETUP || view == View.PENDING) {
			String status = feedback;
			if (queue.busy() || "disk".equals(queue.message()) || (showResult && feedback.isEmpty())) {
				status = queue.message();
			}
			if (!status.isEmpty()) text(label(status), 174);
		}
		if (view == View.HISTORY && !mod.learning.sentences().isEmpty()) {
			button(label("learnedList", mod.learning.sentences().size()), 0, FOOTER, HALF, () -> {
				learnedPage = 0;
				show(View.LEARNED);
			});
			button(label("back"), RIGHT, FOOTER, HALF, this::onClose);
		} else footer();
	}

	private void history() {
		addRenderableWidget(new StringWidget(left, top, 68, 20, label("recent"), font));
		if (search == null) {
			search = new EditBox(font, 214, 18, label("search"));
			search.setHint(label("search"));
			search.setMaxLength(80);
			search.setResponder(value -> {
				if (query.equals(value)) return;
				query = value;
				page = 0;
				feedback = "";
				rebuildWidgets();
				setFocused(search);
			});
		}
		search.setX(left + 73);
		search.setY(top + 1);
		addRenderableWidget(search);
		for (Filter tab : Filter.values()) {
			String key = "log." + tab.name().toLowerCase(Locale.ROOT);
			button(choice(label(key), filter == tab), tab.ordinal() * 97, 25, 94, () -> {
				filter = tab;
				page = 0;
				show(View.HISTORY);
			}).setTooltip(Tooltip.create(label(key + "Hint")));
		}
		var entries = mod.history.find(filter, query);
		int pages = Math.max(1, Math.ceilDiv(entries.size(), PAGE_SIZE));
		page = Math.min(page, pages - 1);
		if (entries.isEmpty()) text(label(!query.isBlank() ? "noMatches" : switch (filter) {
			case INTERRUPTED -> "noInterruptions";
			case QUIET -> "noQuiet";
			case ALL -> "empty";
		}), 95);
		for (int i = 0; i < PAGE_SIZE && page * PAGE_SIZE + i < entries.size(); i++)
			historyRow(entries.get(page * PAGE_SIZE + i), 50 + 23 * i);
		if (pages > 1) {
			button(Component.literal("<"), 0, 167, 30, () -> { page--; show(View.HISTORY); }).active = page > 0;
			button(Component.literal(">"), 258, 167, 30, () -> { page++; show(View.HISTORY); }).active = page + 1 < pages;
		}
		if (mod.history.failed()) text(label("logError"), 170);
		else if (!feedback.isEmpty()) text(label(feedback), 170);
		else if (pages > 1) text(Component.literal((page + 1) + " / " + pages), 170);
		else if (!entries.isEmpty()) text(label(filter == Filter.ALL ? "historyHint" : "replayHint"), 170);
	}

	private static Component description(ActionLog.Entry entry) {
		var instant = Instant.ofEpochMilli(entry.time()).atZone(ZoneId.systemDefault());
		return Component.literal(STAMP.format(instant) + "  ·  ")
				.append(label("log.status." + entry.status().name().toLowerCase(Locale.ROOT)));
	}

	private void historyRow(ActionLog.Entry entry, int y) {
		var card = mod.forHistory(entry.card());
		var line = card.sentence();
		var time = Instant.ofEpochMilli(entry.time()).atZone(ZoneId.systemDefault());
		boolean cut = entry.status() == ActionLog.Status.INTERRUPTED || entry.status() == ActionLog.Status.REPLACED;
		var stamp = Component.literal(TIME.format(time)).withColor(cut ? 0xFFDE85 : 0xCED5DC);
		addRenderableWidget(new StringWidget(left, top + y, 50, 20, stamp, font));
		String prefix = queue.state().contains(line.id()) ? "… " : queue.saved(line.id()) ? "✓ " : "";
		var hint = description(entry);
		if (entry.beginner()) hint = hint.copy().append("\n").append(HskScreen.summary(HskGuide.analyze(line)));
		button(Component.literal(prefix + line.chinese()), 53, y, 159, () -> {
			selectedEntry = entry;
			selected = card;
			answer = false;
			show(View.DETAIL);
		}).setTooltip(Tooltip.create(hint));
		if (filter == Filter.ALL) {
			boolean known = mod.learning.understood(line);
			button(label(known ? "resumeShort" : "markShort"), 216, y, 72, () -> {
				feedback = mod.toggleUnderstood(line) ? "" : "learningError";
				rebuildWidgets();
			}).setTooltip(Tooltip.create(label(known ? "unmark" : "understood")));
		} else {
			var play = button(label("playAgain"), 216, y, 72, () -> {
				selected = card;
				replay = mod.prepare(new Voice(card), line);
				feedback = "preparing";
				rebuildWidgets();
			});
			play.active = !card.voice().isEmpty() && replay == null;
			if (card.voice().isEmpty()) play.setTooltip(Tooltip.create(label("noSpeech")));
		}
	}

	private void understoodList() {
		var lines = mod.learning.sentences();
		int pages = Math.max(1, Math.ceilDiv(lines.size(), PAGE_SIZE));
		learnedPage = Math.min(learnedPage, pages - 1);
		text(label("learnedList", lines.size()), 0);
		text(label(lines.isEmpty() ? "learnedEmpty" : "learnedHint"), 17);
		for (int i = 0; i < PAGE_SIZE && learnedPage * PAGE_SIZE + i < lines.size(); i++) {
			String line = lines.get(learnedPage * PAGE_SIZE + i);
			button(label("restoreLine", line), 0, 34 + i * 23, WIDTH, () -> {
				feedback = mod.learning.restore(line) ? "" : "learningError";
				rebuildWidgets();
			});
		}
		if (pages > 1) {
			button(Component.literal("<"), 0, 152, 30, () -> { learnedPage--; rebuildWidgets(); }).active = learnedPage > 0;
			text(Component.literal((learnedPage + 1) + " / " + pages), 155);
			button(Component.literal(">"), 258, 152, 30, () -> { learnedPage++; rebuildWidgets(); }).active = learnedPage + 1 < pages;
		}
		if (!feedback.isEmpty()) text(label(feedback), 176);
	}

	private void lookup() {
		text(label("lookup"), 0);
		var player = minecraft.player;
		var held = player.getMainHandItem();
		object("looking", 19, ObjectEvents.target(minecraft));
		object("holding", 42, ObjectEvents.item(Action.HOLD, held, held.getCount()));
		object("quantity", 65, ObjectEvents.inventory(player.getInventory(), held));

		var now = EnvironmentNarrator.read(minecraft);
		button(label("daypart"), 0, 96, HALF, () -> reveal(mod.remember(now.period()))).active = now.period() != null;
		button(label("weather"), RIGHT, 96, HALF, () -> reveal(mod.remember(now.weather()))).active = now.weather() != null;
		button(label("clock"), 0, 119, 170, () -> reveal(mod.remember(now.clock()))).active = now.period() != null;
		reading(119, now.period() == null ? "—" : now.clockText());
		button(label("health"), 0, 142, 170, () -> reveal(mod.remember(now.health()))).active = now.health() != null;
		reading(142, now.health() == null ? "—" : points(player.getHealth()) + " / " + points(player.getMaxHealth()));
		button(label("food"), 0, 165, 170, () -> reveal(mod.remember(now.food()))).active = now.food() != null;
		reading(165, now.food() == null ? "—" : player.getFoodData().getFoodLevel() + " / 20");
	}

	private void object(String key, int y, Event event) {
		boolean available = mod.vocabulary.supports(event);
		var query = button(label(key), 0, y, 170, () -> reveal(mod.remember(event)));
		query.active = available;
		if (!available) query.setTooltip(Tooltip.create(label("objectHint")));
		reading(y, available ? mod.vocabulary.name(event) : "—");
	}

	private void reveal(AnkiCard entry) {
		selectedEntry = null;
		selected = entry;
		answer = true;
		show(View.DETAIL);
		if (!selected.voice().isEmpty()) {
			replay = mod.prepare(new Voice(selected), selected.sentence());
			rebuildWidgets();
		}
	}

	private String points(float n) {
		return n == (int) n ? Integer.toString((int) n) : Float.toString(n);
	}

	private void reading(int y, String value) {
		int w = Math.min(110, font.width(value));
		var entry = addRenderableWidget(new StringWidget(left + 174 + (114 - w) / 2, top + y, w, 20,
				Component.literal(value), font));
		if (w < font.width(value)) entry.setTooltip(Tooltip.create(Component.literal(value)));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		if (view == View.DETAIL && answer) {
			ActionCaption.drawLine(graphics, selected.sentence(), selected.sentence().characters(),
					CaptionPosition.TOP_CENTER, top + 18, 255, true, true);
		}
	}

	private void detail() {
		var line = selected.sentence();
		var state = queue.state();
		Voice voice = new Voice(selected);
		text(selectedEntry == null ? label(answer ? "backSide" : "frontSide") : description(selectedEntry), 0);
		if (!answer) text(Component.literal(line.chinese()), 38);
		boolean audio = !selected.voice().isEmpty();
		text(answer && line.detail() != null ? Component.literal(line.detail())
				: audio ? Component.literal(selected.voice()) : label("noSpeech"), 62);
		button(label("replay"), 0, 78, 142, () -> {
			showResult = false;
			replay = mod.prepare(voice, line);
			feedback = "preparing";
			rebuildWidgets();
		}).active = audio && replay == null && !queue.busy();
		button(label(answer ? "question" : "answer"), 146, 78, 142, () -> {
			answer = !answer;
			rebuildWidgets();
		});
		var observation = selectedEntry == null ? mod.observation(selected) : selectedEntry.observation();
		if (observation != null) button(label("compare"), 197, 101, 91, () -> {
			replay = null;
			feedback = "";
			minecraft.gui.setScreen(new ComparisonScreen(mod, this, observation));
		});
		button(label(mod.learning.understood(line) ? "unmark" : "understood"), 0, 101, observation == null ? 288 : 194, () -> {
			showResult = false;
			feedback = mod.toggleUnderstood(line) ? "" : "learningError";
			rebuildWidgets();
		});
		boolean beginner = selectedEntry != null && selectedEntry.beginner();
		int ankiWidth = beginner ? HALF : WIDTH;
		if (beginner) {
			var lesson = HskGuide.analyze(line);
			var guide = button(HskScreen.summary(lesson), RIGHT, 144, HALF, () -> {
				replay = null;
				feedback = "";
				minecraft.gui.setScreen(new HskScreen(mod, this, line, lesson));
			});
			guide.active = lesson.available();
			guide.setTooltip(Tooltip.create(label(!guide.active ? "hsk.unknownHint"
					: line.punctuation().isEmpty() ? "hsk.wordHint" : "hsk.hint")));
		}
		if (!state.enabled()) {
			button(label("settings"), 0, 144, ankiWidth, this::openSetup);
			return;
		}
		text(destination(state), 123);
		boolean pending = state.contains(line.id());
		boolean saved = queue.saved(line.id());
		if (pending) {
			button(label("queue", state.pending().size()), 0, 144, ankiWidth, () -> {
				pendingIndex = 0;
				while (!state.pending().get(pendingIndex).sentence().id().equals(line.id())) pendingIndex++;
				show(View.PENDING);
			});
		} else {
			button(label(saved ? "exists" : audio ? "add" : "addText"), 0, 144, ankiWidth,
					() -> run(() -> queue.enqueue(selected, null))).active = !saved && !queue.busy() && replay == null;
		}
	}

	private Component destination(AnkiQueue.State state) {
		return Component.literal(state.target().profile() + "  ·  " + state.target().deck().name());
	}

	private void openSetup() {
		deckIndex = 0;
		show(View.SETUP);
	}

	private void setup() {
		var state = queue.state();
		text(label("settings"), 0);
		text(label("instructions"), 17);
		text(state.target() == null ? label("disabled") : destination(state), 34);
		button(label("connect"), 0, 52, state.target() == null ? WIDTH : HALF, () -> run(queue::inspect)).active = !queue.busy();
		if (state.target() != null) {
			button(label(state.enabled() ? "disable" : "enable"), RIGHT, 52, HALF,
					() -> run(() -> queue.enable(!state.enabled()))).active = !queue.busy();
		}
		var setup = queue.setup();
		if (setup == null || queue.busy()) return;
		if (choices != setup) {
			choices = setup;
			deckIndex = 0;
			for (int i = 0; i < setup.decks().size(); i++) {
				var deck = setup.decks().get(i);
				if (state.target() != null ? deck.equals(state.target().deck()) : deck.name().equals(AnkiConnect.DECK)) deckIndex = i;
			}
		}
		var deck = setup.decks().get(deckIndex);
		text(label("profileLabel", setup.profile()), 77);
		button(Component.literal("<"), 0, 94, 26, () -> changeDeck(-1));
		button(Component.literal(">"), 262, 94, 26, () -> changeDeck(1));
		var name = deck.id() == null ? label("create", deck.name()) : Component.literal(deck.name());
		int w = Math.min(226, font.width(name));
		addRenderableWidget(new StringWidget((width - w) / 2, top + 97, w, 14, name, font));
		text(label("model", AnkiConnect.MODEL), 119);
		button(label("finish"), 0, 143, 288, () -> run(() -> queue.configure(setup, deck)));
	}

	private void changeDeck(int delta) {
		deckIndex = Math.floorMod(deckIndex + delta, choices.decks().size());
		rebuildWidgets();
	}

	private void pending() {
		var state = queue.state();
		text(label("queue", state.pending().size()), 0);
		if (state.pending().isEmpty()) {
			text(label("queueEmpty"), 77);
			return;
		}
		pendingIndex = Math.min(pendingIndex, state.pending().size() - 1);
		var card = state.pending().get(pendingIndex);
		text(destination(state), 24);
		button(Component.literal("<"), 0, 49, 30, () -> { pendingIndex--; show(View.PENDING); }).active = pendingIndex > 0;
		text(Component.literal(card.sentence().chinese()), 52);
		button(Component.literal(">"), 258, 49, 30, () -> { pendingIndex++; show(View.PENDING); })
				.active = pendingIndex + 1 < state.pending().size();
		text(card.voice().isEmpty() ? label("noSpeech") : Component.literal(card.voice()), 77);
		text(label(confirm ? "localOnly" : "manualRetry"), 104);
		button(label(confirm ? "cancel" : "retry"), 0, 137, 142, () -> {
			if (confirm) show(View.PENDING);
			else run(() -> queue.retry(card));
		}).active = !queue.busy() && (confirm || state.enabled());
		button(label(confirm ? "confirm" : "discard"), 146, 137, 142, () -> {
			if (confirm) {
				confirm = false;
				run(() -> queue.discard(card));
			} else {
				confirm = true;
				rebuildWidgets();
			}
		}).active = !queue.busy();
	}

	@Override
	public void tick() {
		if (busy != queue.busy()) {
			busy = queue.busy();
			rebuildWidgets();
		}
		if (replay != null && replay.isDone()) {
			byte[] clip = replay.getNow(null);
			replay = null;
			feedback = clip == null ? "failed" : "";
			if (clip != null) mod.replay(minecraft, selected, clip);
			rebuildWidgets();
		}
	}

	@Override
	public void onClose() {
		if (previous.isEmpty()) super.onClose();
		else display(previous.pop());
	}
}
