package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.ActionSession;
import com.plortinus.comprehensibleinput.ActionLog;
import com.plortinus.comprehensibleinput.ActionLog.Status;
import com.plortinus.comprehensibleinput.AnkiCard;
import com.plortinus.comprehensibleinput.AnkiConnect;
import com.plortinus.comprehensibleinput.AnkiQueue;
import com.plortinus.comprehensibleinput.HotbarSelection;
import com.plortinus.comprehensibleinput.LearnerNarration;
import com.plortinus.comprehensibleinput.LearnerNarration.Observation;
import com.plortinus.comprehensibleinput.LearningLevel;
import com.plortinus.comprehensibleinput.LearningSettings;
import com.plortinus.comprehensibleinput.NarrationPace;
import com.plortinus.comprehensibleinput.NarrationScheduler;
import com.plortinus.comprehensibleinput.SentenceLibrary;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.OfflineSpeech;
import com.plortinus.comprehensibleinput.PackPreparation;
import com.plortinus.comprehensibleinput.PackagedSpeech;
import com.plortinus.comprehensibleinput.SpeechCache;
import com.plortinus.comprehensibleinput.SpeechTiming;
import com.plortinus.comprehensibleinput.SystemVoices;
import com.plortinus.comprehensibleinput.VoicePack;
import com.plortinus.comprehensibleinput.Vocabulary;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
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
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

public class ComprehensibleInputClient implements ClientModInitializer {
	final ActionLog history = new ActionLog(FabricLoader.getInstance().getConfigDir()
			.resolve("comprehensible-input/action-log.jsonl"));
	final List<AnkiCard> recent = new ArrayList<>();
	private final Map<String, Observation> observations = new HashMap<>();
	private final OfflineSpeech speech = new OfflineSpeech(new SpeechCache(FabricLoader.getInstance().getConfigDir()
			.resolve("comprehensible-input/speech")));
	final AnkiQueue anki = new AnkiQueue(FabricLoader.getInstance().getConfigDir()
			.resolve("comprehensible-input/anki.json"), new AnkiConnect(), speech);
	final LearningSettings learning = new LearningSettings(FabricLoader.getInstance().getConfigDir()
			.resolve("comprehensible-input/learning.json"));
	final ActionCaption caption = new ActionCaption(learning);
	List<Voice> voices = Voice.FALLBACK;
	Voice selectedVoice;
	private final SentenceLibrary library = SentenceLibrary.load();
	final Sentence previewLine = library.actions().get(Action.CHOPPING).getFirst();
	private final Map<Action, Sentence> previousLines = new EnumMap<>(Action.class);
	final Vocabulary vocabulary = new Vocabulary();
	final LearnerNarration narration = new LearnerNarration(library, vocabulary);
	private final NarrationScheduler scheduler = new NarrationScheduler();
	private long playingTicks;
	private long displayedTick, displayedId;
	// Only the latest new action can take over, never a backlog of old prompts.
	private record Replacement(long due, AnkiCard card, Observation observation, long id, boolean held) {}
	private Replacement replacement;
	private CompletableFuture<byte[]> preparingSwitch;
	final EnvironmentNarrator environment = new EnvironmentNarrator();
	final EnvironmentKeys environmentKeys = new EnvironmentKeys();
	private boolean manualReading;
	private boolean replaying;
	final PackPreparation offline = new PackPreparation(speech, new VoicePack(library, vocabulary));
	private List<Voice> installed = List.of();

	boolean canSynthesize(Voice choice) {
		return installed.stream().anyMatch(v -> v.name().equals(choice.name()));
	}
	private AnkiCard speaking;
	private AnkiCard displayed;
	private Observation displayedObservation;
	private final GearDetector gear = new GearDetector();
	private final ActionDetector detector = new ActionDetector();
	private CompletableFuture<List<Voice>> discovery;
	private SpeechSound voice;
	private final ActionSession session = new ActionSession();
	private final HotbarSelection hotbar = new HotbarSelection();
	private LocalPlayer previousPlayer;

