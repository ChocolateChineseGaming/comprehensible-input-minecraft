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
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.InBedChatScreen;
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
	private record Replacement(long observed, long due, AnkiCard card, Observation observation, long id,
			boolean held, boolean afterWord) {
		boolean expired(long now, Action previous) {
			// Limit a burst of armor changes, never the first piece after a different action.
			return previous.equipping() && card.sentence().action().equipping() && now - observed > 10;
		}
	}
	private Replacement replacement;
	private CompletableFuture<byte[]> preparingSwitch;
	private CompletableFuture<byte[]> preparingDrop;
	private Event nearbyDrop;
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
	private final MenuTracker menus = new MenuTracker();
	private final SurvivalTracker survival = new SurvivalTracker();
	private final PlayerStateTracker playerStates = new PlayerStateTracker();
	private final VehicleTracker vehicles = new VehicleTracker();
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
				ObjectEvents.removedBlock(server, before, learning::level);
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			playerStates.reset();
			nearbyDrop = null;
			replacement = null;
			recent.clear();
			observations.clear();
			vocabulary.reset();
			ObjectEvents.clear();
			speaking = null;
			previousLines.clear();
		});
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (MenuTracker.readable(screen) || screen instanceof InBedChatScreen) {
				ScreenEvents.afterExtract(screen).register((ignored, graphics) -> caption.drawMenu(graphics));
				return;
			}
			if (screen instanceof DeathScreen) {
				ScreenEvents.afterExtract(screen).register((ignored, graphics) -> caption.drawDeath(graphics));
				return;
			}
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
			var available = new ArrayList<>(Voice.PORTABLE || installed.isEmpty() ? Voice.FALLBACK : installed);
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
		boolean changed = client.player != previousPlayer;
		// With immediate respawn a new LocalPlayer can arrive a single tick after death.
		// Only the voice handoff waits. The player can already move and interact.
		boolean finishingDeath = caption.showingDeath() && !manualReading
				&& client.player != null && !client.player.isSpectator()
				&& NarrationScheduler.switchDelay(caption.readingAge(), false) > 0;
		if (changed) {
			session.reset();
			hotbar.reset();
			detector.reset();
			scheduler.reset();
			gear.reset();
			menus.reset();
			survival.reset();
			environment.reset();
			environmentKeys.reset();
			manualReading = false;
			replaying = false;
			replacement = null;
			if (!finishingDeath || !playerStates.died()) {
				caption.clear();
				speaking = null;
				displayedId = 0;
				displayed = null;
				displayedObservation = null;
			}
			previousPlayer = client.player;
		}
		if (!MenuTracker.paused(client)) caption.tick();
		if (!caption.visible()) manualReading = false;
		if (replaying && !client.getSoundManager().isActive(voice)) replaying = false;
		boolean playing = client.player != null && client.level != null && client.gameMode != null
				&& !client.isPaused() && client.gui.screen() == null && client.gui.overlay() == null;
		boolean deathScreen = client.gui.screen() instanceof DeathScreen;
		boolean menu = client.player != null && client.player.isAlive() && !client.player.isSpectator()
				&& !MenuTracker.paused(client) && client.gui.overlay() == null && MenuTracker.readable(client.gui.screen());
		if (client.player != null && client.player.isAlive() && (playing || menu)) playingTicks++;
		var closedStorage = menus.tick(client, playing);
		if (playing) survival.tick(client.player);
		else survival.reset();
		var vehicleChange = vehicles.tick(client.player, playing, changed);
		if (vehicles.changed()) {
			replacement = null;
			// Retire the stale riding card immediately. While following actions, an
			// audible line can finish, or hand off normally to a confirmed dismount.
			if (!manualReading && !replaying && caption.visible() && caption.current().action().vehicleRelated()) {
				if (playing && learning.pace().adaptsToActions(learning.level()) && speechActive(client))
					withdrawLabel();
				else retireAutomatic(client);
			}
		}
		var transition = playerStates.tick(client.player, changed, deathScreen, playing && !finishingDeath);
		if (transition != null) {
			if (transition == Action.DEATH) ObjectEvents.clear();
			if (transition == Action.RESPAWN && caption.showingDeath()) caption.clear();
			var line = transition.fixed() ? LearnerNarration.fact(transition, learning.level())
					: LearnerNarration.playerState(transition);
			var observation = new Observation(line, null);
			if (!playing && transition == Action.HURT) quietObservation(observation);
			else announce(line, observation, false);
		}
		if (!playing || !client.player.isAlive()) {
			if (menu) {
				if (replacement != null && !replacement.card().sentence().action().inMenu()) replacement = null;
				Event result = null;
				for (Event event; (event = ObjectEvents.takeMenu()) != null;) {
					if (!vocabulary.supports(event) || quietRepeatedDrop(event)) continue;
					menus.opened(event);
					if (result != null) quietEvent(result);
					result = event;
				}
				processFacts(result != null, true);
				if (result != null) announceEvent(result, false);
				switchIfReady(null, null);
			} else {
				if (client.gui.screen() instanceof InBedChatScreen) rememberFacts();
				else ObjectEvents.clearFacts();
				if (replacement != null && !(client.gui.screen() instanceof InBedChatScreen
						&& replacement.card().sentence().action().sleeping())) replacement = null;
				if (replacement != null) {
					playingTicks++;
					switchIfReady(null, null);
				}
			}
			if (!caption.visible() || !allowsReading(client, caption.current().action())) speaking = null;
			detector.reset();
			hotbar.reset();
			environmentKeys.reset();
			ObjectEvents.keepLatest(vocabulary, this::quietEvent);
			return;
		}

		if (environmentKeys.handle(client, this)) {
			rememberFacts();
			replacement = null;
			hotbar.reset();
			ObjectEvents.keepLatest(vocabulary, this::quietEvent);
			return;
		}
		if (transition != null || finishingDeath) {
			rememberFacts();
			return;
		}
		if (playingTicks % 10 == 0) prepareNearbyDrop(client);
		checkBlockTarget(client);
		if (!manualReading && !replaying && caption.visible()) {
			var action = caption.current().action();
			if (action == Action.DIVE && !client.player.isUnderWater()
					|| (action == Action.SWIM || action == Action.WADE) && !client.player.isInWater()) withdrawLabel();
		}
		var armor = gear.changedArmor(client.player, vocabulary, this::quietEvent);
		boolean follow = learning.pace().followsActions(learning.level());
		boolean reading = follow && !manualReading && !replaying && caption.reading() && !automaticWord();
		session.reading(reading);
		var events = ObjectEvents.poll(vocabulary, follow, this::quietEvent);
		boolean other = !events.isEmpty() || armor != null || vehicleChange != null;
		boolean outcome = processFacts(other, false);
		if (vocabulary.supports(closedStorage)) {
			if (other || outcome || replacement != null) quietEvent(closedStorage);
			else announceEvent(closedStorage, false);
		}
		if (vehicleChange != null) {
			var line = LearnerNarration.vehicleChange(vehicleChange, learning.level());
			announce(line, new Observation(line, null), false);
			events.forEach(this::quietEvent);
			if (armor != null) quietEvent(armor);
			updateHotbar(client, true);
			session.tick(null);
			switchIfReady(null, null);
			return;
		}
		if (armor != null) {
			if (events.isEmpty()) events = List.of(armor);
			else if (events.getFirst().action() == Action.PICKUP) events = List.of(armor, events.getFirst());
			else quietEvent(armor);
		}
		updateHotbar(client, outcome || !events.isEmpty());
		boolean instant = outcome;
		for (var event : events) {
			// Check before a direct action can cancel a pending sentence.
			if (quietRepeatedDrop(event)) continue;
			if ((event.action().finishedBlock() || event.action() == Action.PICK_FLOWER) && alreadyDescribed(event)) {
				// The same swing need not be read twice. Its actual outcome remains in History.
				quietEvent(event);
				continue;
			}
			// A burst can end on the same action it started with (close, open, close).
			// During the handoff let the sentence timer reject actual repeats. A debounce
			// on the event alone could lose that last close even though it never played.
			boolean direct = NarrationScheduler.direct(event.action());
			if (direct) replacement = null;
			if (event.action() != Action.DROP && !session.instant(event, follow)
					&& !(direct && reading && learning.pace().adaptsToActions(learning.level()))) {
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
		boolean quiet = action == null && !caption.visible() && speaking == null && !client.player.isUsingItem()
				&& !client.gameMode.isDestroying() && client.player.isAlive()
				&& (voice == null || !client.getSoundManager().isActive(voice));
		Action change = environment.tick(client, quiet);
		if (change != null) announceCore(change, null);
	}

	private boolean alreadyDescribed(Event result) {
		if (displayedObservation == null || !caption.visible()) return false;
		var source = displayedObservation.source();
		return source != null && source.action().breakingBlock() && source.object().equals(result.object());
	}

	private void rememberFacts() {
		ObjectEvents.takeFacts(this::quietEvent).forEach((action, source) ->
				quietObservation(new Observation(LearnerNarration.fact(action, learning.level(), source), source)));
	}

	// Resolve simultaneous outcomes once per tick. The strongest direct observation wins,
	// e.g. a fish over a reel, a trade over opening the window, a result over a closing key.
	private boolean processFacts(boolean other, boolean menu) {
		var facts = ObjectEvents.takeFacts(this::quietEvent);
		Action selected = null;
		int priority = 0;
		for (Action action : facts.keySet()) {
			menus.observed(action);
			if (menu && !action.inMenu()) continue;
			int rank = action.incidental() ? 1 : action.opening() ? 2 : 3;
			if (action == Action.CATCH_FISH || action == Action.TRADE) rank = 4;
			if (action == Action.SPEAR_HIT) rank = 5;
			if (action == Action.GAIN_XP && facts.containsKey(Action.GAIN_LEVEL)) continue;
			if (rank >= priority && (!other || rank > 2) && (rank > 1 || replacement == null)) {
				selected = action;
				priority = rank;
			}
		}
		for (var entry : facts.entrySet()) {
			Action action = entry.getKey();
			var line = LearnerNarration.fact(action, learning.level(), entry.getValue());
			var observation = new Observation(line, entry.getValue());
			if (action == selected) announce(line, observation, false);
			else quietObservation(observation);
		}
		return selected != null && priority > 1;
	}

	private void prepareNearbyDrop(Minecraft client) {
		if (selectedVoice == null || installed.isEmpty() || learning.level() == LearningLevel.ORIGINAL
				|| learning.voiceVolume() == 0 || learning.pace().mode() == NarrationPace.Mode.ON_DEMAND
				|| client.player.isSpectator() || manualReading || replaying || offline.running()
				|| (preparingDrop != null && !preparingDrop.isDone())) return;
		var drop = ObjectEvents.nearbyDrop(client);
		if (Objects.equals(drop, nearbyDrop)) return;
		nearbyDrop = drop;
		if (!vocabulary.supports(drop)) return;
		var line = narration.event(drop, learning.level(), vocabulary.render(drop, 0));
		if (learning.understood(line)) return;
		var choice = readingVoice(selectedVoice, line);
		if (choice.bundledSuffix() != null || !canSynthesize(choice)) return;
		// One background job at a time. Never issue a prompt, update the log,
		// or reserve a playback slot on the basis of proximity.
		preparingDrop = speech.prepareOffline(choice.name(), new VoicePack.Reading(line.chinese(), choice.rate()));
	}

	private void checkBlockTarget(Minecraft client) {
		if (manualReading || replaying || !caption.visible() || displayedObservation == null
				|| learning.level() == LearningLevel.ORIGINAL) return;
		var before = displayedObservation.source();
		if (before == null || !before.action().breakingBlock()) return;
		// Looking around is harmless. Only a confirmed break in progress can
		// contradict the old target, even if the new sentence is already known.
		var target = ActionDetector.destroyTarget(client);
		var block = target == null ? null : ObjectEvents.block(Action.BREAK_BLOCK, target);
		if (block != null && !before.object().equals(block.object())) withdrawLabel();
	}

	private void withdrawLabel() {
		if (caption.reading()) history.status(displayedId, speaking == null ? Status.REPLACED : Status.INTERRUPTED);
		speaking = null;
		caption.withdraw();
	}

	private boolean automaticWord() {
		return !manualReading && !replaying && (caption.visible() || caption.reading())
				&& displayed != null && displayed.sentence().action() == Action.HOTBAR;
	}

	private int wordDelay() {
		return voice != null && automaticWord() ? NarrationScheduler.wordDelay(caption.readingAge(), voice.speechTicks()) : 0;
	}

	private void updateHotbar(Minecraft client, boolean hasEvent) {
		var player = client.player;
		if (learning.level() == LearningLevel.ORIGINAL || player.isSpectator() || !player.isAlive()) {
			hotbar.reset();
			if (automaticWord()) retireAutomatic(client);
			return;
		}
		var inventory = player.getInventory();
		// One means an item identity here. The selected stack can contain any number of items.
		Event item = ObjectEvents.item(Action.HOTBAR, inventory.getSelectedItem(), 1);
		if (caption.visible() && automaticWord() && (displayedObservation == null || !Objects.equals(displayedObservation.source(), item))) {
			// Remove the label at once. If a short noun is already audible, let its
			// last syllable finish while scrolling. Never start a late synthesis.
			if (wordDelay() > 0) withdrawLabel();
			else retireAutomatic(client);
		}
		boolean busy = hasEvent || replacement != null || manualReading || replaying
				|| player.isUsingItem() || client.gameMode.isDestroying()
				|| client.options.keyAttack.isDown() || client.options.keyUse.isDown();
		boolean wait = wordDelay() > 0 || caption.reading() && !automaticWord()
				&& (caption.readingAge() < 20 || speaking != null || speechActive(client));
		var choice = hotbar.tick(inventory.getSelectedSlot(), item, busy, wait,
				learning.pace().mode() != NarrationPace.Mode.ON_DEMAND && learning.voiceVolume() > 0);
		if (choice == null || !vocabulary.supports(choice.item())) return;
		if (choice.quiet()) quietEvent(choice.item());
		else announceEvent(choice.item(), false);
	}

	private void retireAutomatic(Minecraft client) {
		// Invalidate outstanding synthesis even when the new context is silent.
		if (caption.reading()) history.status(displayedId,
				speaking != null || speechActive(client) ? Status.INTERRUPTED : Status.REPLACED);
		caption.clear();
		stopVoice();
	}

	private boolean speechActive(Minecraft client) {
		return voice != null && client.getSoundManager().isActive(voice)
				&& (voice.speechTicks() == SpeechTiming.UNKNOWN || caption.readingAge() < voice.speechTicks());
	}

	private boolean retryHeld(Action action, Event source) {
		if (session.heldEntry() == 0) return false;
		var entry = history.entry(session.heldEntry());
		if (entry == null || entry.status() != Status.QUIET || entry.level() != learning.level()
				|| entry.card().sentence().action() != action || entry.observation() == null
				|| !Objects.equals(entry.observation().source(), source)) return false;
		// Keep the exact original wording, even if another paraphrase is available.
		announce(entry.card().sentence(), entry.observation(), true, entry);
		return true;
	}

	private void announceCore(Action action, Event block) {
		if (retryHeld(action, block)) return;
		var original = action.learnerMovement() ? narration.movement(action, learning.level()) : next(action);
		announceAvailable(new Observation(original, block), original, true);
	}

	private boolean quietRepeatedDrop(Event event) {
		if (event.action() != Action.DROP || session.firstDrop(playingTicks)) return false;
		quietEvent(event);
		return true;
	}

	private void quietEvent(Event event) {
		// A second confirmed click can be too close for another prompt. It is still an occurrence.
		if (event.action().fixed())
			quietObservation(new Observation(LearnerNarration.fact(event.action(), learning.level(), event), event));
		else if (vocabulary.supports(event)) quietObservation(new Observation(vocabulary.render(event, 0), event));
	}

	private void quietObservation(Observation observation) {
		var line = narration.describe(observation, learning.level());
		if (!learning.understood(line)) history.add(capture(line), observation, Status.QUIET, learning.level());
	}

	private void announceEvent(Event event, boolean held) {
		if (held && retryHeld(event.action(), event)) return;
		var original = vocabulary.next(event, ThreadLocalRandom.current());
		// A target-only recording is preferable to a weapon-only fallback. Never mix audio and text.
		var backup = event.action() == Action.ATTACK ? vocabulary.render(event.withoutTool(), 1) : original;
		announceAvailable(new Observation(original, event), backup, held);
	}

	private void announceAvailable(Observation observation, Sentence backup, boolean held) {
		var line = narration.describe(observation, learning.level());
		if (learning.understood(line)) return;
		// Both learning levels keep the observed words even if no voice exists for them.
		if (learning.level() == LearningLevel.ORIGINAL && line.action() != Action.HOTBAR
				&& selectedVoice != null && !canSynthesize(selectedVoice)
				&& !available(readingVoice(selectedVoice, line))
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
		var line = next(action);
		return remember(switch (action) {
			case TIME_EARLY, TIME_MORNING, TIME_FORENOON, TIME_NOON, TIME_AFTERNOON, TIME_EVENING, TIME_NIGHT,
					FOOD_FULL, FOOD_PARTIAL, FOOD_LOW, FOOD_EMPTY -> narration.core(line, null, learning.level());
			default -> line;
		});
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
		announce(line, observation, held, null);
	}

	private void announce(Sentence line, Observation observation, boolean held, ActionLog.Entry pending) {
		if (NarrationScheduler.direct(line.action()) && !line.action().playerState()) replacement = null;
		if (learning.understood(line)) return;
		var level = learning.level();
		var current = caption.current();
		boolean combat = line.action().melee() && current != null && !current.action().melee();
		int wordDelay = learning.pace().adaptsToActions(level) && NarrationScheduler.direct(line.action())
				? wordDelay() : 0;
		// In Practice the first result must remain audible even when a fast crafter
		// takes it before the screen-opening caption expires. Respect explicit reading time.
		boolean practiceResult = learning.pace().mode() == NarrationPace.Mode.PRACTICE
				&& learning.pace().readingSeconds() == 0 && current != null && current.action().opening()
				&& line.action().inMenu() && !line.action().opening();
		// The HUD disappears behind a real menu. An automatic time or weather
		// report should not use up the only opportunity to describe opening it.
		boolean replaceAmbient = current != null && current.action().environment() && line.action().opening()
				&& learning.pace().adaptsToActions(level) && replacement == null;
		var decision = scheduler.decide(playingTicks, level, learning.pace(), line,
				observation == null ? null : observation.source(),
				manualReading || replaying, wordDelay > 0 || caption.reading() && !automaticWord()
						&& !practiceResult && !replaceAmbient, combat, current == null ? null : current.action());
		var card = pending == null ? capture(line) : pending.card();
		var shown = decision == NarrationScheduler.Decision.SHOW;
		long id = pending == null ? history.add(card, observation, shown ? Status.SHOWN : Status.QUIET, level) : pending.id();
		if (pending != null && shown) history.status(id, Status.SHOWN);
		if (held && !shown) session.notedWhileReading(line.action(), id);
		// Repeats and quiet movement stay searchable without changing the HUD or Y replay target.
		if (decision == NarrationScheduler.Decision.SKIP) return;
		remember(card, observation);
		if (shown) {
			present(card, observation, id);
		} else if (decision == NarrationScheduler.Decision.REPLACE) {
			int delay = NarrationScheduler.switchDelay(caption.readingAge(), held, wordDelay);
			replacement = new Replacement(playingTicks, playingTicks + delay, card, observation, id, held, wordDelay > 0);
			if (delay == 0) switchIfReady(null, null);
			// A near-complete voice may leave time to prepare even after the initial guard.
			if (replacement != null && learning.voiceVolume() > 0 && !card.voice().isEmpty() && card.suffix() == null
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
		if (manualReading || replaying || next.expired(playingTicks, displayed.sentence().action()) || learning.understood(line)
				|| !learning.pace().adaptsToActions(learning.level())
				|| (next.held() && (line.action() != current || !Objects.equals(next.observation().source(), source)))) {
			replacement = null;
			return;
		}
		// If speech began while a held action was being verified, protect its first words too.
		if (playingTicks < next.due()) return;
		if (!next.afterWord() && (NarrationScheduler.switchDelay(caption.readingAge(), false) > 0
				|| voice != null && voice.finishing(caption.readingAge()))) return;
		session.presented(line.action(), next.observation() == null ? null : next.observation().source());
		scheduler.replaced(playingTicks, line);
		history.status(next.id(), Status.SHOWN);
		present(next.card(), next.observation(), next.id());
	}

	boolean selectLevel(LearningLevel level) {
		if (learning.level() == level) return true;
		if (!learning.select(level)) return false;
		nearbyDrop = null;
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
		if (!available(captured)) {
			Voice alternative = Voice.FALLBACK.getFirst().forLine(line);
			captured = alternative.bundledSuffix() != null ? alternative : new Voice("", null, learning.level().speechRate);
		}
		return new AnkiCard(line, captured.name(), captured.bundledSuffix(), null, captured.rate());
	}

	AnkiCard remember(Sentence line) {
		var card = capture(line);
		remember(card, null);
		history.add(card, null, Status.MANUAL, learning.level());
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
		if ((line.action().playerState() || line.action().vehicleChange() || line.action().fixed() || line.action().learnerMovement())
				&& level == LearningLevel.ORIGINAL) level = LearningLevel.INTERMEDIATE;
		if (Voice.PORTABLE && choice.name().equals(PackagedSpeech.PUBLIC_NARRATOR)) {
			Voice exact = choice.atRate(line, level.speechRate);
			if (exact.bundledSuffix() != null) return exact;
			// A dictionary answer may only have a Classic recording. Prefer the
			// exact same text in Serena before invoking a different local voice.
			var normal = choice.forLine(line);
			if (normal.bundledSuffix() != null) return normal;
			if (!installed.isEmpty()) return installed.getFirst().atRate(line, level.speechRate);
			return exact;
		}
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

	private boolean available(Voice choice) {
		return choice.bundledSuffix() != null || canSynthesize(choice);
	}

	AnkiCard forHistory(AnkiCard card, LearningLevel recordedLevel) {
		var level = recordedLevel == null ? learning.level() : recordedLevel;
		var saved = PackagedSpeech.forHistory(card, level);
		if (!saved.voice().isEmpty() || saved.suffix() != null || saved.audio() != null
				|| installed.isEmpty()) return saved;
		int rate = PackagedSpeech.historyRate(card, level);
		return new AnkiCard(saved.sentence(), installed.getFirst().name(), null, null, rate);
	}

	// A different voice is useful only if it says exactly what is on screen.
	private static Voice beginnerRecording(Voice choice, Sentence line) {
		var sameVoice = choice.forLine(line);
		if (sameVoice.bundledSuffix() != null) return sameVoice;
		var yun = Voice.FALLBACK.getFirst();
		var slow = yun.atRate(line, LearningLevel.BEGINNER.speechRate);
		return slow.bundledSuffix() != null ? slow : yun.forLine(line);
	}

	boolean setVoiceVolume(int percent) {
		if (!learning.setVoiceVolume(percent)) return false;
		if (percent == 0) stopVoice();
		return true;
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
		speaking = card.voice().isEmpty() || learning.voiceVolume() == 0 ? null : card;
		if (speaking == null) return;
		var preferred = new Voice(card);
		var line = card.sentence();
		var client = Minecraft.getInstance();
		// Async file reads never block a tick. Only the newest visible card can start audio.
		if (preferred.bundledSuffix() != null) {
			deliver(client, card, preferred, new byte[0]);
			return;
		}
		if (Voice.PORTABLE || preferred.rate() != SystemVoices.NORMAL_RATE) {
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
			if (line.coreAudio() && yun.bundledSuffix() != null) {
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

	private static boolean allowsReading(Minecraft client, Action action) {
		var screen = client.gui.screen();
		return screen == null || action == Action.DEATH && screen instanceof DeathScreen
				|| action.sleeping() && screen instanceof InBedChatScreen
				|| action.inMenu() && MenuTracker.readable(screen);
	}

	private void deliver(Minecraft client, AnkiCard card, Voice choice, byte[] bytes) {
		if (speaking != card) return;
		speaking = null;
		// Check at delivery time. A newer result may already be waiting, or a rapid
		// reversal may have cancelled that result and left this sentence current.
		if (replacement != null && !replacement.held()) return;
		if (bytes == null || !caption.visible() || client.player == null || MenuTracker.paused(client)
				|| !allowsReading(client, card.sentence().action()) || client.gui.overlay() != null) return;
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
		if (!canSynthesize(choice)) return speech.lookup(choice.name(), line.chinese(), choice.rate());
		return speech.prepare(choice.name(), line.chinese(), choice.rate());
	}

	void replay(Minecraft client, AnkiCard card, byte[] clip) {
		replaying = play(client, new Voice(card), card.sentence(), clip);
	}

	boolean play(Minecraft client, Voice choice, Sentence line, byte[] clip) {
		replaying = false;
		var sounds = client.getSoundManager();
		if (voice != null) sounds.stop(voice);
		if (learning.voiceVolume() == 0) {
			voice = null;
			return false;
		}
		voice = new SpeechSound(choice.forLine(line), line.id(), clip, learning.voiceVolume());
		return sounds.play(voice) == SoundEngine.PlayResult.STARTED;
	}
}
