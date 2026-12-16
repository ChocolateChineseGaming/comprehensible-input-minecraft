package com.plortinus.comprehensibleinput;

import com.google.gson.reflect.TypeToken;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.LearningLevel.*;

/** Rephrase an observed fact. The detector, the exact lookup and the saved answer share one registry ID. */
public final class LearnerNarration {
	/** Comparing levels uses the recorded observation and never queries the current world. */
	public record Observation(Sentence original, Event source) {}

	public Sentence describe(Observation observation, LearningLevel level) {
		var line = observation.original();
		if (line.action().fixed()) return fact(line.action(), level);
		if (line.action().playerState() || line.action().vehicleChange()) return line;
		if (line.action().learnerMovement()) return movement(line.action(), level);
		return line.action().generated ? event(observation.source(), level, line) : core(line, observation.source(), level);
	}

	public static Sentence playerState(Action action) {
		if (!action.playerState()) throw new IllegalArgumentException(action.key());
		return line(action.key(), 0, action, action.key(), EMPTY, EMPTY, null);
	}

	public static Sentence vehicleChange(Action action) {
		if (!action.vehicleChange()) throw new IllegalArgumentException(action.key());
		return line(action.key(), 0, action, action.key(), EMPTY, EMPTY, null);
	}

	public Sentence movement(Action action, LearningLevel level) {
		if (!action.learnerMovement()) throw new IllegalArgumentException(action.key());
		return fact(action, level);
	}

	/** A complete observation with no guessed noun, inventory count or intent. */
	public static Sentence fact(Action action, LearningLevel level) {
		if (!action.fixed() && !action.learnerMovement()) throw new IllegalArgumentException(action.key());
		int variant = level == BEGINNER || FRAMES.get(action.key()).size() == 1 ? 0 : 1;
		return line(action.key(), variant, action, action.key(), EMPTY, EMPTY, null);
	}

	private record Names(String original, String beginner, String intermediate, String rule, String use) {}
	record Term(List<String> pinyin, String english, String track, String level) {}
	private record Dictionary(Map<String, Names> entries, Map<String, Term> terms) {}
	private record Phrase(String zh, String py, String en) {}
	private record Preferences(Map<String, String> core, Map<String, Integer> variants, Map<String, Phrase> singular) {}

	private static final Dictionary DICTIONARY = Vocabulary.read("object-levels", new TypeToken<>() {});
	static Term term(String chinese) { return DICTIONARY.terms.get(chinese); }
	private static final Preferences PREFERRED = Vocabulary.read("beginner", new TypeToken<>() {});
	private static final Map<String, List<List<String>>> FRAMES = Vocabulary.read("learner", new TypeToken<>() {});
	private static final Map<String, String> MEASURES = Vocabulary.read("classifiers", new TypeToken<>() {});
	private static final Set<String> FIXTURES = Set.of("按钮", "拉杆", "灯", "压力板", "红石灯");
	private static final Phrase EMPTY = new Phrase("", "", "");
	private static final Map<String, Phrase> MATERIALS = Map.of(
			"item/minecraft:wooden_pickaxe", new Phrase("木头", "mù tou", "wood"),
			"item/minecraft:stone_pickaxe", new Phrase("石头", "shí tou", "stone"),
			"item/minecraft:copper_pickaxe", new Phrase("铜", "tóng", "copper"),
			"item/minecraft:iron_pickaxe", new Phrase("铁", "tiě", "iron"),
			"item/minecraft:golden_pickaxe", new Phrase("金子", "jīn zi", "gold"),
			"item/minecraft:diamond_pickaxe", new Phrase("钻石", "zuàn shí", "diamonds"));
	private final SentenceLibrary library;
	private final Vocabulary vocabulary;

	public LearnerNarration(SentenceLibrary library, Vocabulary vocabulary) {
		this.library = library;
		this.vocabulary = vocabulary;
	}

	private static Phrase phrase(String name) {
		var term = DICTIONARY.terms.get(name);
		return new Phrase(name, String.join(" ", term.pinyin), term.english);
	}

	private static String fill(String template, String noun, String tool) {
		return template.replace("{object}", noun).replace("{tool}", tool);
	}

	private static Sentence line(String frame, int variant, Action action, String key, Phrase noun, Phrase tool, String detail) {
		var template = FRAMES.get(frame).get(variant);
		String zh = fill(template.getFirst(), noun.zh, tool.zh);
		String py = fill(template.get(1), noun.py, tool.py);
		String en = fill(template.get(2), noun.en, tool.en);
		return new Sentence("study_" + key + "_" + variant, zh, List.of(py.split(" ")), en, action, detail);
	}

