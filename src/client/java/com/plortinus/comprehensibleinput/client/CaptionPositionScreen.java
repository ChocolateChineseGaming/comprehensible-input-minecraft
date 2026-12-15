package com.plortinus.comprehensibleinput.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class CaptionPositionScreen extends Screen {
	private final Screen parent;
	private final ActionCaption caption;
	private final ActionCaption preview;
	private boolean failed;

	CaptionPositionScreen(ComprehensibleInputClient mod, Screen parent) {
		super(Component.translatable("comprehensible-input.position"));
		this.parent = parent;
		caption = mod.caption;
		preview = new ActionCaption(mod.learning);
		preview.position = caption.position;
		var current = mod.currentOrLatest();
		preview.show(current == null ? mod.narration.sample(mod.learning.level()) : current.sentence());
	}

	@Override
	protected void init() {
		int left = width / 2 - 144;
		int y = (height - 58 - 82) / 2;
		var heading = failed ? Component.translatable("comprehensible-input.position_error") : title;
		addRenderableWidget(new StringWidget((width - font.width(heading)) / 2, y, font.width(heading), 14, heading, font));
		for (var pos : CaptionPosition.values()) {
			var name = Component.translatable("comprehensible-input.position." + pos.key());
			var label = pos == preview.position ? Component.literal("✓ ").append(name) : name;
			addRenderableWidget(Button.builder(label, b -> {
				preview.position = pos;
				failed = false;
				rebuildWidgets();
			}).bounds(left + pos.column * 97, y + (pos.bottom ? 39 : 16), 94, 20).build());
		}
		addRenderableWidget(Button.builder(Component.translatable("comprehensible-input.cancel"), b -> onClose())
				.bounds(left, y + 63, 142, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("comprehensible-input.done"), b -> {
			if (preview.position.save()) {
				caption.position = preview.position;
				onClose();
			} else {
				failed = true;
				rebuildWidgets();
			}
		}).bounds(left + 146, y + 63, 142, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		preview.render(graphics);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