	@Override
	public void onInitializeClient() {
		environmentKeys.register();
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> history.close());
		caption.position = CaptionPosition.load();
		refresh();
		PlayerBlockBreakEvents.AFTER.register((world, player, pos, before, blockEntity) -> {
			if (player instanceof ServerPlayer server && !player.isCreative() && !player.isSpectator()
					&& !world.getBlockState(pos).is(before.getBlock())) {
				ObjectEvents.removedPlant(server, before, () -> learning.level() == LearningLevel.BEGINNER);
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			replacement = null;
			recent.clear();
			observations.clear();
			vocabulary.reset();
			ObjectEvents.clear();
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
					button -> client.gui.setScreen(new LearningScreen(this, pause)))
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
		boolean jumped = ObjectEvents.pollJump(client.player);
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
			hotbar.reset();
			detector.reset();
			scheduler.reset();
			gear.reset();
			environment.reset();
			environmentKeys.reset();
			manualReading = false;
			replaying = false;
			caption.clear();
			speaking = null;
			replacement = null;
			displayedId = 0;
			displayed = null;
			displayedObservation = null;
			previousPlayer = client.player;
		}
		if (!client.isPaused()) caption.tick();
		if (client.player == null || client.level == null || client.gameMode == null
				|| client.isPaused() || client.gui.screen() != null || client.gui.overlay() != null) {
			speaking = null;
			replacement = null;
			detector.reset();
			hotbar.reset();
			environmentKeys.reset();
			ObjectEvents.keepLatest();
			return;
		}

		if (!caption.visible()) manualReading = false;
		// A learner may return to the game before a requested replay has finished.
		if (replaying && !client.getSoundManager().isActive(voice)) replaying = false;
		playingTicks++;
		if (environmentKeys.handle(client, this)) {
			replacement = null;
			hotbar.reset();
			ObjectEvents.keepLatest();
			return;
		}
		var armor = gear.changedArmor(client.player, vocabulary);
		boolean follow = learning.pace().followsActions(learning.level());
		boolean reading = follow && !manualReading && !replaying && caption.reading() && !automaticWord();
		session.reading(reading);
		var events = ObjectEvents.poll(vocabulary, follow, this::quietEvent);
		if (events.isEmpty() && armor != null) events = List.of(armor);
		updateHotbar(client, !events.isEmpty());
		boolean instant = false;
		for (var event : events) {
			// A burst can end on the same action it started with (close, open, close).
			// During the handoff let the sentence timer reject actual repeats. A debounce
			// on the event alone could lose that last close even though it never played.
			boolean direct = NarrationScheduler.direct(event.action());
			if (direct) replacement = null;
			if (!session.instant(event, follow) && !(direct && reading && learning.pace().adaptsToActions(learning.level()))) {
				quietEvent(event);
				continue;
			}
			// A player action gets the first chance. If it is understood or repeated, the pickup can speak.
			announceEvent(event, false);
			instant = true;
		}
		// Incidental pickups must not prevent a pending held action from being rechecked.
		if (instant && (replacement == null || !replacement.held())) {
			session.tick(null);
			switchIfReady(null, null);
			return;
		}
		Action action = detector.detect(client, learning.level() == LearningLevel.BEGINNER, jumped);
		Event fallback = GearDetector.active(client);
		if (!vocabulary.supports(fallback)) fallback = action == null ? fallback(client) : null;
		if (vocabulary.supports(fallback)) {
			if (session.tick(fallback.action(), fallback.object())) announceEvent(fallback, true);
			switchIfReady(fallback.action(), fallback);
		} else {
			boolean start = session.tick(action, null, learning.pace().quietMovement(learning.level(), action));
			if (start || replacement != null) {
				var state = ActionDetector.destroyTarget(client);
				var block = state == null ? null : ObjectEvents.block(Action.BREAK_BLOCK, state);
				if (start) announceCore(action, block);
				switchIfReady(action, block);
			}
		}
		boolean quiet = !caption.visible() && speaking == null && !client.player.isUsingItem()
				&& !client.gameMode.isDestroying() && client.player.isAlive()
				&& (voice == null || !client.getSoundManager().isActive(voice));
		Action change = environment.tick(client, quiet);
		if (change != null) announceCore(change, null);
	}