	public Sentence sample(LearningLevel level) {
		var original = library.actions().get(CHOPPING).getFirst();
		return core(original, null, level);
	}

	// Both buttons use the same illustrative facts. Never consume a gameplay variant or a history slot.
	public List<Sentence> examples(LearningLevel level) {
		var attack = vocabulary.attack(new Event(STRIKE, "item/minecraft:iron_sword", 1),
				new Event(ATTACK, "entity/minecraft:zombie", 1));
		return List.of(sample(level), example(attack, level),
				example(new Event(PICKUP, "item/minecraft:oak_log", 1), level),
				example(new Event(PICKUP, "item/minecraft:white_wool", 1), level),
				example(new Event(OPEN_DOOR, "block/minecraft:oak_door", 1), level),
				example(new Event(CLOSE_DOOR, "block/minecraft:oak_door", 1), level),
				example(new Event(CRAFT, "item/minecraft:oak_planks", 4), level),
				example(new Event(PLACE, "block/minecraft:wheat", 1), level));
	}

	private Sentence example(Event event, LearningLevel level) {
		return event(event, level, vocabulary.render(event, 0));
	}

	public Sentence core(Sentence original, Event block, LearningLevel level) {
		if (level == ORIGINAL) return original;
		var action = original.action();
		int variant = level == BEGINNER ? 0 : 1;
		if (action == CHOPPING || action == DRINK_MILK || action == CLIMB_LADDER) {
			String key = action.key();
			if (action == CHOPPING && block != null) {
				return line(key, variant, action, key + "_" + block.key(), EMPTY, EMPTY, vocabulary.name(block));
			}
			return line(key, variant, action, key, EMPTY, EMPTY, null);
		}
		if (action == MINE_COAL && block == null)
			return line("mine_coal", variant, action, action.key(), EMPTY, EMPTY, null);
		if (action.key().startsWith("mine_") && block != null) {
			return object(block, action, "mine", level, original);
		}
		var alternatives = library.actions().get(action);
		// Beginner choices are reviewed for meaning and spoken clarity. A shorter variant
		// or a change in library order must not silently replace 沙子 with 沙, for example.
		if (level == BEGINNER) {
			String preferred = PREFERRED.core.get(action.key());
			return alternatives.stream().filter(s -> s.id().equals(preferred)).findFirst()
					.orElseThrow(() -> new IllegalStateException("Missing beginner sentence for " + action));
		}
		if (original.pinyin().size() <= level.syllables) return original;
		if (action == SPRINT) return alternatives.getLast();
		return alternatives.stream().min(Comparator.comparingInt(s -> s.pinyin().size())).orElseThrow();
	}

	public Sentence event(Event event, LearningLevel level, Sentence original) {
		if (level == ORIGINAL) return original;
		var action = event.action();
		if (action == HOTBAR) {
			var names = DICTIONARY.entries.get(event.object());
			if (event.water() || names == null || names.use != null) return original;
			// A hotbar often holds more than one pickaxe. 木镐 and 铁镐 are
			// just as short as the generic noun and distinguish the selected tool.
			boolean material = event.object().endsWith("_pickaxe");
			String name = level == BEGINNER && !material ? names.beginner : names.intermediate;
			var term = DICTIONARY.terms.get(name);
			String detail = name.equals(names.original) ? null : vocabulary.name(event);
			return new Sentence("study_" + event.key() + "_" + level.name().toLowerCase(Locale.ROOT),
					name, term.pinyin, term.english, HOTBAR, detail);
		}
		if (action == ATTACK) return attack(event, level);
		if (action == RING_BELL || action == PRESS_BUTTON || action == PULL_LEVER || action == TUNE_NOTE)
			return vocabulary.render(event, level == BEGINNER ? 0 : 1);
		if (action == OPEN_DOOR) return object(event, action, "open", level, original);
		if ((action == EAT || action == FINISH_EATING) && event.object().equals("item/minecraft:beetroot_soup"))
			return object(event, action, action == EAT ? "drink_soup" : "finish_soup", level, original);
		if (FRAMES.containsKey(action.key())) return object(event, action, action.key(), level, original);
		if (level == BEGINNER) {
			if (action == DRINK && event.object().equals("item/minecraft:milk_bucket"))
				return line("drink_milk", 0, action, event.key(), EMPTY, EMPTY, vocabulary.name(event));
			if (action == MAKE_PATH)
				return line("make_dirt_path", 0, action, event.key(), EMPTY, EMPTY, vocabulary.name(event));
			return vocabulary.render(event, PREFERRED.variants.getOrDefault(action.key(), 0));
		}
		if (original.pinyin().size() <= level.syllables) return original;
		Sentence shortest = vocabulary.render(event, 0);
		for (int i = 1; i < vocabulary.variantCount(event); i++) {
			var other = vocabulary.render(event, i);
			if (other.pinyin().size() < shortest.pinyin().size()) shortest = other;
		}
		return shortest;
	}

