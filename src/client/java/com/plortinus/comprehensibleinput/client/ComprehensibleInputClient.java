package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.ActionSession;
import com.plortinus.comprehensibleinput.AnkiCard;
import com.plortinus.comprehensibleinput.AnkiConnect;
import com.plortinus.comprehensibleinput.AnkiQueue;
import com.plortinus.comprehensibleinput.SentenceLibrary;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.OfflineSpeech;
import com.plortinus.comprehensibleinput.PackPreparation;
import com.plortinus.comprehensibleinput.PackagedSpeech;
import com.plortinus.comprehensibleinput.SpeechCache;
import com.plortinus.comprehensibleinput.VoicePack;
import com.plortinus.comprehensibleinput.Vocabulary;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public class ComprehensibleInputClient implements ClientModInitializer {
	final List<AnkiCard> recent = new ArrayList<>();
	private final OfflineSpeech speech = new OfflineSpeech(new SpeechCache(FabricLoader.getInstance().getConfigDir()
			.resolve("comprehensible-input/speech")));
	final AnkiQueue anki = new AnkiQueue(FabricLoader.getInstance().getConfigDir()
			.resolve("comprehensible-input/anki.json"), new AnkiConnect(), speech);
	final ActionCaption caption = new ActionCaption();
	List<Voice> voices = Voice.FALLBACK;
	Voice selectedVoice;
	private final SentenceLibrary library = SentenceLibrary.load();
	final Sentence previewLine = library.actions().get(Action.CHOPPING).getFirst();
	private final Map<Action, Sentence> previousLines = new EnumMap<>(Action.class);
	final Vocabulary vocabulary = new Vocabulary();
	final EnvironmentNarrator environment = new EnvironmentNarrator();
	private final EnvironmentKeys environmentKeys = new EnvironmentKeys();
	private boolean manualReading;
	final PackPreparation offline = new PackPreparation(speech, new VoicePack(library, vocabulary));
	private List<Voice> installed = List.of();

	boolean canSynthesize(Voice choice) {
		return installed.stream().anyMatch(v -> v.name().equals(choice.name()));
	}
	private AnkiCard speaking;
	private final GearDetector gear = new GearDetector();
	private final ActionDetector detector = new ActionDetector();
	private CompletableFuture<List<Voice>> discovery;
	private SoundInstance voice;
	private final ActionSession session = new ActionSession();
	private LocalPlayer previousPlayer;

	@Override
	public void onInitializeClient() {
		environmentKeys.register();
		caption.position = CaptionPosition.load();
		refresh();
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			recent.clear();
			vocabulary.reset();
			ObjectEvents.poll(vocabulary);
			speaking = null;
			previousLines.clear();
		});
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!(screen instanceof PauseScreen pause) || !pause.showsPauseMenu()) return;

			var widgets = Screens.getWidgets(pause);
			int y = widgets.stream().mapToInt(AbstractWidget::getBottom).max().orElse(0) + 4;
			// Custom server menus can leave too little space below the last row.
			if (y + 20 > height) y = 6;
			widgets.add(Button.builder(Component.translatable("comprehensible-input.mandarin"),
					button -> client.gui.setScreen(new MandarinScreen(this, pause)))
					.bounds(width / 2 - 102, y, 204, 20).build());
		});
		HudElementRegistry.attachElementBefore(VanillaHudElements.OVERLAY_MESSAGE,
				Identifier.fromNamespaceAndPath("comprehensible-input", "caption"), caption::draw);
		ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
	}

	void refresh() {
		discovery = Voice.discover();
	}

	boolean refreshing() {
		return discovery != null;
	}

	private void onTick(Minecraft client) {
		if (refreshing() && discovery.isDone()) {
			installed = discovery.join();
			discovery = null;
			var available = new ArrayList<>(installed.isEmpty() ? Voice.FALLBACK : installed);
			for (String name : PackagedSpeech.voices()) {
				if (available.stream().noneMatch(v -> v.name().equals(name))) {
					available.add(Voice.FALLBACK.stream().filter(v -> v.name().equals(name)).findFirst().orElse(new Voice(name, null)));
				}
			}
			voices = List.copyOf(available);
			if (selectedVoice == null || !voices.contains(selectedVoice)) {
				selectedVoice = Voice.load(voices);
			}
			preload(selectedVoice);
		}
		offline.tick();
		if (speaking != null && !caption.visible()) speaking = null;
		if (client.player != previousPlayer) {
			session.reset();
			gear.reset();
			environment.reset();
			environmentKeys.reset();
			manualReading = false;
			caption.clear();
			speaking = null;
			previousPlayer = client.player;
		}
		if (!client.isPaused()) caption.tick();
		if (client.player == null || client.level == null || client.gameMode == null
				|| client.isPaused() || client.gui.screen() != null || client.gui.overlay() != null) {
			speaking = null;
			environmentKeys.reset();
			return;
		}

		if (!caption.visible()) manualReading = false;
		if (environmentKeys.handle(client, this)) {
			return;
		}
		var armor = gear.changedArmor(client.player, vocabulary);
		var event = ObjectEvents.poll(vocabulary);
		if (event == null) event = armor;
		if (vocabulary.supports(event) && session.instant(event)) {
			session.tick(null);
			present(remember(event));
			return;
		}
		Action action = detector.detect(client);
		Event fallback = GearDetector.active(client);
		if (!vocabulary.supports(fallback)) fallback = action == null ? fallback(client) : null;
		if (vocabulary.supports(fallback)) {
			if (session.tick(fallback.action(), fallback.object())) present(remember(fallback));
		} else if (session.tick(action)) {
			present(remember(action));
		}
		boolean quiet = !caption.visible() && speaking == null && !client.player.isUsingItem()
				&& !client.gameMode.isDestroying() && client.player.isAlive()
				&& (voice == null || !client.getSoundManager().isActive(voice));
		Action change = environment.tick(client, quiet);
		if (change != null) present(remember(change));
	}

	private Event fallback(Minecraft client) {
		var player = client.player;
		if (player.isSpectator()) return null;
		if (player.isUsingItem()) {
			return switch (player.getUseItem().getUseAnimation()) {
				case EAT -> ObjectEvents.item(Action.EAT, player.getUseItem(), 1);
				case DRINK -> ObjectEvents.item(Action.DRINK, player.getUseItem(), 1);
				default -> null;
			};
		}
		var target = ActionDetector.destroyTarget(client);
		return target == null ? null : ObjectEvents.block(Action.BREAK_BLOCK, target);
	}

	AnkiCard remember(Event event) {
		return remember(vocabulary.next(event, ThreadLocalRandom.current()));
	}

	AnkiCard remember(Action action) {
		Sentence line = library.next(action, previousLines.get(action), ThreadLocalRandom.current());
		previousLines.put(action, line);
		return remember(line);
	}

	AnkiCard remember(Sentence line) {
		Voice captured = selectedVoice == null ? Voice.FALLBACK.getFirst() : selectedVoice;
		captured = captured.forLine(line);
		if (captured.bundledSuffix() == null && !canSynthesize(captured)) {
			Voice alternative = Voice.FALLBACK.getFirst().forLine(line);
			captured = alternative.bundledSuffix() != null ? alternative : new Voice("", null);
		}
		var card = new AnkiCard(line, captured.name(), captured.bundledSuffix(), null);
		recent.removeIf(item -> item.sentence().id().equals(line.id()));
		recent.addFirst(card);
		if (recent.size() > 20) recent.removeLast();
		return card;
	}

	void requestReading(AnkiCard card) {
		if (voice != null) {
			Minecraft.getInstance().getSoundManager().stop(voice);
			voice = null;
		}
		manualReading = false;
		present(card);
		manualReading = true;
	}

	private void present(AnkiCard card) {
		// Still add simultaneous gameplay to history while the requested answer is visible.
		if (manualReading) return;
		caption.show(card.sentence());
		speaking = card.voice().isEmpty() ? null : card;
		if (speaking == null) return;
		var preferred = new Voice(card.voice(), card.suffix());
		var line = card.sentence();
		var client = Minecraft.getInstance();
		// Async file reads never block a tick. Only the newest visible card can start audio.
		if (preferred.bundledSuffix() != null) {
			deliver(client, card, preferred, new byte[0]);
			return;
		}
		speech.lookup(preferred.name(), line.chinese()).thenAccept(pcm -> {
			if (pcm != null) {
				client.execute(() -> deliver(client, card, preferred, pcm));
				return;
			}
			// Cache the preferred voice for next time, even if a recording can play now.
			var requested = prepare(preferred, line);
			var yun = Voice.FALLBACK.getFirst();
			if (!line.action().generated) {
				client.execute(() -> deliver(client, card, yun, new byte[0]));
				return;
			}
			String alternate = preferred.name().equals(yun.name()) ? "Han (Premium)" : yun.name();
			var backup = new Voice(alternate, null).forLine(line);
			if (backup.bundledSuffix() != null) {
				client.execute(() -> deliver(client, card, backup, new byte[0]));
				return;
			}
			speech.lookup(alternate, line.chinese()).thenAccept(other -> {
				if (other != null) {
					client.execute(() -> deliver(client, card, new Voice(alternate, null), other));
				} else {
					requested.thenAccept(bytes -> client.execute(() -> deliver(client, card, preferred, bytes)));
				}
			});
		});
	}

	private void deliver(Minecraft client, AnkiCard card, Voice choice, byte[] bytes) {
		if (speaking != card) return;
		speaking = null;
		if (bytes == null || !caption.visible() || client.player == null || client.isPaused()
				|| client.gui.screen() != null || client.gui.overlay() != null) return;
		if (!card.voice().equals(choice.name())) {
			// History, replay and Anki must refer to the voice the learner actually heard.
			int index = recent.indexOf(card);
			if (index >= 0) recent.set(index, new AnkiCard(card.sentence(), choice.name(), choice.bundledSuffix(), null));
		}
		play(client, choice, card.sentence(), bytes);
	}

	void preload(Voice choice) {
		if (!choice.name().equals(offline.voice())) offline.pause();
		prepare(choice, previewLine);
	}

	CompletableFuture<byte[]> prepare(Voice choice, Sentence line) {
		if (choice.forLine(line).bundledSuffix() != null) return CompletableFuture.completedFuture(new byte[0]);
		return speech.prepare(choice.name(), line.chinese());
	}

	void play(Minecraft client, Voice choice, Sentence line, byte[] clip) {
		var sounds = client.getSoundManager();
		if (voice != null) sounds.stop(voice);
		voice = new SpeechSound(choice.forLine(line), line.id(), clip);
		sounds.play(voice);
	}
}
