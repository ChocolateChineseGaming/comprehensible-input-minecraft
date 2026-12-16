package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.LearningLevel;
import com.plortinus.comprehensibleinput.LearningSettings;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.client.mixin.MenuPositionAccessor;
import com.plortinus.comprehensibleinput.client.mixin.ToastManagerAccessor;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;

final class ActionCaption {
	private final LearningSettings learning;
	CaptionPosition position = CaptionPosition.TOP_CENTER;
	private Sentence sentence;
	private List<String> characters;
	private int ticksLeft, fadeTicks, age, voiceStart;
	private boolean withdrawn;

	ActionCaption(LearningSettings learning) {
		this.learning = learning;
	}

	void show(Sentence sentence) {
		this.sentence = sentence;
		withdrawn = false;
		age = voiceStart = 0;
		characters = sentence.characters();
		var level = learning.level();
		fadeTicks = level == LearningLevel.ORIGINAL ? 20 : 10;
		ticksLeft = learning.pace().readingTicks(level) + fadeTicks;
	}

	// A mismatched label disappears immediately. Keep the clock running for
	// the current sound and for a confirmed action waiting to take over.
	void withdraw() { withdrawn = true; }
	boolean visible() { return ticksLeft > 0 && !withdrawn; }
	boolean showingDeath() { return visible() && sentence.action() == Action.DEATH; }
	boolean reading() { return ticksLeft > fadeTicks; }
	int age() { return age; }
	int readingAge() { return age - voiceStart; }

	void extendForVoice(int pcmBytes) {
		if (visible() && learning.level() != LearningLevel.ORIGINAL) {
			// A cold system voice can start well after the text has appeared.
			voiceStart = age;
			// Mono PCM at 22,050 Hz. Leave two seconds for reading after the last syllable.
			ticksLeft = Math.max(ticksLeft, Math.ceilDiv(pcmBytes, 2205) + 40 + fadeTicks);
		}
	}

	Sentence current() { return visible() ? sentence : null; }

	boolean dismiss(Sentence line) {
		if (sentence == null || !sentence.chinese().equals(line.chinese())) return false;
		clear();
		return true;
	}

	void clear() {
		ticksLeft = 0;
	}

	void tick() {
		if (ticksLeft > 0) {
			ticksLeft--;
			age++;
		}
	}

	void draw(GuiGraphicsExtractor graphics) {
		if (!visible()) return;
		var client = Minecraft.getInstance();
		if (client.gui.screen() != null || client.gui.overlay() != null) return;

		render(graphics);
	}

	void render(GuiGraphicsExtractor graphics) {
		render(graphics, -1);
	}

	boolean showingCraft() { return visible() && sentence.action() == Action.CRAFT; }

	void drawMenu(GuiGraphicsExtractor graphics) {
		var client = Minecraft.getInstance();
		if (!visible() || client.gui.hud.isHidden()) return;
		if (sentence.action().sleeping() && client.gui.screen() instanceof net.minecraft.client.gui.screens.InBedChatScreen) {
			render(graphics, 8);
			return;
		}
		if (!sentence.action().inMenu()) return;
		// A double chest and a merchant have different top margins. Reserve the actual slot area.
		var bounds = client.gui.screen() instanceof AbstractContainerScreen<?> menu ? (MenuPositionAccessor) menu : null;
		int space = bounds != null ? bounds.comprehensibleInput$top() - 3 : 38;
		// At GUI height 240 a six-row chest can leave just nine pixels above its title.
		// Use the free margin to its left instead of shrinking the whole card into that gap.
		int side = space < 24 && bounds != null ? bounds.comprehensibleInput$left() : 0;
		if (client.gui.screen() instanceof BookViewScreen) side = Math.max(1, graphics.guiWidth() / 2 - 96);
		drawLine(graphics, sentence, characters, CaptionPosition.TOP_CENTER, side > 0 ? 8 : 2,
				Math.min(255, ticksLeft * 255 / fadeTicks), learning.pinyin(), learning.english(),
				side > 0 ? 0 : Math.max(12, space), side);
	}