	private static String breakingFrame(String rule, String noun) {
		// A wooden button is also a wood_shape. Match its function before its material.
		if (FIXTURES.contains(noun)) return "remove_fixture";
		return switch (rule) {
			case "ground" -> "dig";
			case "stone", "ore" -> "mine";
			case "log", "debarked_log", "solid_wood", "plank" -> "knock";
			case "leaves" -> "clear";
			case "station", "wood_shape", "sign", "rail" -> "dismantle";
			default -> switch (noun) {
				case "雪", "细雪", "积雪", "雪块" -> "dig";
				case "冰", "玻璃", "玻璃板", "南瓜", "西瓜" -> "knock";
				case "草" -> "weeding";
				case "蜘蛛网", "枯草", "藤蔓", "枯叶堆" -> "clear";
				case "箱子", "书架", "梯子", "床", "木桶", "门", "栅栏", "营火", "陷阱箱", "末影箱",
						"潜影盒", "楼梯", "台阶", "墙", "栏杆", "活板门", "脚手架" -> "dismantle";
				case "火把", "灵魂火把", "灯笼" -> "remove_fixture";
				default -> noun.endsWith("砖块") || noun.endsWith("石砖") ? "knock" : "break_block";
			};
		};
	}

	private Sentence object(Event event, Action action, String frame, LearningLevel level, Sentence original) {
		var names = DICTIONARY.entries.get(event.object());
		// A water bottle, an unknown component or a technical entry cannot inherit a generic noun.
		if (event.water() || names == null || names.use != null) return original;
		boolean beginner = level == BEGINNER;
		int index = beginner ? 0 : 1;
		String key = action.key() + "_" + event.key();
		if (action == WEAR_HEAD || action == WEAR_ARMOR) key += "_put_on";
		if (names.rule.equals("ore") && (action == BREAK_BLOCK || action == PICKAXE_MINING || frame.equals("mine"))) {
			Action ore = Evidence.match("break", event.object().substring("block/".length()), null);
			if (ore == MINE_COAL) {
				String coal = action == PICKAXE_MINING ? "pickaxe_coal" : "mine_coal";
				return line(coal, index, action, key + "_coal", EMPTY, EMPTY, vocabulary.name(event));
			}
			if (beginner && ore != null) {
				// Reuse the reviewed short name (铁矿, 铜矿, …) for hand and tool mining alike.
				var named = core(library.actions().get(ore).getFirst(), null, BEGINNER);
				return new Sentence("study_" + key + "_ore", named.chinese(), named.pinyin(),
						named.english(), action, vocabulary.name(event));
			}
		}
		// Keep the previous sentence IDs available to saved cards and replay history.
		if (beginner && action == HARVEST) key += "_harvested";
		if (beginner && (action == TILL || action == PICK_FLOWER)) key += "_one";
		if (!FRAMES.get(frame).get(index).getFirst().contains("{object}"))
			return line(frame, index, action, key, EMPTY, EMPTY, null);
		String name = beginner ? names.beginner : names.intermediate;
		if (action == FINISH_DIG && names.rule.equals("ore")) name = names.intermediate;
		// Mooshrooms are cows. Retain the precise type in the card detail.
		if ((action == FEED || action == DEFEAT) && event.object().equals("entity/minecraft:mooshroom"))
			name = "牛";
		if (action == FINISH_REMOVE && names.rule.equals("torch")) frame = "took_down";
		if (action == DEFEAT && PASSIVE.contains(event.object().substring("entity/minecraft:".length())))
			frame = "animal_result";
		// Making sandstone is more specific than the everyday 石头 used when mining stone.
		// Only describe the result here. A saved result does not establish its ingredients.
		if (action == CRAFT && (event.object().equals("item/minecraft:sandstone")
				|| event.object().equals("item/minecraft:red_sandstone"))) {
			return line("craft_sandstone", event.count() == 1 ? 0 : 1, action, key + "_sandstone",
					phrase(names.original), EMPTY, null);
		}
		if (event.object().endsWith("_pickaxe")) {
			name = names.intermediate;
			if (action == CRAFT && event.count() == 1) {
				var material = event.materialConfirmed() && !beginner ? MATERIALS.get(event.object()) : null;
				var noun = material == null ? objectPhrase(event, name, frame, names.rule) : material;
				return line("craft_pickaxe", material == null ? 0 : 1, action, key + "_pickaxe",
						noun, EMPTY, material != null || !name.equals(names.original) ? vocabulary.name(event) : null);
			}
			if (beginner) key += "_material";
		}
		// Keep the familiar noun while practising 把. Inventory and comparison views keep the colour.
		if (event.object().endsWith("_wool")) name = "羊毛";
		// A grass block has soil under the turf. Short grass is a separate plant.
		if (action == SHOVELING || action == BREAK_BLOCK) {
			if (event.object().equals("block/minecraft:grass_block")) name = "土";
			if (event.object().equals("block/minecraft:snow") || beginner && event.object().equals("block/minecraft:snow_block"))
				name = "雪";
		}
		if (action == BREAK_BLOCK) {
			if (beginner && (names.rule.equals("debarked_log") || names.rule.equals("solid_wood"))) name = "木头";
			// Classify both levels by the same object. Digging does not prove a shovel was used.
			frame = breakingFrame(names.rule, beginner ? name : names.beginner);
		}
		// A planted crop and the item in the inventory are different observations.
		if (action == PLACE) {
			if (beginner && event.object().equals("block/minecraft:grass_block")) name = "土";
			if (Vocabulary.door(event.object()) || event.object().equals("block/minecraft:ladder")) frame = "install";
			else if (beginner && FIXTURES.contains(name)) frame = "install";
			else if (names.rule.equals("torch")) frame = "place_torch";
			else if (names.rule.equals("seedling") || name.startsWith("种着的") || beginner && name.equals("花")) frame = "plant";
			else if (beginner && Set.of("土", "石头", "冰").contains(name)) frame = "place_one_block";
		}
		var noun = objectPhrase(event, name, frame, names.rule);
		// The crop and its dropped item can share a Chinese name (胡萝卜). Keep the crop answer.
		String detail = action == HARVEST || !noun.zh.equals(names.original) ? vocabulary.name(event) : null;
		if (beginner && (action == PICKUP || action == DROP || action == CRAFT)) {
			var single = PREFERRED.singular.get(name);
			// A lilac bush and a single poppy both simplify to 花. Only count single blossoms.
			if (single != null && (!name.equals("花") ||
					Vocabulary.removedPlant(event.object().replace("item/", "block/"), false) == PICK_FLOWER)) {
				if (event.count() == 1) {
					noun = single;
					key += "_one";
				} else {
					noun = new Phrase("一些" + noun.zh, "yì xiē " + noun.py, noun.en);
					key += "_some";
				}
			}
		}
		// A new action verb or plural answer must not replace a previously saved Anki card.
		if ((action == PLACE || action == BREAK_BLOCK) && !frame.equals(action.key()))
			key += "_" + (beginner && frame.equals("dig") ? "shoveling" : frame);
		if (action == SHOVELING && !name.equals(beginner ? names.beginner : names.intermediate)) key += "_short";
		if (event.count() > 1 && countable(event, phrase(name).en, names.rule)) key += "_many";
		if (!beginner && syllables(frame, index, noun, EMPTY) > level.syllables) index = 0;
		return line(frame, index, action, key + "_" + level.name().toLowerCase(Locale.ROOT), noun, EMPTY, detail);
	}