	private boolean automaticWord() {
		return !manualReading && !replaying && caption.visible() && caption.current().action() == Action.HOTBAR;
	}

	private void updateHotbar(Minecraft client, boolean hasEvent) {
		var player = client.player;
		if (learning.level() == LearningLevel.ORIGINAL || player.isSpectator() || !player.isAlive()) {
			hotbar.reset();
			if (automaticWord()) clearHotbarWord(client);
			return;
		}
		var inventory = player.getInventory();
		// One means an item identity here. The selected stack can contain any number of items.
		Event item = ObjectEvents.item(Action.HOTBAR, inventory.getSelectedItem(), 1);
		if (automaticWord() && (displayedObservation == null || !Objects.equals(displayedObservation.source(), item)))
			clearHotbarWord(client);
		boolean busy = hasEvent || replacement != null || manualReading || replaying
				|| player.isUsingItem() || client.gameMode.isDestroying()
				|| client.options.keyAttack.isDown() || client.options.keyUse.isDown();
		boolean wait = caption.reading() && !automaticWord()
				&& (caption.readingAge() < 20 || speaking != null || speechActive(client));
		var choice = hotbar.tick(inventory.getSelectedSlot(), item, busy, wait);
		if (choice == null || !vocabulary.supports(choice.item())) return;
		if (choice.quiet()) quietEvent(choice.item());
		else announceEvent(choice.item(), false);
	}

	private void clearHotbarWord(Minecraft client) {
		// A late system voice must never name the item in the previous slot.
		if (speaking != null || speechActive(client)) history.status(displayedId, Status.INTERRUPTED);
		caption.clear();
		stopVoice();
	}

	private boolean speechActive(Minecraft client) {
		return voice != null && client.getSoundManager().isActive(voice)
				&& (voice.speechTicks() == SpeechTiming.UNKNOWN || caption.readingAge() < voice.speechTicks());
	}

	private void announceCore(Action action, Event block) {
		var original = action.learnerMovement() ? narration.movement(action, learning.level()) : next(action);
		announceAvailable(new Observation(original, block), original, true);
	}

	private void quietEvent(Event event) {
		// A second confirmed click can be too close for another prompt. It is still an occurrence.
		var observation = new Observation(vocabulary.render(event, 0), event);
		var line = narration.describe(observation, learning.level());
		if (!learning.understood(line)) history.add(capture(line), observation, Status.QUIET);
	}

	private void announceEvent(Event event, boolean held) {
		var original = vocabulary.next(event, ThreadLocalRandom.current());
		// A target-only recording is preferable to a weapon-only fallback. Never mix audio and text.
		var backup = event.action() == Action.ATTACK ? vocabulary.render(event.withoutTool(), 1) : original;
		announceAvailable(new Observation(original, event), backup, held);
	}

	private void announceAvailable(Observation observation, Sentence backup, boolean held) {
		var line = narration.describe(observation, learning.level());
		if (learning.understood(line)) return;
		// At Beginner the graded sentence is the identity for speech, repeats, history
		// and Got it. A clip for a different wording must never change that identity.
		if (learning.level() != LearningLevel.BEGINNER && line.action() != Action.HOTBAR
				&& selectedVoice != null && !canSynthesize(selectedVoice)
				&& readingVoice(selectedVoice, line).bundledSuffix() == null
				&& (selectedVoice.forLine(backup).bundledSuffix() != null
					|| Voice.FALLBACK.getFirst().forLine(backup).bundledSuffix() != null)) {
			line = backup;
		}
		announce(line, observation, held);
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
		return remember(next(action));
	}

