package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.LearnerNarration.Observation;
import com.plortinus.comprehensibleinput.LearningLevel;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;

import static com.plortinus.comprehensibleinput.LearningLevel.*;

/** Repeats one observed action at either speed without changing the learner's profile or history. */
final class ComparisonScreen extends LearningMenu {
	private final Sentence beginner, intermediate;
	private Sentence playing;
	private Voice voice;
	private CompletableFuture<byte[]> preview;
	private boolean failed;

	ComparisonScreen(ComprehensibleInputClient mod, Screen parent, Observation observation) {
		super(mod, parent, observation.original().action() == Action.HOTBAR ? "compareItemTitle" : "compareTitle");
		beginner = mod.narration.describe(observation, BEGINNER);
		intermediate = mod.narration.describe(observation, INTERMEDIATE);
	}

	private boolean row(LearningLevel level, Sentence line, int y) {
		boolean first = level == BEGINNER;
		addRenderableWidget(new StringWidget(left, top + y, 156, 20, label(first ? "beginner" : "intermediate"), font));
		var choice = mod.selectedVoice == null ? null : mod.readingVoice(mod.selectedVoice, line, level);
		boolean available = choice != null && (choice.bundledSuffix() != null || mod.canSynthesize(choice));
		button(label(first ? "hearBeginner" : "hearIntermediate"), 160, y, 128, () -> {
			playing = line;
			voice = choice;
			preview = mod.prepare(choice, line);
			rebuildWidgets();
		}).active = available && preview == null;
		return available;
	}

	@Override
	protected void buildMenu() {
		text(title, 0);
		boolean first = row(BEGINNER, beginner, 18);
		boolean second = row(INTERMEDIATE, intermediate, 96);
		var message = label(preview != null ? "preparing" : failed ? "failed"
				: first || second ? "compareHint" : "noSpeech");
		text(message, 175);
		footer();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		draw(graphics, beginner, 42);
		draw(graphics, intermediate, 120);
	}

	private void draw(GuiGraphicsExtractor graphics, Sentence line, int y) {
		ActionCaption.drawLine(graphics, line, line.characters(), CaptionPosition.TOP_CENTER,
				top + y, 255, mod.learning.pinyin(), mod.learning.english());
	}

	@Override
	public void tick() {
		if (preview == null || !preview.isDone()) return;
		var clip = preview.getNow(null);
		preview = null;
		failed = clip == null;
		if (!failed) mod.play(minecraft, voice, playing, clip);
		rebuildWidgets();
	}

	@Override
	public void onClose() {
		preview = null;
		super.onClose();
	}
}
