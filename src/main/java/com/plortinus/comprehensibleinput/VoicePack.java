package com.plortinus.comprehensibleinput;

import com.google.gson.reflect.TypeToken;
import com.plortinus.comprehensibleinput.LearnerNarration.Observation;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.*;
import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.LearningLevel.BEGINNER;

public final class VoicePack {
	private record Selection(String blocks, String items, String craft, String entities, String craftStacks, String counted,
			String beginnerBlocks, String beginnerItems, String beginnerCraft,
			String storage, String furnace, String offhand) {}
	public record Reading(String chinese, int rate) {}
	private final Map<String, Sentence> lines = new LinkedHashMap<>();
	private final Set<Reading> graded = new LinkedHashSet<>();
	private final Vocabulary vocabulary;
	private final LearnerNarration learner;
	private final LearningLevel studyLevel;
	private final Map<Reading, List<String>> pronunciations;

	public VoicePack(SentenceLibrary library, Vocabulary vocabulary) {
		this(library, vocabulary, BEGINNER, null);
	}

	// Release builds can collect both levels with the exact pinyin shown in the HUD.
	// A normal client still prepares only its existing personal inventory.
	VoicePack(SentenceLibrary library, Vocabulary vocabulary, LearningLevel studyLevel,
			Map<Reading, List<String>> pronunciations) {
		this.studyLevel = studyLevel;
		this.pronunciations = pronunciations;
		this.vocabulary = vocabulary;
		learner = new LearnerNarration(library, vocabulary);
		Selection selection = Vocabulary.read("survival", new TypeToken<>() {});
		// Generate the words a learner will actually hear. Object IDs, stack sizes and
		// paraphrases can share one reading, but the normal and slow rates cannot.
		learner.examples(studyLevel).forEach(this::study);
		study(new Event(RING_BELL, "block/minecraft:bell", 1));
		study(new Event(PRESS_BUTTON, "block/minecraft:stone_button", 1));
		study(new Event(PULL_LEVER, "block/minecraft:lever", 1));
		study(new Event(TUNE_NOTE, "block/minecraft:note_block", 1));
		for (Action action : Action.values()) {
			if (action.fixed()) study(LearnerNarration.fact(action, studyLevel));
			if (action.learnerMovement()) study(learner.movement(action, studyLevel));
			if (action.vehicleChange()) study(LearnerNarration.vehicleChange(action));
			if (action.playerState()) {
				var state = LearnerNarration.playerState(action);
				study(state, BEGINNER);
				study(state, LearningLevel.INTERMEDIATE);
			}
		}
		// Intermediate can choose any short paraphrase. Recording only the first one
		// makes later occurrences fall back to a faster Classic take.
		library.actions().values().forEach(group ->
				group.forEach(original -> study(learner.core(original, null, studyLevel))));
		library.actions().values().forEach(group -> group.forEach(this::add));
		for (var key : selection.blocks.split(" ")) {
			String block = "block/minecraft:" + key;
			for (Action action : List.of(BREAK_BLOCK, PLACE, OPEN, LOOK)) variants(new Event(action, block, 1));
		}
		for (var key : selection.items.split(" ")) {
			String item = "item/minecraft:" + key;
			for (Action action : List.of(PICKUP, HOLD, DROP, EAT, FINISH_EATING)) variants(new Event(action, item, 1));
			variants(new Event(PICKUP, item, 2));
			study(new Event(DROP, item, 2));
		}
		for (var key : selection.craft.split(" ")) variants(new Event(CRAFT, "item/minecraft:" + key, 1));
		for (String material : List.of("wooden", "stone", "copper", "iron", "golden", "diamond")) {
			var tool = new Event(CRAFT, "item/minecraft:" + material + "_pickaxe", 1);
			study(tool);
			study(tool.withCraftMaterial());
		}
		// All outputs above one share the same spoken wording for a craft event.
		for (var key : selection.craftStacks.split(" ")) variants(new Event(CRAFT, "item/minecraft:" + key, 2));
		for (var key : selection.counted.split(" ")) {
			for (int n = 1; n <= 3; n++) variants(new Event(HAVE, "item/minecraft:" + key, n));
		}
		for (var key : selection.entities.split(" ")) variants(new Event(LOOK, "entity/minecraft:" + key, 1));
		vocabulary.gearEvents().forEach(this::variants);
		for (int hour = 0; hour < 24; hour++) add(new Environment(hour * 60, null, null, null).clock());

		addBeginnerActions(library, selection);
		// History and pending Anki exports keep the wording heard at the time.
		// Replay-only readings never participate in live sentence selection.
		for (String text : Vocabulary.read("legacy-readings", new TypeToken<List<String>>() {}))
			graded.add(new Reading(text, BEGINNER.speechRate));

		// Different item IDs can have the same spoken name. Store one word per text and speed.
		for (String key : vocabulary.keys()) {
			if (!key.startsWith("item/")) continue;
			hotbar(new Event(HOTBAR, key, 1));
			if (key.endsWith(":potion") || key.endsWith("_potion")) hotbar(new Event(HOTBAR, key, 1, true));
		}
	}

