package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.AnkiCard;
import com.plortinus.comprehensibleinput.LearnerNarration.Observation;
import com.plortinus.comprehensibleinput.LearningLevel;
import com.plortinus.comprehensibleinput.LearningSettings;
import com.plortinus.comprehensibleinput.NarrationPace.Mode;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** K and the pause menu open the same sentence. Only the level is exposed on the home page. */
final class LearningScreen extends LearningMenu {
	private enum Page { HOME, LEVEL, CUSTOMIZE }
	private final Page page;
	private final LearningSettings learning;
	private AnkiCard card;
	private Observation observation;
	private List<Sentence> examples;
	private int sampleIndex;
	private Sentence line;
	private Voice voice;
	private CompletableFuture<byte[]> preview;
	private String error = "";

	LearningScreen(ComprehensibleInputClient mod, Screen parent) {
		this(mod, parent, Page.HOME, mod.currentOrLatest());
	}

	private LearningScreen(ComprehensibleInputClient mod, Screen parent, Page page, AnkiCard card) {
		super(mod, parent, switch (page) {
			case HOME -> "mandarin";
			case LEVEL -> "chooseLevel";
			case CUSTOMIZE -> "customize";
		});
		this.page = page;
		this.learning = mod.learning;
		// Freeze the visible sentence. A newer quiet event can already be first in history.
		this.card = card;
		observation = mod.observation(card);
		if (parent instanceof LearningScreen home) sampleIndex = home.sampleIndex;
	}

	@Override
	protected void buildMenu() {
		text(title, 0);
		if (page == Page.HOME && card == null) {
			// A first lookup can create the first real sentence while this screen is open.
			card = mod.currentOrLatest();
			observation = mod.observation(card);
		}
		if (page == Page.LEVEL || card == null) {
			examples = mod.narration.examples(learning.level());
			line = examples.get(sampleIndex);
		} else {
			line = card.sentence();
		}
		switch (page) {
			case HOME -> home();
			case LEVEL -> levels();
			case CUSTOMIZE -> customize();
		}
		footer();
	}

	private void home() {
		if (card == null) {
			samplePlayer(77);
			status(label("firstHint"), 101);
		} else {
			boolean known = learning.understood(line);
			int w = observation == null ? HALF : 94;
			button(label("playAgain"), 0, 77, w, () -> listen(new Voice(card)))
					.active = !card.voice().isEmpty() && preview == null;
			button(label(known ? "resumeShort" : "markShort"), w + 4, 77, w, () -> {
				preview = null;
				save(mod.toggleUnderstood(line));
			}).setTooltip(Tooltip.create(label(known ? "unmark" : "understood")));
			if (observation != null) button(label("compare"), 196, 77, 92,
					() -> minecraft.gui.setScreen(new ComparisonScreen(mod, this, observation)));
			status(known ? label("mutedLine") : card.voice().isEmpty() ? label("noSpeech")
					: label("shortcuts", mod.environmentKeys.repeatKey(), mod.environmentKeys.cycleKey()), 101);
		}
		button(label("recent"), 0, 124, HALF, () -> open(MandarinScreen.View.HISTORY));
		button(label("lookup"), RIGHT, 124, HALF, () -> open(MandarinScreen.View.LOOKUP));
		var level = label(switch (learning.level()) {
			case BEGINNER -> "levelBeginner";
			case INTERMEDIATE -> "levelIntermediate";
			case ORIGINAL -> "original";
		});
		button(label("level", level), 0, 149, HALF,
				() -> minecraft.gui.setScreen(new LearningScreen(mod, this, Page.LEVEL, card)));
		button(label("customize"), RIGHT, 149, HALF,
				() -> minecraft.gui.setScreen(new LearningScreen(mod, this, Page.CUSTOMIZE, card)))
				.setTooltip(Tooltip.create(label("customizeHint")));
		text(PacingScreen.summary(learning), 175);
	}

	private void open(MandarinScreen.View view) {
		minecraft.gui.setScreen(new MandarinScreen(mod, this, view));
	}

	private void levels() {
		samplePlayer(77);
		status(label("sample", sampleIndex + 1, examples.size()), 101);
		level(LearningLevel.BEGINNER, "beginner", 0, HALF, 121);
		level(LearningLevel.INTERMEDIATE, "intermediate", RIGHT, HALF, 121);
		level(LearningLevel.ORIGINAL, "original", 0, WIDTH, 147);
		text(label(switch (learning.level()) {
			case BEGINNER -> "beginnerHint";
			case INTERMEDIATE -> "intermediateHint";
			case ORIGINAL -> "originalHint";
		}), 173);
	}

	private void level(LearningLevel level, String key, int x, int w, int y) {
		button(choice(label(key), learning.level() == level), x, y, w, () -> {
			preview = null;
			save(mod.selectLevel(level));
		}).setTooltip(Tooltip.create(label(key + "Hint")));
	}

