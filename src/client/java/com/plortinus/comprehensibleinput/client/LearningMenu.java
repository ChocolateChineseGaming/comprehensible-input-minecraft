package com.plortinus.comprehensibleinput.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A single column width and a predictable way back, even at the smallest GUI size. */
abstract class LearningMenu extends Screen {
	protected static final int WIDTH = 288;
	protected static final int HALF = 142;
	protected static final int RIGHT = WIDTH - HALF;
	protected static final int FOOTER = 196;
	protected final ComprehensibleInputClient mod;
	private final Screen parent;
	protected int left, top;

	LearningMenu(ComprehensibleInputClient mod, Screen parent, String title) {
		super(label(title));
		this.mod = mod;
		this.parent = parent;
	}

	protected static Component label(String key, Object... args) {
		return Component.translatable("comprehensible-input." + key, args);
	}

	protected static Component choice(Component name, boolean selected) {
		return selected ? Component.literal("✓ ").append(name) : name;
	}

	@Override
	protected final void init() {
		left = (width - WIDTH) / 2;
		top = (height - FOOTER - 20) / 2;
		buildMenu();
	}

	protected abstract void buildMenu();

	protected void text(Component message, int y) {
		int w = Math.min(WIDTH, font.width(message));
		addRenderableWidget(new StringWidget((width - w) / 2, top + y, w, 14, message, font));
	}

	protected Button button(Component message, int x, int y, int w, Runnable click) {
		return addRenderableWidget(Button.builder(message, b -> click.run()).bounds(left + x, top + y, w, 20).build());
	}

	protected void footer() {
		button(label(parent == null ? "done" : "back"), 0, FOOTER, WIDTH, this::onClose);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		graphics.fill(left - 8, top - 7, left + WIDTH + 8, top + FOOTER + 28, 0x800B1016);
	}

	@Override
	public void onClose() { minecraft.gui.setScreen(parent); }
}