	private Sentence next(Action action) {
		Sentence line = library.next(action, previousLines.get(action), ThreadLocalRandom.current());
		previousLines.put(action, line);
		return line;
	}

	void announce(Sentence line) {
		announce(line, null, false);
	}

	private void announce(Sentence line, Observation observation, boolean held) {
		if (NarrationScheduler.direct(line.action())) replacement = null;
		if (learning.understood(line)) return;
		var level = learning.level();
		var current = caption.current();
		boolean combat = line.action() == Action.ATTACK && current != null && current.action() != Action.ATTACK;
		var decision = scheduler.decide(playingTicks, level, learning.pace(), line,
				observation == null ? null : observation.source(),
				manualReading || replaying, caption.reading() && !automaticWord(), combat);
		var card = capture(line);
		var shown = decision == NarrationScheduler.Decision.SHOW;
		long id = history.add(card, observation, shown ? Status.SHOWN : Status.QUIET);
		// Repeats and quiet movement stay searchable without changing the HUD or Y replay target.
		if (decision == NarrationScheduler.Decision.SKIP) return;
		remember(card, observation);
		if (shown) {
			present(card, observation, id);
		} else if (decision == NarrationScheduler.Decision.REPLACE) {
			int delay = NarrationScheduler.switchDelay(caption.readingAge(), held);
			replacement = new Replacement(playingTicks + delay, card, observation, id, held);
			if (delay == 0) switchIfReady(null, null);
			// A near-complete voice may leave time to prepare even after the initial guard.
			if (replacement != null && !card.voice().isEmpty() && card.suffix() == null
					&& (preparingSwitch == null || preparingSwitch.isDone())) {
				// Reserve at most one speech worker for advance preparation. A burst of
				// different targets must leave capacity for the one that actually wins.
				preparingSwitch = prepare(new Voice(card), line);
			}
		}
	}

	private void switchIfReady(Action current, Event source) {
		var next = replacement;
		if (next == null) return;
		var line = next.card().sentence();
		// A stopped or changed process cannot be narrated in the present tense.
		if (manualReading || replaying || learning.understood(line) || !learning.pace().adaptsToActions(learning.level())
				|| (next.held() && (line.action() != current || !Objects.equals(next.observation().source(), source)))) {
			replacement = null;
			return;
		}
		// If speech began while a held action was being verified, protect its first words too.
		if (playingTicks < next.due() || NarrationScheduler.switchDelay(caption.readingAge(), false) > 0) return;
		if (voice != null && voice.finishing(caption.readingAge())
				&& Minecraft.getInstance().getSoundManager().isActive(voice)) return;
		session.presented(line.action(), next.observation() == null ? null : next.observation().source());
		scheduler.replaced(playingTicks, line);
		history.status(next.id(), Status.SHOWN);
		present(next.card(), next.observation(), next.id());
	}

	boolean selectLevel(LearningLevel level) {
		if (learning.level() == level) return true;
		if (!learning.select(level)) return false;
		replacement = null;
		hotbar.reset();
		session.reset();
		scheduler.reset();
		manualReading = false;
		caption.clear();
		stopVoice();
		return true;
	}

	boolean selectPace(NarrationPace pace) {
		boolean modeChanged = learning.pace().mode() != pace.mode();
		boolean timingChanged = learning.pace().gapFor(learning.level()) != pace.gapFor(learning.level());
		if (!learning.setPace(pace)) return false;
		replacement = null;
		if (timingChanged || modeChanged) {
			session.reset();
			hotbar.reset();
			scheduler.reset();
		}
		if (modeChanged) {
			if (!manualReading) {
				caption.clear();
				stopVoice();
			}
		}
		return true;
	}

	boolean toggleUnderstood(Sentence line) {
		if (learning.understood(line)) return learning.restore(line.chinese());
		if (!learning.mark(line)) return false;
		scheduler.forget(line.chinese());
		if (caption.dismiss(line)) {
			manualReading = false;
			stopVoice();
		}
		return true;
	}

