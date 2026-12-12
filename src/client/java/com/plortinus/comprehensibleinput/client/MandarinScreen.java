package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import com.plortinus.comprehensibleinput.AnkiCard;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import com.plortinus.comprehensibleinput.AnkiConnect;
import com.plortinus.comprehensibleinput.AnkiQueue;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

final class MandarinScreen extends Screen {
	private enum View { HISTORY, OBJECTS, ENVIRONMENT, DETAIL, SETUP, PENDING }
	private final ComprehensibleInputClient mod;
	private final Screen parent;
	private final AnkiQueue queue;
	private View view = View.HISTORY;
	private View detailParent = View.HISTORY;
	private View returnTo = View.HISTORY;
	private int page, deckIndex, pendingIndex;
	private boolean answer, confirm, busy, showResult;
	private AnkiCard selected;
	private AnkiConnect.Setup choices;
	private CompletableFuture<byte[]> replay;
	private String feedback = "";
	private int left, top;

	MandarinScreen(ComprehensibleInputClient mod, Screen parent) {
		super(label("mandarin"));
		this.mod = mod;
		this.parent = parent;
		queue = mod.anki;
	}

	private static Component label(String key, Object... args) {
		return Component.translatable("comprehensible-input." + key, args);
	}

	private void text(Component message, int y) {
		int w = Math.min(width - 16, font.width(message));
		addRenderableWidget(new StringWidget((width - w) / 2, top + y, w, 14, message, font));
	}

	private Button button(Component message, int x, int y, int w, Runnable click) {
		return addRenderableWidget(Button.builder(message, b -> click.run()).bounds(left + x, top + y, w, 20).build());
	}