	private void hotbar(Event event) {
		if (!vocabulary.supports(event)) return;
		var original = vocabulary.render(event, 0);
		for (var level : List.of(BEGINNER, LearningLevel.INTERMEDIATE)) {
			study(learner.event(event, level, original), level);
		}
	}

	private void addBeginnerActions(SentenceLibrary library, Selection selection) {
		for (String key : selection.storage.split(" ")) {
			for (Action action : List.of(STORE, TAKE_OUT, PUT_HOPPER, TAKE_HOPPER))
				study(new Event(action, "item/minecraft:" + key, 1));
		}
		for (String key : selection.furnace.split(" ")) study(new Event(COLLECT_OUTPUT, "item/minecraft:" + key, 1));
		for (String key : selection.offhand.split(" ")) study(new Event(OFFHAND, "item/minecraft:" + key, 1));
		for (var key : selection.beginnerBlocks.split(" ")) {
			study(new Event(BREAK_BLOCK, "block/minecraft:" + key, 1));
			study(new Event(PLACE, "block/minecraft:" + key, 1));
		}
		for (var key : selection.beginnerItems.split(" ")) {
			for (int count : List.of(1, 2)) {
				study(new Event(PICKUP, "item/minecraft:" + key, count));
				study(new Event(DROP, "item/minecraft:" + key, count));
			}
		}
		for (var key : selection.craft.split(" ")) study(new Event(CRAFT, "item/minecraft:" + key, 2));
		for (var key : selection.beginnerCraft.split(" ")) {
			for (int count : List.of(1, 2)) study(new Event(CRAFT, "item/minecraft:" + key, count));
		}
		for (String key : vocabulary.keys()) {
			if (key.startsWith("block/")) {
				if (Vocabulary.door(key)) {
					study(new Event(OPEN_DOOR, key, 1));
					study(new Event(CLOSE_DOOR, key, 1));
				}
				study(new Event(OPEN, key, 1));
				study(new Event(CLOSE_STORAGE, key, 1));
				Action completed = Vocabulary.finishedBlock(key);
				if (completed != null) study(new Event(completed, key, 1));
				Action plant = Vocabulary.removedPlant(key, true);
				if (plant != null) study(new Event(plant, key, 1));
				Action action = Evidence.match("break", key.substring("block/".length()), null);
				if (action != null) {
					var original = library.actions().get(action).getFirst();
					study(learner.core(original, new Event(BREAK_BLOCK, key, 1), studyLevel));
				}
			} else if (key.startsWith("item/")) {
				study(new Event(EAT, key, 1));
				study(new Event(FINISH_EATING, key, 1));
				study(new Event(DRINK, key, 1));
			} else if (key.startsWith("entity/")) {
				study(new Event(FEED, key, 1));
				study(new Event(TAME, key, 1));
				study(new Event(DEFEAT, key, 1));
				// All sword materials share one reading per target.
				study(new Event(ATTACK, key, 1));
				study(new Event(ATTACK, key, 1, false, "item/minecraft:iron_sword"));
			}
		}
	}

	private void variants(Event event) { collect(event, true); }
	private void study(Event event) { collect(event, false); }

	private void collect(Event event, boolean includeOriginal) {
		if (!vocabulary.keys().contains(event.object())) throw new IllegalArgumentException("Unknown pack object " + event.object());
		if (!vocabulary.supports(event)) return;
		// Explicit dictionary questions and counts keep their precise, normal recordings.
		boolean automatic = event.action() != LOOK && event.action() != HOLD && event.action() != HAVE;
		for (int i = 0; i < vocabulary.variantCount(event); i++) {
			var original = vocabulary.render(event, i);
			if (includeOriginal) add(original);
			if (automatic) study(learner.describe(new Observation(original, event), studyLevel));
		}
	}

	private void study(Sentence sentence) {
		study(sentence, studyLevel);
	}

	private void study(Sentence sentence, LearningLevel level) {
		var reading = new Reading(sentence.chinese(), level.speechRate);
		graded.add(reading);
		if (pronunciations != null) pronunciations.putIfAbsent(reading, sentence.pinyin());
	}

	private void add(Sentence sentence) {
		lines.putIfAbsent(sentence.chinese(), sentence);
	}

	public int size() { return lines.size() + graded.size(); }

	public List<Reading> readings(boolean bundledCore) {
		var result = new ArrayList<Reading>(size());
		// Prepare all the slow readings before the Intermediate names on a fresh install.
		result.addAll(graded);
		result.sort(Comparator.comparingInt(Reading::rate));
		for (Sentence line : lines(bundledCore)) result.add(new Reading(line.chinese(), SystemVoices.NORMAL_RATE));
		return result;
	}

	/** Normal-rate inventory. Omit only the core clips already shipped with this voice. */
	public List<Sentence> lines(boolean bundledCore) {
		return lines.values().stream().filter(line -> !bundledCore || line.action().generated).toList();
	}
}