	private AnkiCard capture(Sentence line) {
		Voice captured = selectedVoice == null ? Voice.FALLBACK.getFirst() : selectedVoice;
		captured = readingVoice(captured, line);
		if (captured.bundledSuffix() == null && !canSynthesize(captured)) {
			Voice alternative = Voice.FALLBACK.getFirst().forLine(line);
			captured = alternative.bundledSuffix() != null ? alternative : new Voice("", null);
		}
		return new AnkiCard(line, captured.name(), captured.bundledSuffix(), null, captured.rate());
	}

	AnkiCard remember(Sentence line) {
		var card = capture(line);
		remember(card, null);
		history.add(card, null, Status.MANUAL);
		return card;
	}

	private void remember(AnkiCard card, Observation observation) {
		var id = card.sentence().id();
		recent.removeIf(item -> item.sentence().id().equals(id));
		if (observation == null) observations.remove(id);
		else observations.put(id, observation);
		recent.addFirst(card);
		if (recent.size() > 20) observations.remove(recent.removeLast().sentence().id());
	}

	Voice readingVoice(Voice choice, Sentence line) {
		return readingVoice(choice, line, learning.level());
	}

	Voice readingVoice(Voice choice, Sentence line, LearningLevel level) {
		if (level != LearningLevel.ORIGINAL) {
			Voice graded = choice.atRate(line, level.speechRate);
			if (graded.bundledSuffix() != null || canSynthesize(choice)) return graded;
			if (line.action() == Action.HOTBAR) {
				var fallback = Voice.FALLBACK.getFirst().atRate(line, level.speechRate);
				if (fallback.bundledSuffix() != null) return fallback;
			}
			if (level == LearningLevel.BEGINNER) return beginnerRecording(choice, line);
		}
		return choice.forLine(line);
	}

	// A different voice is useful only if it says exactly what is on screen.
	private static Voice beginnerRecording(Voice choice, Sentence line) {
		var sameVoice = choice.forLine(line);
		if (sameVoice.bundledSuffix() != null) return sameVoice;
		var yun = Voice.FALLBACK.getFirst();
		var slow = yun.atRate(line, LearningLevel.BEGINNER.speechRate);
		return slow.bundledSuffix() != null ? slow : yun.forLine(line);
	}

	private void stopVoice() {
		speaking = null;
		replaying = false;
		if (voice != null) {
			Minecraft.getInstance().getSoundManager().stop(voice);
			voice = null;
		}
	}

	AnkiCard currentOrLatest() {
		return caption.visible() ? displayed : recent.isEmpty() ? null : recent.getFirst();
	}

	Observation observation(AnkiCard card) {
		if (card == null) return null;
		// Two tools can yield the same beginner wording. Never take the tool from a later event.
		return card == displayed ? displayedObservation : observations.get(card.sentence().id());
	}

	boolean repeatReading() {
		var card = currentOrLatest();
		if (card == null) return false;
		requestReading(card);
		return true;
	}

	void requestReading(AnkiCard card) {
		manualReading = false;
		present(card, observation(card), 0);
		manualReading = true;
	}

