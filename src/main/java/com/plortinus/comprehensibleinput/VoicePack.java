package com.plortinus.comprehensibleinput;

import com.google.gson.reflect.TypeToken;
import com.plortinus.comprehensibleinput.LearnerNarration.Observation;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.*;
import java.util.function.Function;
import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.LearningLevel.BEGINNER;

public final class VoicePack {
	private record Selection(String blocks, String items, String craft, String craftStacks,
			String beginnerBlocks, String beginnerItems, String beginnerCraft,
			String storage, String furnace, String offhand) {}
	public record Reading(String chinese, int rate) {}
	private final Map<String, Sentence> lines = new LinkedHashMap<>();
	private final Set<Reading> graded = new LinkedHashSet<>();
	private final Vocabulary vocabulary;
	private final LearnerNarration learner;
	private final List<LearningLevel> studyLevels;
	private final Map<Reading, List<String>> pronunciations;

	public VoicePack(SentenceLibrary library, Vocabulary vocabulary) {
		// Traverse the vocabulary once. Both graded speeds share the Classic inventory.
		this(library, vocabulary, List.of(BEGINNER, LearningLevel.INTERMEDIATE), null);
	}

	// Release builds collect one level at a time with the exact pinyin shown in the HUD.
	VoicePack(SentenceLibrary library, Vocabulary vocabulary, LearningLevel studyLevel,
			Map<Reading, List<String>> pronunciations) {
		this(library, vocabulary, List.of(studyLevel), pronunciations);
	}

