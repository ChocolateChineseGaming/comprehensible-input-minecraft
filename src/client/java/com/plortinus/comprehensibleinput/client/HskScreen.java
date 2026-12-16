package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.HskGuide.Lesson;
import com.plortinus.comprehensibleinput.HskGuide.Rank;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Review only. Reading a lesson never changes narration, progress, or the Anki queue. */
final class HskScreen extends LearningMenu {
	private static final int PAGE_SIZE = 6;
	private static final int ACCENT = 0x84E7E0, SECONDARY = 0xCCD6DF, EXTRA = 0xFFDE97;
	private final Sentence line;
	private final Lesson lesson;
	private int page;

	HskScreen(ComprehensibleInputClient mod, Screen parent, Sentence line, Lesson lesson) {
		super(mod, parent, "hsk.title");
		this.line = line;
		this.lesson = lesson;
	}

	static Component summary(Lesson lesson) {
		if (!lesson.available()) return label("hsk.unknown");
		if (lesson.grammarLevel() != null) return label("hsk.grammar", lesson.grammarLevel());
		var rank = lesson.words().getFirst().rank();
		return rank.level() != null ? label("hsk.wordLevel", rank.level()) : rating(rank);
	}

	private static Component rating(Rank rank) {
		return rank.level() != null ? label("hsk.level", rank.level()) : label("hsk." + rank.track());
	}

	private StringWidget cell(Component value, int x, int y, int width) {
		var widget = addRenderableWidget(new StringWidget(left + x, top + y, width, 14, value, font));
		if (font.width(value) > width) widget.setTooltip(Tooltip.create(value));
		return widget;
	}

	private StringWidget row(int y, Component word, Component pinyin, Component level) {
		if (mod.learning.pinyin()) {
			cell(word, 0, y, 78);
			cell(pinyin, 80, y, 116);
			return cell(level, 198, y, 90);
		}
		cell(word, 0, y, HALF);
		return cell(level, RIGHT, y, HALF);
	}

	@Override
	protected void buildMenu() {
		if (lesson.grammarLevel() == null) {
			text(label("hsk.wordNote").copy().withColor(SECONDARY), 8);
			var rank = lesson.words().getFirst().rank();
			text(rating(rank).copy().withColor(rank.level() == null ? EXTRA : ACCENT), 111);
			if (rank.level() == null) text(label("hsk.extraNote").copy().withColor(SECONDARY), 132);
			footer();
			return;
		}
		cell(Component.literal(line.chinese()), 0, 0, WIDTH);
		if (mod.learning.english()) cell(Component.literal(line.english()).withColor(SECONDARY), 0, 14, WIDTH);
		cell(summary(lesson).copy().withColor(ACCENT).append(Component.literal("   " + lesson.cue())
				.withColor(0xFFFFFF)), 0, 34, WIDTH);
		int pages = Math.ceilDiv(lesson.words().size(), PAGE_SIZE);
		// Balance longer readings so the final word needn't sit on a page by itself.
		int rows = Math.ceilDiv(lesson.words().size(), pages);
		int start = page * rows;
		int end = Math.min(start + rows, lesson.words().size());
		row(55, label("hsk.word").copy().withColor(SECONDARY), label("hsk.pinyin").copy().withColor(SECONDARY),
				label("hsk.rating").copy().withColor(SECONDARY));
		for (int i = start; i < end; i++) {
			var word = lesson.words().get(i);
			var rank = word.rank();
			var level = row(74 + (i - start) * (rows > 5 ? 15 : 18), Component.literal(word.chinese()),
					Component.literal(word.pinyin()), rating(rank).copy().withColor(rank.level() == null ? EXTRA : ACCENT));
			if (rank.level() == null) level.setTooltip(Tooltip.create(label("unlisted".equals(rank.track())
					? "hsk.unlistedHint" : "hsk.extraNote")));
		}
		if (pages > 1) {
			button(Component.literal("<"), 0, 168, 30, () -> { page--; rebuildWidgets(); }).active = page > 0;
			text(Component.literal("HSK 2025   ·   " + (page + 1) + " / " + pages), 171);
			button(Component.literal(">"), WIDTH - 30, 168, 30, () -> { page++; rebuildWidgets(); }).active = page + 1 < pages;
		} else {
			text(label("hsk.note").copy().withColor(SECONDARY), 171);
		}
		footer();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		if (lesson.grammarLevel() != null) graphics.fill(left, top + 71, left + WIDTH, top + 72, 0x606DA6A8);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		if (lesson.grammarLevel() == null) {
			ActionCaption.drawLine(graphics, line, line.characters(), CaptionPosition.TOP_CENTER, top + 47,
					255, mod.learning.pinyin(), mod.learning.english());
		}
	}
}