	private Phrase objectPhrase(Event event, String name, String frame, String rule) {
		if ((frame.equals("plant") || frame.equals("harvest")) && name.startsWith("种着的")) {
			// 种着的小麦 is useful for lookup. 我种了种着的小麦 would repeat the state in the verb.
			var term = DICTIONARY.terms.get(name);
			var py = term.pinyin.subList(3, term.pinyin.size());
			return new Phrase(name.substring(3), String.join(" ", py), term.english.replaceFirst("^growing ", ""));
		}
		var term = phrase(name);
		boolean loose = loose(term.en, rule);
		String english = (loose ? "" : "the ") + term.en;
		if (frame.equals("knock")) english = "the " + term.en;
		if ((frame.equals("plant") || frame.equals("pick_flower")) && name.equals("花")) english = "a flower";
		if (event.action() == PICKUP || event.action() == DROP || event.action() == CRAFT || event.action().transfer()) {
			boolean countable = countable(event, term.en, rule);
			if (!countable) english = "some " + term.en;
			else if (event.count() > 1) english = "some " + Vocabulary.plural(term.en);
			else if (event.action() == CRAFT)
				english = ("aeiou".indexOf(term.en.charAt(0)) >= 0 ? "an " : "a ") + term.en;
		}
		return new Phrase(name, term.py, english);
	}

