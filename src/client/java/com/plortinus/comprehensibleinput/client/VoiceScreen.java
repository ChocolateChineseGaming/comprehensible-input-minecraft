package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class VoiceScreen extends Screen {
	private final ComprehensibleInputClient mod;
	private final Screen parent;
	private StringWidget status;
	private Button prepare;
	private java.util.concurrent.CompletableFuture<byte[]> previewClip;
	private int page;
	private boolean loading;
	private Voice pending;
	private Sentence sample;
	private boolean preview;
	private boolean saved = true;

	VoiceScreen(ComprehensibleInputClient mod, Screen parent) {
		super(Component.translatable("comprehensible-input.title"));
		this.mod = mod;
		this.parent = parent;
		mod.refresh();
	}

	private boolean canPrepare() {
		return mod.canSynthesize(mod.selectedVoice)
				|| com.plortinus.comprehensibleinput.PackagedSpeech.voices().contains(mod.selectedVoice.name());
	}

	private int rows() {
		return Math.clamp((height - 110) / 23, 1, 10);
	}

	@Override
	protected void init() {
		int left = width / 2 - 144;
		int y = (height - rows() * 23 - 98) / 2;
		centeredLabel(y, 16, title);
		loading = mod.refreshing();
		status = centeredLabel(y + 17, 14, loading ? label("loading") : current());
		y += 36;
		int pages = Math.ceilDiv(mod.voices.size(), rows());
		page = Math.clamp(page, 0, pages - 1);
		if (!loading) {
			if (canPrepare() && !mod.selectedVoice.name().equals(mod.offline.voice())) {
				mod.offline.select(mod.selectedVoice.name(), mod.selectedVoice.bundledSuffix() != null);
			}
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
		Component pagesLabel = Component.literal((page + 1) + " / " + pages);
		addRenderableWidget(new StringWidget(left + 70 - font.width(pagesLabel) / 2, y, 76, 20, pagesLabel, font));
		addRenderableWidget(Button.builder(Component.literal(">"), b -> changePage(1))
				.bounds(left + 108, y, 32, 20).build()).active = !loading && page + 1 < pages;
		addRenderableWidget(Button.builder(label("refresh"), b -> {
			pending = null;
			mod.refresh();
			rebuildWidgets();
		}).bounds(left + 148, y, 140, 20).build()).active = !loading;
		prepare = null;
		if (!loading && canPrepare()) {
			prepare = addRenderableWidget(Button.builder(label("offlineCheck"), b -> {
				if (mod.offline.running()) mod.offline.pause();
				else mod.offline.start(mod.selectedVoice.bundledSuffix() != null);
				updateProgress();
			}).bounds(left, y + 25, 212, 20).build());
			updateProgress();
		}
		int offset = prepare == null ? 0 : 216;
		addRenderableWidget(Button.builder(label("back"), b -> onClose())
				.bounds(left + offset, y + 25, 288 - offset, 20).build());
	}

	private void updateProgress() {
		if (prepare == null) return;
		var pack = mod.offline;
		prepare.active = !pack.checking() && !pack.complete();
		String key = pack.checking() ? "offlineCheck" : pack.running() ? "offlinePause"
				: pack.complete() ? "offlineReady" : pack.failed() > 0 ? "offlineRetry" : "offlinePrepare";
		prepare.setMessage(Component.translatable("comprehensible-input." + key, pack.ready(), pack.total()));
	}

	private StringWidget centeredLabel(int y, int height, Component text) {
		int w = Math.min(width - 16, font.width(text));
		return addRenderableWidget(new StringWidget((width - w) / 2, y, w, height, text, font));
	}

	private void setStatus(Component text) {
		int w = Math.min(width - 16, font.width(text));
		status.setMessage(text);
		status.setWidth(w);
		status.setX((width - w) / 2);
	}

	private Component label(String key) {
		return Component.translatable("comprehensible-input." + key);
	}

	private Component current() {
		return Component.literal("✓ " + mod.selectedVoice.name() + "   ·   " + example(mod.selectedVoice).chinese());
	}

	private Sentence example(Voice voice) {
		var sample = mod.narration.sample(mod.learning.level());
		var reading = mod.readingVoice(voice, sample);
		return mod.canSynthesize(voice) || reading.name().equals(voice.name()) && reading.bundledSuffix() != null
				? sample : mod.previewLine;
	}

	private void changePage(int delta) {
		page += delta;
		pending = null;
		rebuildWidgets();
	}

	private void choose(Voice voice, boolean preview) {
		this.preview = preview;
		sample = example(voice);
		pending = mod.readingVoice(voice, sample);
		if (!preview) {
			if (!voice.equals(mod.selectedVoice)) mod.offline.pause();
			mod.selectedVoice = voice;
			saved = voice.save();
			rebuildWidgets();
		}
		previewClip = mod.prepare(pending, sample);
		setStatus(label("preparing"));
	}

	@Override
	public void tick() {
		if (loading && !mod.refreshing()) {
			if (canPrepare()) mod.offline.select(mod.selectedVoice.name(), mod.selectedVoice.bundledSuffix() != null);
			page = mod.voices.indexOf(mod.selectedVoice) / rows();
			rebuildWidgets();
		}
		updateProgress();
		if (pending == null || !previewClip.isDone()) return;
		byte[] clip = previewClip.join();
		if (clip == null) {
			setStatus(label("failed"));
		} else {
			if (preview) mod.play(minecraft, pending, sample, clip);
			setStatus(saved ? current() : label("unsaved"));
		}
		pending = null;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