	private VoicePack(SentenceLibrary library, Vocabulary vocabulary, List<LearningLevel> levels,
			Map<Reading, List<String>> pronunciations) {
		this.studyLevels = levels;
		this.pronunciations = pronunciations;
		this.vocabulary = vocabulary;
		learner = new LearnerNarration(library, vocabulary);
		Selection selection = Vocabulary.read("survival", new TypeToken<>() {});
		// Prepare action and environment sentences. Lookups use on-demand speech.
		// Objects and stack sizes can share a reading, but two speech rates cannot.
		for (var level : levels) learner.examples(level).forEach(line -> study(line, level));
		study(new Event(RING_BELL, "block/minecraft:bell", 1));
		study(new Event(PRESS_BUTTON, "block/minecraft:stone_button", 1));
		study(new Event(PULL_LEVER, "block/minecraft:lever", 1));
		study(new Event(TUNE_NOTE, "block/minecraft:note_block", 1));
		study(new Event(SHOOT_CROSSBOW, "item/minecraft:crossbow", 3));
		for (Action action : Action.values()) {
			if (action.fixed()) study(level -> LearnerNarration.fact(action, level));
			if (action.learnerMovement()) study(level -> learner.movement(action, level));
			if (action.vehicleChange()) study(level -> LearnerNarration.vehicleChange(action, level));
			if (action.playerState()) {
				var state = LearnerNarration.playerState(action);
				study(state, BEGINNER);
				study(state, LearningLevel.INTERMEDIATE);
			}
		}
		// The same action can name different objects or results. Include a witness for
		// each reading without putting any examples in the player's history.
		for (var source : List.of(
				new Event(POT_FLOWER, "block/minecraft:poppy", 1),
				new Event(POT_FLOWER, "block/minecraft:dandelion", 1),
				new Event(CROSSBOW_FIREWORK, "item/minecraft:crossbow", 3),
				new Event(REMOVE_HELMET, "item/minecraft:leather_helmet", 1),
				new Event(REMOVE_HELMET, "item/minecraft:turtle_helmet", 1),
				new Event(REMOVE_CHESTPLATE, "item/minecraft:leather_chestplate", 1),
				new Event(REMOVE_LEGGINGS, "item/minecraft:leather_leggings", 1),
				new Event(REMOVE_BOOTS, "item/minecraft:iron_boots", 1),
				new Event(ADD_FUEL, "item/minecraft:coal", 1),
				new Event(THROW_POTION, "item/minecraft:splash_potion", 1),
				new Event(THROW_POTION, "item/minecraft:splash_potion", 1, true))) {
			study(level -> LearnerNarration.fact(source.action(), level, source));
		}
		// Intermediate can choose any short paraphrase. Recording only the first one
		// makes later occurrences fall back to a faster Classic take.
		library.actions().values().forEach(group ->
				group.forEach(original -> study(level -> learner.core(original, null, level))));
		library.actions().values().forEach(group -> group.forEach(this::add));
		for (var key : selection.blocks.split(" ")) {
			String block = "block/minecraft:" + key;
			for (Action action : List.of(BREAK_BLOCK, PLACE, OPEN)) variants(new Event(action, block, 1));
		}
		variants(new Event(DROP, "item/minecraft:apple", 1));
		for (var key : selection.items.split(" ")) {
			String item = "item/minecraft:" + key;
			for (Action action : List.of(PICKUP, EAT, FINISH_EATING)) variants(new Event(action, item, 1));
			variants(new Event(PICKUP, item, 2));
		}
		for (var key : selection.craft.split(" ")) variants(new Event(CRAFT, "item/minecraft:" + key, 1));
		for (String material : List.of("wooden", "stone", "copper", "iron", "golden", "diamond")) {
			var tool = new Event(CRAFT, "item/minecraft:" + material + "_pickaxe", 1);
			study(tool);
			study(tool.withCraftMaterial());
		}
		// Exact quantities are separate readings from a generic stack.
		for (String output : List.of("oak_planks", "bowl", "torch"))
			study(new Event(CRAFT, "item/minecraft:" + output, 4));
		for (var key : selection.craftStacks.split(" ")) variants(new Event(CRAFT, "item/minecraft:" + key, 2));
		vocabulary.gearEvents().forEach(this::variants);

		addBeginnerActions(library, selection);
		// History and pending Anki exports keep the wording heard at the time.
		// Replay-only readings never participate in live sentence selection.
		for (String text : Vocabulary.read("legacy-readings", new TypeToken<List<String>>() {}))
			graded.add(new Reading(text, BEGINNER.speechRate));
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
			}
		}
		for (var key : selection.craft.split(" ")) study(new Event(CRAFT, "item/minecraft:" + key, 2));
		for (var key : selection.beginnerCraft.split(" ")) {
			for (int count : List.of(1, 2)) study(new Event(CRAFT, "item/minecraft:" + key, count));
		}
		for (String key : vocabulary.keys()) {
			if (key.startsWith("block/")) {
				for (var placement : Vocabulary.placements(key))
					study(new Event(PLACE, key, 1).withPlacement(placement));
				if (Vocabulary.removedPlant(key, false) == PICK_FLOWER || key.equals("block/minecraft:flowering_azalea")
						|| key.equals("block/minecraft:azalea") || key.equals("block/minecraft:pitcher_plant")) {
					study(new Event(BREAK_BLOCK, key, 1));
					study(new Event(PLACE, key, 1));
				} else if (key.equals("block/minecraft:bamboo_sapling") || key.equals("block/minecraft:bamboo")
						|| key.equals("block/minecraft:flower_pot")) {
					study(new Event(PLACE, key, 1));
				}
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
					study(level -> learner.core(original, new Event(BREAK_BLOCK, key, 1), level));
				}
			} else if (key.startsWith("item/")) {
				for (int count : List.of(1, 2)) {
					var output = new Event(CRAFT, key, count);
					if (Vocabulary.recoveredFromGrid(output)) study(output);
				}
				study(new Event(EAT, key, 1));
				study(new Event(FINISH_EATING, key, 1));
				study(new Event(DRINK, key, 1));
				study(new Event(PLACE_CUSHION, key, 1));
			} else if (key.startsWith("entity/")) {
				study(new Event(RELEASE_FISH, key, 1));
				study(new Event(FEED, key, 1));
				study(new Event(TAME, key, 1));
				study(new Event(DEFEAT, key, 1));
				// Different materials share the same spoken weapon name and verb.
				study(new Event(ATTACK, key, 1));
				if (Vocabulary.attackTarget(key)) {
					for (var weapon : List.of("iron_sword", "iron_axe", "iron_spear", "mace", "trident"))
						study(new Event(ATTACK, key, 1, false, "item/minecraft:" + weapon));
					study(level -> LearnerNarration.fact(SPEAR_HIT, level, new Event(SPEAR_HIT, key, 1)));
				}
			}
		}
	}

	private void variants(Event event) { collect(event, true); }
	private void study(Event event) { collect(event, false); }

	private void collect(Event event, boolean includeOriginal) {
		if (!vocabulary.keys().contains(event.object())) throw new IllegalArgumentException("Unknown pack object " + event.object());
		if (!vocabulary.supports(event) || event.action().onDemandSpeech()) return;
		for (int i = 0; i < vocabulary.variantCount(event); i++) {
			var original = vocabulary.render(event, i);
			if (includeOriginal) add(original);
			var observation = new Observation(original, event);
			study(level -> learner.describe(observation, level));
		}
	}

	private void study(Function<LearningLevel, Sentence> sentence) {
		for (var level : studyLevels) study(sentence.apply(level), level);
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
		// Prepare slower sentences first on a fresh install.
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