	// 打败 fits a hostile opponent but sounds odd for a sheep or a fish.
	private static final Set<String> PASSIVE = Set.of("allay", "armadillo", "axolotl", "bat", "bee", "camel", "cat",
			"chicken", "cod", "copper_golem", "cow", "dolphin", "donkey", "fox", "frog", "glow_squid", "goat",
			"happy_ghast", "horse", "llama", "mooshroom", "mule", "nautilus", "ocelot", "panda", "parrot", "pig",
			"pufferfish", "rabbit", "salmon", "sheep", "skeleton_horse", "sniffer", "snow_golem", "squid", "strider",
			"tadpole", "trader_llama", "tropical_fish", "turtle", "villager", "wandering_trader", "wolf");

	private static boolean loose(String english, String rule) {
		return Set.of("log", "debarked_log", "ore", "leaves", "plank").contains(rule)
				|| Set.of("stone", "wool", "dirt", "sand", "snow", "clay", "gravel").contains(english);
	}

	private boolean countable(Event event, String english, String rule) {
		// The graded noun can change number or countability (oak log → wood).
		if (loose(english, rule)) return false;
		if (english.endsWith(" block") || english.startsWith("block of ") || english.endsWith("harness")
				|| Set.of("snow layer", "cluster of flowers", "spyglass").contains(english)) return true;
		if (english.endsWith("glass") || english.endsWith("grass") || english.endsWith("dirt")
				|| english.endsWith("sand") || english.endsWith("soil") || english.endsWith("terracotta")
				|| english.endsWith("hyphae") || english.endsWith("cinnabar") || english.endsWith("sulfur")
				|| Set.of("mud", "packed mud", "scaffolding", "farmland", "suspicious gravel",
					"pale hanging moss", "pointed dripstone", "mycelium", "dragon's breath").contains(english)) return false;
		return !vocabulary.wordFor(event).article().isEmpty();
	}

	private static int syllables(String frame, int index, Phrase noun, Phrase tool) {
		return fill(FRAMES.get(frame).get(index).getFirst(), noun.zh, tool.zh).length() - 1;
	}

	private Sentence attack(Event event, LearningLevel level) {
		var names = DICTIONARY.entries.get(event.object());
		boolean beginner = level == BEGINNER;
		var term = phrase(beginner ? names.beginner : names.intermediate);
		var noun = new Phrase(term.zh, term.py, "the " + term.en);
		String frame = "attack";
		int index = beginner ? 0 : 1;
		Phrase tool = EMPTY;
		String detail = names.original.equals(term.zh) ? null : vocabulary.name(event);
		String key = event.withoutTool().key();
		if (event.tool() != null && event.tool().endsWith("_sword")) {
			// The attack request proves a swing at the target, not a successful hit.
			frame = "slash";
			if (syllables(frame, index, noun, EMPTY) > level.syllables) index = 0;
			key = event.key() + "_slash";
			String sword = vocabulary.name(new Event(STRIKE, event.tool(), 1));
			detail = detail == null ? sword : detail + " / " + sword;
		} else if (!beginner && event.tool() != null) {
			var held = new Event(STRIKE, event.tool(), 1);
			var simple = shortTool(held);
			// A long name keeps its identifying details. Omit the tool before shortening the target.
			if (syllables("attack_with_tool", 0, noun, simple) <= level.syllables) {
				frame = "attack_with_tool";
				index = 0;
				tool = simple;
				key = event.key();
				if (!simple.zh.equals(vocabulary.wordFor(held).chinese()))
					detail = detail == null ? vocabulary.name(held) : detail + " / " + vocabulary.name(held);
			}
		}
		String unit = vocabulary.wordFor(event).classifier();
		if (!unit.isEmpty() && syllables(frame, index, noun, tool) + 2 <= level.syllables) {
			noun = new Phrase("这" + unit + term.zh, "zhè " + MEASURES.get(unit) + " " + term.py, "this " + term.en);
		}
		return line(frame, index, ATTACK, key + "_" + level.name().toLowerCase(Locale.ROOT), noun, tool, detail);
	}

	private Phrase shortTool(Event held) {
		String key = held.object();
		if (key.endsWith("_sword")) return new Phrase("剑", "jiàn", "a sword");
		if (key.endsWith("_axe")) return new Phrase("斧头", "fǔ tou", "an axe");
		if (key.endsWith("_spear")) return new Phrase("矛", "máo", "a spear");
		var word = vocabulary.wordFor(held);
		return new Phrase(word.chinese(), String.join(" ", word.pinyin()),
				word.article() + " " + word.english().toLowerCase(Locale.ROOT));
	}
}