	private void customize() {
		var slider = addRenderableWidget(new VolumeSlider());
		slider.setTooltip(Tooltip.create(label("voiceVolumeHint")));
		button(label("testVoice"), 200, 69, WIDTH - 200, () -> {
			if (mod.selectedVoice != null) listen(mod.readingVoice(mod.selectedVoice, line));
		}).active = preview == null && mod.selectedVoice != null && learning.voiceVolume() > 0;
		button(label(learning.pinyin() ? "pinyinOn" : "pinyinOff"), 0, 91, HALF,
				() -> save(learning.togglePinyin()));
		button(label(learning.english() ? "englishOn" : "englishOff"), RIGHT, 91, HALF,
				() -> save(learning.toggleEnglish())).setTooltip(Tooltip.create(label("translationHint")));
		button(label("position"), 0, 113, Voice.PORTABLE ? WIDTH : HALF,
				() -> minecraft.gui.setScreen(new CaptionPositionScreen(mod, this)));
		if (!Voice.PORTABLE)
			button(label("voice"), RIGHT, 113, HALF, () -> minecraft.gui.setScreen(new VoiceScreen(mod, this)));
		boolean classic = learning.level() == LearningLevel.ORIGINAL;
		var timing = button(label("paceTitle"), 0, 135, HALF, () -> minecraft.gui.setScreen(new PacingScreen(mod, this)));
		timing.active = !classic;
		timing.setTooltip(Tooltip.create(label(classic ? "originalHint" : "paceHint")));
		var world = button(label(mod.environment.automatic() ? "autoOn" : "autoOff"), RIGHT, 135, HALF, () -> {
			error = mod.environment.toggle() ? "" : "environmentError";
			rebuildWidgets();
		});
		world.setTooltip(Tooltip.create(label("autoHint")));
		int pending = mod.anki.state().pending().size();
		button(label("settings"), 0, 157, pending == 0 ? WIDTH : HALF, () -> open(MandarinScreen.View.SETUP));
		if (pending > 0) button(label("queue", pending), RIGHT, 157, HALF, () -> open(MandarinScreen.View.PENDING));
		status(!classic && learning.pace().mode() == Mode.ON_DEMAND ? label("manualHint") : label("savedHint"), 179);
	}

	// Report the value during a drag, but write the profile only when the user lets go.
	private final class VolumeSlider extends AbstractSliderButton {
		VolumeSlider() {
			super(left, top + 69, 196, 20, Component.empty(), learning.voiceVolume() / 100.0);
			updateMessage();
		}

		private int percent() { return (int) Math.round(value * 100); }

		@Override protected void updateMessage() { setMessage(label("voiceVolume", percent() + "%")); }
		@Override protected void applyValue() {}

		private void commit() {
			int old = learning.voiceVolume();
			if (old == percent()) return;
			boolean pending = preview != null;
			preview = null;
			if (!mod.setVoiceVolume(percent())) save(false);
			else if (pending || old == 0 || percent() == 0 || !error.isEmpty()) save(true);
		}

		@Override public void onRelease(MouseButtonEvent event) {
			super.onRelease(event);
			commit();
		}

		@Override public boolean keyPressed(KeyEvent event) {
			boolean handled = super.keyPressed(event);
			commit();
			return handled;
		}
	}

	private void save(boolean success) {
		error = success ? "" : "learningError";
		rebuildWidgets();
	}

	private void status(Component normal, int y) {
		text(!error.isEmpty() ? label(error) : learning.unreadable() ? label("learningError")
				: preview != null ? label("preparing") : normal, y);
	}

	private void samplePlayer(int y) {
		var choice = mod.selectedVoice == null ? null : mod.readingVoice(mod.selectedVoice, line);
		boolean available = choice != null && (choice.bundledSuffix() != null || mod.canSynthesize(choice));
		var play = button(label("hearSample"), 0, y, HALF, () -> listen(choice));
		play.active = preview == null && available;
		if (!available) play.setTooltip(Tooltip.create(label("noSpeech")));
		button(label("nextSample"), RIGHT, y, HALF, () -> {
			preview = null;
			error = "";
			sampleIndex = (sampleIndex + 1) % examples.size();
			rebuildWidgets();
		});
	}

	private void listen(Voice choice) {
		error = "";
		voice = choice;
		preview = mod.prepare(voice, line);
		rebuildWidgets();
	}

	@Override
	public void tick() {
		if (preview == null || !preview.isDone()) return;
		var bytes = preview.getNow(null);
		preview = null;
		if (bytes == null) error = "failed";
		else if (page == Page.HOME && card != null) mod.replay(minecraft, card, bytes);
		else mod.play(minecraft, voice, line, bytes);
		rebuildWidgets();
	}

	@Override
	public void removed() {
		preview = null;
		super.removed();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		int y = top + 23 + (learning.pinyin() ? 0 : 6) + (learning.english() ? 0 : 6);
		ActionCaption.drawLine(graphics, line, line.characters(), CaptionPosition.TOP_CENTER,
				y, 255, learning.pinyin(), learning.english());
	}
}
