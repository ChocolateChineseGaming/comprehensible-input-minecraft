package com.plortinus.comprehensibleinput.client;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

final class VoiceScreen extends Screen {
	private final ComprehensibleInputClient mod;
	private StringWidget status;
	private int page;
	private boolean loading;
	private Voice pending;
	private boolean preview;
	private boolean saved = true;

	VoiceScreen(ComprehensibleInputClient mod) {
		super(Component.translatable("comprehensible-input.title"));
		this.mod = mod;
		mod.refresh();
	}

	private int rows() {
		return Math.clamp((height - 110) / 23, 1, 10);
	}

	@Override
	protected void init() {
		int left = width / 2 - 144;
		int y = (height - rows() * 23 - 98) / 2;
		addRenderableWidget(new StringWidget(0, y, width, 16, title, font));
		loading = mod.refreshing();
		status = addRenderableWidget(new StringWidget(0, y + 17, width, 14,
				loading ? label("loading") : current(), font));
		y += 36;
		int pages = Math.ceilDiv(mod.voices.size(), rows());
		page = Math.clamp(page, 0, pages - 1);
		if (!loading) {
			for (Voice voice : mod.voices.stream().skip((long) page * rows()).limit(rows()).toList()) {
				String mark = voice.equals(mod.selectedVoice) ? "✓ " : "";
				addRenderableWidget(Button.builder(Component.literal(mark + voice.name()), b -> choose(voice, false))
						.bounds(left, y, 212, 20).build());
				addRenderableWidget(Button.builder(label("preview"), b -> choose(voice, true))
						.bounds(left + 216, y, 72, 20).build());
				y += 23;
			}
		}
		y = (height + rows() * 23 - 98) / 2 + 40;
		addRenderableWidget(Button.builder(Component.literal("<"), b -> changePage(-1))
				.bounds(left, y, 32, 20).build()).active = !loading && page > 0;
		addRenderableWidget(new StringWidget(left + 32, y, 76, 20,
				Component.literal((page + 1) + " / " + pages), font));
		addRenderableWidget(Button.builder(Component.literal(">"), b -> changePage(1))
				.bounds(left + 108, y, 32, 20).build()).active = !loading && page + 1 < pages;
		addRenderableWidget(Button.builder(label("refresh"), b -> {
			pending = null;
			mod.refresh();
			rebuildWidgets();
		}).bounds(left + 148, y, 140, 20).build()).active = !loading;
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(left, y + 25, 288, 20).build());
	}

	private Component label(String key) {
		return Component.translatable("comprehensible-input." + key);
	}

	private Component current() {
		return Component.literal("✓ " + mod.selectedVoice.name() + "   ·   我在砍树。");
	}

	private void changePage(int delta) {
		page += delta;
		pending = null;
		rebuildWidgets();
	}

	private void choose(Voice voice, boolean preview) {
		this.preview = preview;
		pending = voice;
		if (!preview) {
			mod.selectedVoice = voice;
			saved = voice.save();
			rebuildWidgets();
		}
		mod.prepare(voice);
		status.setMessage(label("preparing"));
	}

	@Override
	public void tick() {
		if (loading && !mod.refreshing()) {
			page = mod.voices.indexOf(mod.selectedVoice) / rows();
			rebuildWidgets();
		}
		if (pending == null || !mod.prepare(pending).isDone()) return;
		byte[] clip = mod.prepare(pending).join();
		if (clip == null) {
			status.setMessage(label("failed"));
		} else {
			if (preview) mod.play(minecraft, pending, clip);
			status.setMessage(saved ? current() : label("unsaved"));
		}
		pending = null;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
