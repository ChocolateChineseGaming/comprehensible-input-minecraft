package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.client.mixin.ToastManagerAccessor;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class ActionCaption {
	CaptionPosition position = CaptionPosition.TOP_CENTER;
	private Sentence sentence;
	private List<String> characters;
	private int ticksLeft;

	void show(Sentence sentence) {
		this.sentence = sentence;
		characters = sentence.characters();
		ticksLeft = 60;
	}

	boolean visible() { return ticksLeft > 0; }

	void clear() {
		ticksLeft = 0;
	}

	void tick() {
		if (ticksLeft > 0) ticksLeft--;
	}

	void draw(GuiGraphicsExtractor graphics) {
		if (ticksLeft == 0) return;
		var client = Minecraft.getInstance();
		if (client.gui.screen() != null || client.gui.overlay() != null) return;

		render(graphics);
	}

	void render(GuiGraphicsExtractor graphics) {
		drawLine(graphics, sentence, characters, position, -1, Math.min(255, ticksLeft * 255 / 20));
	}

	static void drawLine(GuiGraphicsExtractor graphics, Sentence sentence, List<String> characters,
			CaptionPosition position, int fixedY, int alpha) {
		var font = Minecraft.getInstance().font;
		int[] widths = new int[characters.size()];
		int total = 0;
		for (int i = 0; i < widths.length; i++) {
			widths[i] = Math.max(font.width(characters.get(i)) + 6, font.width(sentence.pinyin().get(i)) + 5);
			total += widths[i];
		}
		int half = (Math.max(total + font.width("。") * 2, font.width(sentence.english())) + 1) / 2 + 5;
		// Vanilla toasts use a 160-pixel column on the right. Keep the saved anchor when it fits.
		int width = graphics.guiWidth();
		int available = width;
		if (!position.bottom) {
			var toasts = (ToastManagerAccessor) Minecraft.getInstance().gui.toastManager();
			if (!toasts.comprehensibleInput$occupiedSlots().isEmpty()) available -= 160;
		}
		float scale = Math.min(1f, (available - 16f) / (2 * half));
		int radius = (int) Math.ceil(half * scale);
		int center = Math.min(position.centerX(width, radius), available - 8 - radius);
		int height = 3 * font.lineHeight + 16;
		int y = fixedY >= 0 ? fixedY : position.topY(graphics.guiHeight(), (int) Math.ceil(height * scale));
		var pose = graphics.pose();
		pose.pushMatrix();
		pose.translate(center, y);
		pose.scale(scale, scale);
		graphics.fill(-half, 0, half, height, (alpha / 2) << 24);
		int opacity = alpha << 24;
		int chineseY = font.lineHeight + 8;
		int x = -total / 2;
		for (int i = 0; i < widths.length; i++) {
			int mid = x + widths[i] / 2;
			graphics.centeredText(font, sentence.pinyin().get(i), mid, 5, opacity | 0xFFDE85);
			graphics.centeredText(font, characters.get(i), mid, chineseY, opacity | 0xFFFFFF);
			if (i == widths.length - 1) {
				graphics.text(font, "。", mid + (font.width(characters.get(i)) + 1) / 2, chineseY, opacity | 0xFFFFFF);
			}
			x += widths[i];
		}
		graphics.centeredText(font, sentence.english(), 0, chineseY + font.lineHeight + 5, opacity | 0xE2E8F0);
		pose.popMatrix();
	}
}