	void drawDeath(GuiGraphicsExtractor graphics) {
		// The normal HUD is behind the death screen. Leave the title and buttons clear.
		if (showingDeath() && !Minecraft.getInstance().gui.hud.isHidden())
			render(graphics, 8);
	}

	private void render(GuiGraphicsExtractor graphics, int fixedY) {
		drawLine(graphics, sentence, characters, position, fixedY, Math.min(255, ticksLeft * 255 / fadeTicks),
				learning.pinyin(), learning.english());
	}

	static void drawLine(GuiGraphicsExtractor graphics, Sentence sentence, List<String> characters,
			CaptionPosition position, int fixedY, int alpha, boolean pinyin, boolean english) {
		drawLine(graphics, sentence, characters, position, fixedY, alpha, pinyin, english, 0, 0);
	}

	private static void drawLine(GuiGraphicsExtractor graphics, Sentence sentence, List<String> characters,
			CaptionPosition position, int fixedY, int alpha, boolean pinyin, boolean english, int menuSpace, int side) {
		var font = Minecraft.getInstance().font;
		int[] widths = new int[characters.size()];
		int total = 0;
		for (int i = 0; i < widths.length; i++) {
			widths[i] = font.width(characters.get(i)) + (pinyin ? 6 : 2);
			if (pinyin) widths[i] = Math.max(widths[i], font.width(sentence.pinyin().get(i)) + 5);
			total += widths[i];
		}
		int half = (Math.max(total + font.width(sentence.punctuation()) * 2, english ? font.width(sentence.english()) : 0) + 1) / 2 + 5;
		// Vanilla toasts use a 160-pixel column on the right. Keep the saved anchor when it fits.
		int width = side > 0 ? side : graphics.guiWidth();
		int available = width;
		if (menuSpace > 0 || !position.bottom && fixedY < 0) {
			var toasts = (ToastManagerAccessor) Minecraft.getInstance().gui.toastManager();
			if (!toasts.comprehensibleInput$occupiedSlots().isEmpty()) available -= 160;
		}
		float scale = Math.min(1f, (available - 16f) / (2 * half));
		int chineseY = pinyin ? font.lineHeight + 8 : 5;
		int height = chineseY + font.lineHeight + (english ? font.lineHeight + 8 : 5);
		if (menuSpace > 0) scale = Math.min(scale, (float) menuSpace / height);
		int radius = (int) Math.ceil(half * scale);
		int center = Math.min(position.centerX(width, radius), available - 8 - radius);
		int y = fixedY >= 0 ? fixedY : position.topY(graphics.guiHeight(), (int) Math.ceil(height * scale));
		var pose = graphics.pose();
		pose.pushMatrix();
		pose.translate(center, y);
		pose.scale(scale, scale);
		graphics.fill(-half, 0, half, height, (alpha / 2) << 24);
		int opacity = alpha << 24;
		int x = -total / 2;
		for (int i = 0; i < widths.length; i++) {
			int mid = x + widths[i] / 2;
			if (pinyin) graphics.centeredText(font, sentence.pinyin().get(i), mid, 5, opacity | 0xFFDE85);
			graphics.centeredText(font, characters.get(i), mid, chineseY, opacity | 0xFFFFFF);
			if (i == widths.length - 1 && !sentence.punctuation().isEmpty()) {
				graphics.text(font, sentence.punctuation(), mid + (font.width(characters.get(i)) + 1) / 2, chineseY, opacity | 0xFFFFFF);
			}
			x += widths[i];
		}
		if (english) graphics.centeredText(font, sentence.english(), 0, chineseY + font.lineHeight + 5, opacity | 0xE2E8F0);
		pose.popMatrix();
	}
}