	private void show(View next) {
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
	protected void init() {
		left = width / 2 - 144;
		top = (height - 216) / 2;
		switch (view) {
			case HISTORY -> history();
			case OBJECTS -> objects();
			case ENVIRONMENT -> environment();
			case DETAIL -> detail();
			case SETUP -> setup();
			case PENDING -> pending();
		}
		if (view != View.HISTORY) {
			String status = feedback;
			if (queue.busy() || "disk".equals(queue.message()) || (showResult && feedback.isEmpty())) {
				status = queue.message();
			}
			if (!status.isEmpty()) text(label(status), 174);
		}
		if (view == View.HISTORY) {
			button(label("position"), 0, 196, 99, () -> minecraft.gui.setScreen(new CaptionPositionScreen(mod, this)));
			button(label("objects"), 103, 196, 56, () -> show(View.OBJECTS));
			button(label("environment"), 163, 196, 76, () -> show(View.ENVIRONMENT));
			button(CommonComponents.GUI_BACK, 243, 196, 45, this::onClose);
		} else {
			button(CommonComponents.GUI_BACK, 0, 196, 288, this::onClose);
		}
	}

	private void history() {
		text(label("recent"), 0);
		var state = queue.state();
		int pages = Math.max(1, Math.ceilDiv(mod.recent.size(), 5));
		page = Math.min(page, pages - 1);
		if (mod.recent.isEmpty()) text(label("empty"), 62);
		for (int i = 0; i < 5 && i + page * 5 < mod.recent.size(); i++) {
			var entry = mod.recent.get(i + page * 5);
			String id = entry.sentence().id();
			String prefix = state.contains(id) ? "… " : queue.saved(id) ? "✓ " : "";
			button(Component.literal(prefix + entry.sentence().chinese()), 0, 19 + 23 * i, 288, () -> {
				detailParent = View.HISTORY;
				selected = entry;
				answer = false;
				show(View.DETAIL);
			});
		}
		if (pages > 1) {
			button(Component.literal("<"), 0, 138, 30, () -> { page--; rebuildWidgets(); }).active = page > 0;
			text(Component.literal((page + 1) + " / " + pages), 141);
			button(Component.literal(">"), 258, 138, 30, () -> { page++; rebuildWidgets(); }).active = page + 1 < pages;
		} else if (state.target() != null && state.enabled()) {
			text(destination(state), 141);
		}
		button(label("voice"), 0, 167, 88, () -> minecraft.gui.setScreen(new VoiceScreen(mod, this)));
		button(label("settings"), 92, 167, 98, this::openSetup);
		button(label("queue", state.pending().size()), 194, 167, 94, () -> show(View.PENDING))
				.active = !state.pending().isEmpty();
	}

	private void objects() {
		text(label("objects"), 0);
		var held = minecraft.player.getMainHandItem();
		lookup("looking", 25, ObjectEvents.target(minecraft));
		lookup("holding", 65, ObjectEvents.item(Action.HOLD, held, held.getCount()));
		lookup("quantity", 105, ObjectEvents.inventory(minecraft.player.getInventory(), held));
		text(label("objectHint"), 155);
	}

	private void lookup(String key, int y, Event event) {
		boolean available = mod.vocabulary.supports(event);
		text(available ? Component.literal(mod.vocabulary.name(event)) : label("noObject"), y + 20);
		button(label(key), 0, y, 288, () -> reveal(mod.remember(event), View.HISTORY)).active = available;
	}

	private void reveal(AnkiCard entry, View parentView) {
		detailParent = parentView;
		selected = entry;
		answer = true;
		page = 0;
		show(View.DETAIL);
		if (!selected.voice().isEmpty()) {
			replay = mod.prepare(new Voice(selected.voice(), selected.suffix()), selected.sentence());
			rebuildWidgets();
		}
	}

	private void environment() {
		var now = EnvironmentNarrator.read(minecraft);
		var player = minecraft.player;
		text(label("environment"), 0);
		button(label("daypart"), 0, 20, 288, () -> reveal(mod.remember(now.period()), View.ENVIRONMENT))
				.active = now.period() != null;
		button(label("weather"), 0, 44, 288, () -> reveal(mod.remember(now.weather()), View.ENVIRONMENT))
				.active = now.weather() != null;
		button(label("clock"), 0, 68, 183, () -> reveal(mod.remember(now.clock()), View.ENVIRONMENT))
				.active = now.period() != null;
		reading(68, now.period() == null ? "—" : now.clockText());
		button(label("health"), 0, 92, 183, () -> reveal(mod.remember(now.health()), View.ENVIRONMENT))
				.active = now.health() != null;
		reading(92, now.health() == null ? "—" : points(player.getHealth()) + " / " + points(player.getMaxHealth()));
		button(label("food"), 0, 116, 183, () -> reveal(mod.remember(now.food()), View.ENVIRONMENT))
				.active = now.food() != null;
		reading(116, now.food() == null ? "—" : player.getFoodData().getFoodLevel() + " / 20");
		button(label(mod.environment.automatic() ? "autoOn" : "autoOff"), 0, 146, 288, () -> {
			feedback = mod.environment.toggle() ? "" : "environmentError";
			rebuildWidgets();
		});
		if (feedback.isEmpty() && !queue.busy() && !"disk".equals(queue.message())) text(label("snapshot"), 174);
	}

	private String points(float n) {
		return n == (int) n ? Integer.toString((int) n) : Float.toString(n);
	}

	private void reading(int y, String value) {
		int w = font.width(value);
		addRenderableWidget(new StringWidget(left + 187 + (101 - w) / 2, top + y, w, 20, Component.literal(value), font));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		if (view == View.DETAIL && answer) {
			ActionCaption.drawLine(graphics, selected.sentence(), selected.sentence().characters(),
					CaptionPosition.TOP_CENTER, top + 18, 255);
		}
	}

	private void detail() {
		var line = selected.sentence();
		var state = queue.state();
		Voice voice = new Voice(selected.voice(), selected.suffix());
		text(label(answer ? "backSide" : "frontSide"), 0);
		if (!answer) text(Component.literal(line.chinese()), 38);
		boolean audio = !selected.voice().isEmpty();
		text(audio ? Component.literal(selected.voice()) : label("noSpeech"), 77);
		button(label("replay"), 0, 96, 142, () -> {
			showResult = false;
			replay = mod.prepare(voice, line);
			feedback = "preparing";
			rebuildWidgets();
		}).active = audio && replay == null && !queue.busy();
		button(label(answer ? "question" : "answer"), 146, 96, 142, () -> {
			answer = !answer;
			rebuildWidgets();
		});
		if (!state.enabled()) {
			button(label("settings"), 0, 144, 288, this::openSetup);
			return;
		}
		text(destination(state), 123);
		boolean pending = state.contains(line.id());
		boolean saved = queue.saved(line.id());
		button(label(pending ? "pending" : saved ? "exists" : audio ? "add" : "addText"), 0, 144, 288,
				() -> run(() -> queue.enqueue(selected, null)))
				.active = !pending && !saved && !queue.busy() && replay == null;
	}

	private Component destination(AnkiQueue.State state) {
		return Component.literal(state.target().profile() + "  ·  " + state.target().deck().name());
	}

	private void openSetup() {
		returnTo = view;
		deckIndex = 0;
		show(View.SETUP);
	}

	private void setup() {
		var state = queue.state();
		text(label("settings"), 0);
		text(label("instructions"), 17);
		text(state.target() == null ? label("disabled") : destination(state), 34);
		button(label("connect"), 0, 52, 142, () -> run(queue::inspect)).active = !queue.busy();
		button(label(state.enabled() ? "disable" : "enable"), 146, 52, 142,
				() -> run(() -> queue.enable(!state.enabled()))).active = state.target() != null && !queue.busy();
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
		if (state.pending().isEmpty()) return;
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
			if (clip != null) mod.play(minecraft, new Voice(selected.voice(), selected.suffix()), selected.sentence(), clip);
			rebuildWidgets();
		}
	}

	@Override
	public void onClose() {
		switch (view) {
			case HISTORY -> minecraft.gui.setScreen(parent);
			case SETUP -> show(returnTo);
			case DETAIL -> show(detailParent);
			default -> show(View.HISTORY);
		}
	}
}
