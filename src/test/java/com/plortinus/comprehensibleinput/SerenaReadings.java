package com.plortinus.comprehensibleinput;

import com.google.gson.Gson;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import com.plortinus.comprehensibleinput.VoicePack.Reading;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.LearningLevel.*;

/** Export high-priority events and additional readings that were missing in the first beta. */
final class SerenaReadings {
	private record Clip(String text, int rate, List<String> pinyin) {}
	private final Map<Reading, List<String>> lines = new LinkedHashMap<>();

	private void add(Sentence sentence, int rate) {
		var key = new Reading(sentence.chinese(), rate);
		var other = lines.putIfAbsent(key, sentence.pinyin());
		if (other != null && !other.equals(sentence.pinyin()))
			throw new IllegalStateException("Conflicting readings for " + key);
	}

	static Map<Reading, List<String>> collect(SentenceLibrary library, Vocabulary vocabulary) {
		var sample = new SerenaReadings();
		var learner = new LearnerNarration(library, vocabulary);
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			learner.examples(level).forEach(s -> sample.add(s, level.speechRate));
			for (var action : List.of(DIG_SAND, DIG_DIRT, MINE_STONE, MINE_COAL, MINE_IRON, DRINK_WATER,
					EAT_APPLE, EAT_BREAD, TIME_FORENOON, TIME_NIGHT, WEATHER_RAIN, WEATHER_DRY)) {
				for (var original : library.actions().get(action))
					sample.add(learner.core(original, null, level), level.speechRate);
			}
			for (String key : List.of("stick", "dirt", "sand", "cobblestone", "stone", "oak_log", "birch_log",
					"oak_planks", "crafting_table", "wildflowers", "wheat", "apple", "bread", "torch",
					"wooden_pickaxe", "stone_pickaxe", "iron_pickaxe", "diamond_pickaxe")) {
				var slot = new Event(HOTBAR, "item/minecraft:" + key, 1);
				sample.add(learner.event(slot, level, vocabulary.render(slot, 0)), level.speechRate);
			}
			for (var event : List.of(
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
					new Event(PICKUP, "item/minecraft:sand", 1),
					new Event(PICKUP, "item/minecraft:wildflowers", 1),
					new Event(DROP, "item/minecraft:wildflowers", 1))) {
				for (int i = 0; i < vocabulary.variantCount(event); i++)
					sample.add(learner.event(event, level, vocabulary.render(event, i)), level.speechRate);
			}
		}
		// A manual lookup keeps the exact name. Stacks omit the classifier and have two variants.
		for (var key : List.of("birch_log", "oak_log")) {
			for (int count : List.of(1, 2)) {
				var event = new Event(HOLD, "item/minecraft:" + key, count);
				for (int i = 0; i < vocabulary.variantCount(event); i++)
					sample.add(vocabulary.render(event, i), SystemVoices.NORMAL_RATE);
			}
		}
		return sample.lines;
	}

	static void export(SentenceLibrary library, Vocabulary vocabulary) throws Exception {
		var clips = collect(library, vocabulary).entrySet().stream().map(e ->
				new Clip(e.getKey().chinese(), e.getKey().rate(), e.getValue())).toList();
		Files.writeString(Path.of("build/serena-readings.json"), new Gson().toJson(clips));
		System.out.println("Exported " + clips.size() + " priority readings for Serena");
	}
}