	private void present(AnkiCard card, Observation observation, long id) {
		boolean switching = replacement != null && replacement.id() == id;
		replacement = null;
		if (displayedId != 0 && caption.reading() && displayed != card) {
			// Minecraft can keep the sound active for several ticks of silence after the last word.
			boolean audio = !replaying && speechActive(Minecraft.getInstance());
			history.status(displayedId, audio ? Status.INTERRUPTED : Status.REPLACED);
			if (switching && (audio || voice == null && !displayed.voice().isEmpty()))
				scheduler.missed(displayedTick, displayed.sentence());
		}
		// Invalidate outstanding synthesis before the caption changes, even for text-only prompts.
		stopVoice();
		displayedId = id;
		displayedObservation = observation;
		displayed = card;
		displayedTick = playingTicks;
		caption.show(card.sentence());
		speaking = card.voice().isEmpty() ? null : card;
		if (speaking == null) return;
		var preferred = new Voice(card);
		var line = card.sentence();
		var client = Minecraft.getInstance();
		// Async file reads never block a tick. Only the newest visible card can start audio.
		if (preferred.bundledSuffix() != null) {
			deliver(client, card, preferred, new byte[0]);
			return;
		}
		if (preferred.rate() != SystemVoices.NORMAL_RATE) {
			prepare(preferred, line).thenAccept(bytes -> client.execute(() -> {
				if (bytes != null) deliver(client, card, preferred, bytes);
				else {
					var yun = Voice.FALLBACK.getFirst();
					var backup = preferred.rate() == LearningLevel.BEGINNER.speechRate
							? beginnerRecording(new Voice(preferred.name(), null), line) : yun.forLine(line);
					deliver(client, card, backup, backup.bundledSuffix() != null ? new byte[0] : null);
				}
			}));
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
			if (line.coreAudio()) {
				client.execute(() -> deliver(client, card, yun, new byte[0]));
				return;
			}
			// A cold cache should not make the default narrator switch voices.
			if (preferred.name().equals(yun.name())) {
				requested.thenAccept(bytes -> client.execute(() -> deliver(client, card, preferred, bytes)));
				return;
			}
			var backup = yun.forLine(line);
			if (backup.bundledSuffix() != null) {
				client.execute(() -> deliver(client, card, backup, new byte[0]));
				return;
			}
			speech.lookup(yun.name(), line.chinese()).thenAccept(other -> {
				if (other != null) {
					client.execute(() -> deliver(client, card, backup, other));
				} else {
					requested.thenAccept(bytes -> client.execute(() -> deliver(client, card, preferred, bytes)));
				}
			});
		});
	}

	private void deliver(Minecraft client, AnkiCard card, Voice choice, byte[] bytes) {
		if (speaking != card) return;
		speaking = null;
		// Check at delivery time. A newer result may already be waiting, or a rapid
		// reversal may have cancelled that result and left this sentence current.
		if (replacement != null && !replacement.held()) return;
		if (bytes == null || !caption.visible() || client.player == null || client.isPaused()
				|| client.gui.screen() != null || client.gui.overlay() != null) return;
		if (!card.voice().equals(choice.name()) || card.rate() != choice.rate()
				|| !Objects.equals(card.suffix(), choice.bundledSuffix())) {
			// History, replay and Anki must refer to the voice the learner actually heard.
			displayed = new AnkiCard(card.sentence(), choice.name(), choice.bundledSuffix(), null, choice.rate());
			history.updateVoice(displayedId, displayed);
			for (int i = 0; i < recent.size(); i++) {
				if (recent.get(i) == card) recent.set(i, displayed);
			}
		}
		caption.extendForVoice(bytes.length);
		if (play(client, choice, card.sentence(), bytes) && displayedId != 0
				&& learning.pace().adaptsToActions(learning.level())) voice.measureSpeech(client);
	}

	void preload(Voice choice) {
		if (!choice.name().equals(offline.voice())) offline.pause();
		prepare(choice, previewLine);
	}

	CompletableFuture<byte[]> prepare(Voice choice, Sentence line) {
		if (choice.forLine(line).bundledSuffix() != null) return CompletableFuture.completedFuture(new byte[0]);
		if (Voice.PORTABLE) return CompletableFuture.completedFuture(null);
		return speech.prepare(choice.name(), line.chinese(), choice.rate());
	}

	void replay(Minecraft client, AnkiCard card, byte[] clip) {
		play(client, new Voice(card), card.sentence(), clip);
		replaying = true;
	}

	boolean play(Minecraft client, Voice choice, Sentence line, byte[] clip) {
		replaying = false;
		var sounds = client.getSoundManager();
		if (voice != null) sounds.stop(voice);
		voice = new SpeechSound(choice.forLine(line), line.id(), clip);
		return sounds.play(voice) == SoundEngine.PlayResult.STARTED;
	}
}
