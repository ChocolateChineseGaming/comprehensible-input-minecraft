package com.plortinus.comprehensibleinput;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import com.plortinus.comprehensibleinput.VoicePack.Reading;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.LearningLevel.*;

/** Export action and environment sentences with their in-game pinyin and speed. */
final class SerenaReadings {
	private record Clip(String text, int rate, List<String> pinyin) {}
	private record Example(Action action, LearningLevel level, int count, boolean water,
			String registry, List<String> objects) {}
	private final Map<Reading, List<String>> lines = new LinkedHashMap<>();

	private void add(Sentence sentence, int rate) {
		if (!sentence.chinese().endsWith("。") || sentence.action().onDemandSpeech())
			throw new IllegalArgumentException("Expected an action or environment sentence: " + sentence.id());
		var key = new Reading(sentence.chinese(), rate);
		var other = lines.putIfAbsent(key, sentence.pinyin());
		if (other != null && !other.equals(sentence.pinyin()))
			throw new IllegalStateException("Conflicting readings for " + key);
	}

	static Map<Reading, List<String>> collect(SentenceLibrary library, Vocabulary vocabulary) {
		var sample = new SerenaReadings();
		var learner = new LearnerNarration(library, vocabulary);
		var gear = craftableGear();
		var storage = survivalItems();
		storage.addAll(gear);
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			sample.study(vocabulary, learner, level, new Event(DROP, "item/minecraft:apple", 1));
			// A player can put away a tool as soon as they make it. Keep the two
			// actions and their inverses available without a system voice.
			for (String key : storage) {
				for (Action action : List.of(STORE, TAKE_OUT))
					sample.study(vocabulary, learner, level, new Event(action, "item/minecraft:" + key, 1));
			}
			for (String key : gear) {
				for (Action action : List.of(CRAFT, PICKUP))
					sample.study(vocabulary, learner, level, new Event(action, "item/minecraft:" + key, 1));
			}
			for (String key : List.of("bow", "bucket", "water_bucket", "milk_bucket", "lava_bucket",
					"powder_snow_bucket", "honey_bottle", "cod_bucket", "salmon_bucket", "tropical_fish_bucket",
					"pufferfish_bucket", "axolotl_bucket", "tadpole_bucket", "sulfur_cube_bucket"))
				sample.study(vocabulary, learner, level, new Event(OFFHAND, "item/minecraft:" + key, 1));
			sample.study(vocabulary, learner, level, new Event(FINISH_REMOVE, "block/minecraft:flower_pot", 1));
			learner.examples(level).forEach(s -> sample.add(s, level.speechRate));
			for (var action : List.of(DIG_SAND, DIG_DIRT, MINE_STONE, MINE_COAL, MINE_IRON, DRINK_WATER,
					EAT_APPLE, EAT_BREAD, TIME_FORENOON, TIME_NIGHT, WEATHER_RAIN, WEATHER_DRY)) {
				for (var original : library.actions().get(action))
					sample.add(learner.core(original, null, level), level.speechRate);
			}
			// Cover the reviewed object/verb pairs in the text export. These examples
			// do not extend a player's personal cache or require any speech engine.
			if (level == BEGINNER)
				sample.study(vocabulary, learner, level, new Event(CRAFT, "item/minecraft:iron_hoe", 1));
			for (String key : List.of("white_carpet", "peony", "sunflower", "rose_bush", "sweet_berry_bush",
					"pumpkin_stem", "melon_stem", "firefly_bush", "oak_sign", "oak_wall_sign", "rail", "bell",
					"allium", "azure_bluet", "blue_orchid", "cornflower", "lilac", "lily_of_the_valley",
					"red_tulip", "oxeye_daisy", "pink_petals", "wildflowers", "spore_blossom",
					"flowering_azalea_leaves", "mangrove_propagule"))
				sample.study(vocabulary, learner, level, new Event(PLACE, "block/minecraft:" + key, 1));
			for (String key : List.of("dried_kelp", "gold_nugget", "netherite_ingot", "melon",
					"iron_nugget", "copper_nugget", "bone_meal", "slime_ball"))
				sample.study(vocabulary, learner, level, new Event(TAKE_OUT, "item/minecraft:" + key, 1));
			for (String key : List.of("pink_petals", "wildflowers", "cactus_flower")) {
				sample.study(vocabulary, learner, level, new Event(PICKUP, "item/minecraft:" + key, 1));
			}
			// Old observations without a mounting direction have a neutral answer.
			for (String lamp : List.of("lantern", "soul_lantern"))
				sample.study(vocabulary, learner, level, new Event(PLACE, "block/minecraft:" + lamp, 1));
			if (level == INTERMEDIATE) {
				for (Action action : List.of(PICKUP, CRAFT, STORE, TAKE_OUT, PUT_HOPPER, TAKE_HOPPER, OFFHAND))
					sample.study(vocabulary, learner, level, new Event(action, "item/minecraft:writable_book", 1));
			}
			for (String key : vocabulary.keys()) {
				for (var placement : Vocabulary.placements(key))
					sample.study(vocabulary, learner, level, new Event(PLACE, key, 1).withPlacement(placement));
				if (key.startsWith("block/") && (key.endsWith("_button") || key.endsWith("_pressure_plate")
						|| key.endsWith("copper_bulb")))
					sample.study(vocabulary, learner, level, new Event(PLACE, key, 1));
				if (key.startsWith("block/") && (key.endsWith("_banner") || key.endsWith("_candle")
						|| key.endsWith("candle_cake")))
					sample.study(vocabulary, learner, level, new Event(BREAK_BLOCK, key, 1));
			}
			for (String key : List.of("bell", "soul_lantern", "hopper", "jukebox", "note_block", "firefly_bush", "sweet_berry_bush",
					"bee_nest", "turtle_egg", "sniffer_egg", "ice_crystal", "icicle", "sulfur_spike", "cake", "candle",
					"dried_kelp_block", "mushroom_stem", "brown_mushroom_block", "red_mushroom_block",
					"creaking_heart", "heavy_core", "honeycomb_block", "nether_wart_block", "warped_wart_block",
					"potent_sulfur", "shroomlight", "sponge", "wet_sponge"))
				sample.study(vocabulary, learner, level, new Event(BREAK_BLOCK, "block/minecraft:" + key, 1));
			for (String key : List.of("coal_ore", "iron_ore", "grass_block", "firefly_bush"))
				sample.study(vocabulary, learner, level, new Event(PICKUP, "item/minecraft:" + key, 1));
			for (var event : List.of(
					new Event(BREAK_BLOCK, "block/minecraft:white_carpet", 1),
					new Event(BREAK_BLOCK, "block/minecraft:oak_leaves", 1),
					new Event(BREAK_BLOCK, "block/minecraft:oak_log", 1),
					new Event(BREAK_BLOCK, "block/minecraft:crafting_table", 1),
					new Event(BREAK_BLOCK, "block/minecraft:cracked_stone_bricks", 1),
					new Event(BREAK_BLOCK, "block/minecraft:stone_brick_stairs", 1),
					new Event(BREAK_BLOCK, "block/minecraft:stone_brick_slab", 1),
					new Event(CRAFT, "item/minecraft:yellow_dye", 1),
					new Event(CRAFT, "item/minecraft:sandstone", 1),
					new Event(CRAFT, "item/minecraft:red_sandstone", 1),
					new Event(CRAFT, "item/minecraft:sugar", 1),
					new Event(CRAFT, "item/minecraft:iron_boots", 1),
					new Event(CRAFT, "item/minecraft:leather_leggings", 1),
					new Event(CRAFT, "item/minecraft:polished_andesite", 4),
					new Event(PICKUP, "item/minecraft:stone_brick_slab", 1),
					new Event(PICKUP, "item/minecraft:rabbit", 1),
					new Event(PICKUP, "item/minecraft:peony", 1),
					new Event(PICKUP, "item/minecraft:peony", 2),
					new Event(PICKUP, "item/minecraft:leaf_litter", 1),
					new Event(CLEAR_GRASS, "block/minecraft:short_grass", 1),
					new Event(PLACE, "block/minecraft:crafting_table", 1),
					new Event(CRAFT, "item/minecraft:crafting_table", 1),
					new Event(CRAFT, "item/minecraft:stick", 4),
					new Event(HARVEST, "block/minecraft:wheat", 1),
					new Event(PICKUP, "item/minecraft:crafting_table", 1),
					new Event(PICKUP, "item/minecraft:stick", 1),
					new Event(PICKUP, "item/minecraft:wheat", 1),
					new Event(PICKUP, "item/minecraft:dirt", 1),
					new Event(PICKUP, "item/minecraft:sand", 1))) {
				sample.study(vocabulary, learner, level, event);
			}
		}
		sample.worldExamples(vocabulary, learner);
		return sample.lines;
	}

	// Each row represents several vanilla 26.4 inputs with the same operation.
	// Use actual crafting outputs, furnace recipes, stack sizes and placements.
	// Render again at export time so wording and pinyin edits invalidate old audio.
	private void worldExamples(Vocabulary vocabulary, LearnerNarration learner) {
		var batches = Vocabulary.read("serena-revisions", new TypeToken<List<Example>>() {});
		for (var batch : batches) for (String id : batch.objects()) {
			String key = batch.registry() + "/minecraft:" + id;
			var event = new Event(batch.action(), key, batch.count(), batch.water());
			if (!vocabulary.supports(event)) throw new IllegalStateException("Unsupported recording input: " + event);
			if (batch.level() == ORIGINAL) throw new IllegalStateException("Expected a learning level: " + event);
			study(vocabulary, learner, batch.level(), event);
		}
	}

	// Use the same item lists as VoicePack. Block and entity IDs are separate
	// registries and cannot be transferred directly into a container.
	private static Set<String> survivalItems() {
		Map<String, String> selection = Vocabulary.read("survival", new TypeToken<>() {});
		var items = new LinkedHashSet<String>();
		for (String group : List.of("storage", "items", "beginnerItems", "craft", "beginnerCraft",
				"craftStacks", "counted", "furnace", "offhand"))
			items.addAll(List.of(selection.get(group).split(" ")));
		return items;
	}

	private static Set<String> craftableGear() {
		var items = new LinkedHashSet<String>();
		for (String material : List.of("leather", "copper", "iron", "golden", "diamond"))
			for (String slot : List.of("helmet", "chestplate", "leggings", "boots"))
				items.add(material + "_" + slot);
		for (String material : List.of("wooden", "stone", "copper", "iron", "golden", "diamond"))
			for (String tool : List.of("sword", "spear", "axe", "pickaxe", "shovel", "hoe"))
				items.add(material + "_" + tool);
		return items;
	}

	private void study(Vocabulary vocabulary, LearnerNarration learner, LearningLevel level, Event event) {
		for (int i = 0; i < vocabulary.variantCount(event); i++)
			add(learner.event(event, level, vocabulary.render(event, i)), level.speechRate);
	}

	static void export(SentenceLibrary library, Vocabulary vocabulary) throws Exception {
		var clips = collect(library, vocabulary).entrySet().stream().map(e ->
				new Clip(e.getKey().chinese(), e.getKey().rate(), e.getValue())).toList();
		Files.writeString(Path.of("build/serena-readings.json"), new Gson().toJson(clips));
		System.out.println("Exported " + clips.size() + " priority readings for Serena");
	}
}
