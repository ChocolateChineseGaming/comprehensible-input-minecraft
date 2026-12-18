package com.plortinus.comprehensibleinput;

import com.google.gson.reflect.TypeToken;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import com.plortinus.comprehensibleinput.Vocabulary.Placement;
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
		if (line.action().fixed()) return fact(line.action(), level, observation.source());
		if (line.action().playerState()) return line;
		if (line.action().vehicleChange()) return vehicleChange(line.action(), level);
		if (line.action().learnerMovement()) return movement(line.action(), level);
		return line.action().generated ? event(observation.source(), level, line) : core(line, observation.source(), level);
	}

	public static Sentence playerState(Action action) {
		if (!action.playerState()) throw new IllegalArgumentException(action.key());
		return line(action.key(), 0, action, action.key(), EMPTY, EMPTY, null);
	}

	public static Sentence vehicleChange(Action action, LearningLevel level) {
		if (!action.vehicleChange()) throw new IllegalArgumentException(action.key());
		var reviewed = CorePhrases.find(action, level, null, null);
		if (reviewed != null) return reviewed;
		int variant = level == BEGINNER || FRAMES.get(action.key()).size() == 1 ? 0 : 1;
		return line(action.key(), variant, action, action.key(), EMPTY, EMPTY, null);
	}

	public Sentence movement(Action action, LearningLevel level) {
		if (!action.learnerMovement()) throw new IllegalArgumentException(action.key());
		return fact(action, level);
	}

	/** A complete observation with no guessed noun, inventory count or intent. */
	public static Sentence fact(Action action, LearningLevel level) {
		return fact(action, level, null);
	}

	public static Sentence fact(Action action, LearningLevel level, Event source) {
		if (!action.fixed() && !action.learnerMovement()) throw new IllegalArgumentException(action.key());
		var reviewed = CorePhrases.find(action, level, source, null);
		if (reviewed != null) return reviewed;
		String item = source != null && source.action() == action && source.count() == 1 ? source.object() : "";
		if (action == SPEAR_HIT && Vocabulary.attackTarget(item)) {
			var names = DICTIONARY.entries.get(item);
			var term = phrase(level == BEGINNER ? names.beginner : names.intermediate);
			var noun = new Phrase(term.zh, term.py, "the " + term.en);
			int index = level == BEGINNER || syllables("spear_hit_target", 1, noun, EMPTY) > level.syllables ? 0 : 1;
			String detail = term.zh.equals(names.original) ? null : names.original + " · " + phrase(names.original).en;
			return line("spear_hit_target", index, action, source.key() + "_" + level.name().toLowerCase(Locale.ROOT),
					noun, EMPTY, detail);
		}
		String frame = switch (action) {
			case CROSSBOW_FIREWORK -> source != null && source.action() == action && source.count() > 1
					&& "item/minecraft:crossbow".equals(source.object()) ? "firework_volley" : action.key();
			case POT_FLOWER -> level == ORIGINAL ? action.key()
					: Vocabulary.pottableFlower(item) ? "pot_blossom" : "pot_contents";
			case TALK_VILLAGER -> level == INTERMEDIATE ? "talk_with_villager" : action.key();
			case REMOVE_HELMET -> switch (item) {
				case "item/minecraft:leather_helmet" -> "remove_cap";
				case "item/minecraft:turtle_helmet" -> "remove_shell";
				default -> action.key();
			};
			case REMOVE_CHESTPLATE -> item.equals("item/minecraft:leather_chestplate") ? "remove_jacket" : action.key();
			case REMOVE_LEGGINGS -> item.equals("item/minecraft:leather_leggings") ? "remove_pants" : action.key();
			case THROW_POTION -> switch (item) {
				case "item/minecraft:splash_potion", "item/minecraft:lingering_potion" ->
						source.water() ? "throw_water" : "throw_potion";
				default -> "throw_bottle";
			};
			default -> action.key();
		};
		// The short form describes both levels exactly. Keep the ungraded reading intact.
		boolean shared = level == INTERMEDIATE && (action == ENTER_WATER || action == GAIN_LEVEL);
		int variant = level == BEGINNER || shared || FRAMES.get(frame).size() == 1 ? 0 : 1;
		// Changed readings must not reuse a saved card's SentenceKey.
		String key = switch (action) {
			case FILL_CAULDRON, FINISH_MILK, WASH_ARMOR, WASH_BANNER -> frame + "_result";
			case LEAVE_WATER, GAIN_XP, TRADE, SWAP_BOTH, FILL_LAVA -> variant == 0 ? frame + "_result" : frame;
			case MAKE_MAP -> variant == 0 ? frame + "_precise" : frame;
			case POT_FLOWER -> frame.equals("pot_blossom") && variant == 0 ? frame + "_placed" : frame;
			case DIVE -> variant == 1 ? frame + "_underwater" : frame;
			default -> frame;
		};
		return line(frame, variant, action, key, EMPTY, EMPTY, null);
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
	// Use a measure only when the number of containers is known.
	private static final Map<String, Phrase> CONTENTS = Map.of(
			"item/minecraft:water_bucket", new Phrase("一桶水", "yì tǒng shuǐ", "a bucket of water"),
			"item/minecraft:milk_bucket", new Phrase("一桶牛奶", "yì tǒng niú nǎi", "a bucket of milk"),
			"item/minecraft:lava_bucket", new Phrase("一桶熔岩", "yì tǒng róng yán", "a bucket of lava"),
			"item/minecraft:powder_snow_bucket", new Phrase("一桶细雪", "yì tǒng xì xuě", "a bucket of powder snow"),
			"item/minecraft:honey_bottle", new Phrase("一瓶蜂蜜", "yì píng fēng mì", "a bottle of honey"));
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
		var reviewed = CorePhrases.find(action, level, block, vocabulary);
		if (reviewed != null) return reviewed;
		int variant = level == BEGINNER ? 0 : 1;
		if (action == FOOD_FULL || action == FOOD_EMPTY || action == FOOD_LOW || action == FOOD_PARTIAL)
			return line(action.key(), variant, action, action.key() + "_bar", EMPTY, EMPTY, null);
		if (action == DIG_SAND && level == INTERMEDIATE && original.id().equals("dig_sand__alt"))
			return line("dig_sand_now", 0, action, "dig_sand_now", EMPTY, EMPTY, null);
		if (action == MINE_QUARTZ && level == BEGINNER)
			return line("mine_quartz", 0, action, "mine_quartz", EMPTY, EMPTY, block == null ? null : vocabulary.name(block));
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

	private static boolean smallFlowers(String object) {
		return object.endsWith(":pink_petals") || object.endsWith(":wildflowers");
	}

	// A single item may show several blossoms. Keep the precise plant name in lookup.
	private boolean pluralFlowers(Event event, String name) {
		if (smallFlowers(event.object())) return true;
		if (!name.equals("花")) return false;
		return switch (event.object().substring(event.object().indexOf(':') + 1)) {
			case "blue_orchid", "azure_bluet", "lily_of_the_valley", "peony", "lilac", "rose_bush" -> true;
			default -> false;
		};
	}

	public Sentence event(Event event, LearningLevel level, Sentence original) {
		if (level == ORIGINAL || event.action() == DROP) return original;
		var action = event.action();
		var reviewed = CorePhrases.find(action, level, event, vocabulary);
		if (reviewed != null) return reviewed;
		if (action == HOTBAR) {
			var names = DICTIONARY.entries.get(event.object());
			if (event.water() || names == null || names.use != null) return original;
			// A hotbar often holds more than one pickaxe. 木镐 and 铁镐 are
			// just as short as the generic noun and distinguish the selected tool.
			boolean material = event.object().endsWith("_pickaxe");
			String name = level == BEGINNER && !material ? names.beginner : names.intermediate;
			if (event.object().equals("item/minecraft:bucket")) name = "空桶";
			var term = DICTIONARY.terms.get(name);
			String detail = name.equals(names.original) ? null : vocabulary.name(event);
			String key = event.key() + (level == INTERMEDIATE && name.equals("空桶") ? "_empty" : "");
			boolean grouped = pluralFlowers(event, name);
			if (grouped) key += "_flowers";
			return new Sentence("study_" + key + "_" + level.name().toLowerCase(Locale.ROOT),
					name, term.pinyin, grouped && name.equals("花") ? "flowers" : term.english, HOTBAR, detail);
		}
		if (action == ATTACK) return attack(event, level);
		if (action == STRIKE) {
			String frame = switch (attackFrame(event.object())) {
				case "slash", "chop_at" -> "swing_blade";
				case "smash_at" -> "swing_mace";
				default -> "thrust";
			};
			return line(frame, level == BEGINNER ? 0 : 1, action, event.key() + "_" + frame,
					EMPTY, shortTool(event), vocabulary.name(event));
		}
		if (action == MAKE_PATH)
			return line("make_dirt_path", 0, action, event.key(), EMPTY, EMPTY, vocabulary.name(event));
		if (action == RING_BELL || action == PRESS_BUTTON || action == PULL_LEVER || action == TUNE_NOTE)
			return vocabulary.render(event, level == BEGINNER ? 0 : 1);
		if (action == OPEN_DOOR) return object(event, action, "open", level, original);
		if ((action == EAT || action == FINISH_EATING) && event.object().equals("item/minecraft:beetroot_soup"))
			return object(event, action, action == EAT ? "drink_soup" : "finish_soup", level, original);
		if (FRAMES.containsKey(action.key())) return object(event, action, action.key(), level, original);
		if (level == BEGINNER) {
			if (action == DRINK && event.object().equals("item/minecraft:milk_bucket"))
				return line("drink_milk", 0, action, event.key(), EMPTY, EMPTY, vocabulary.name(event));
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
				case "冰", "浮冰", "玻璃", "玻璃板", "南瓜", "西瓜", "冰晶", "冰锥", "硫黄尖锥", "海龟蛋",
						"嗅探兽蛋", "花盆", "陶瓦", "混凝土", "骨块" -> "knock";
				case "远古残骸", "铁块", "金块", "石英块", "红石块", "幽匿块" -> "mine";
				case "混凝土粉末" -> "dig";
				case "草" -> "weeding";
				case "蜘蛛网", "枯草", "藤蔓", "枯叶堆", "灌木", "萤火虫灌木丛", "浆果丛", "仙人掌",
						"树根", "覆地苔藓" -> "clear";
				case "箱子", "书架", "梯子", "床", "木桶", "门", "栅栏", "营火", "陷阱箱", "末影箱",
						"潜影盒", "楼梯", "台阶", "墙", "栏杆", "活板门", "脚手架" -> "dismantle";
				case "火把", "灵魂火把", "灯笼", "灵魂灯笼", "钟", "漏斗", "唱片机", "音符盒", "蜂巢",
						"侦测器", "投掷器", "发射器", "活塞", "黏性活塞", "标靶", "灵魂营火", "炼药锅",
						"讲台", "链条" -> "remove_fixture";
				default -> noun.endsWith("砖块") || noun.endsWith("石砖") ? "knock" : "break_block";
			};
		};
	}

	// Choose the verb from the block that was placed. Both levels must describe the
	// same action even if the longer name contains a colour or material.
	private static String placementFrame(Event event, Names names, boolean beginner) {
		String key = event.object();
		if (event.placement() == Placement.FROM_ITEM) {
			return switch (key) {
				case "block/minecraft:torchflower_crop", "block/minecraft:pitcher_crop" -> "plant";
				case "block/minecraft:cocoa" -> "plant_cocoa";
				case "block/minecraft:cave_vines" -> "plant_glow_berries";
				case "block/minecraft:powder_snow" -> "pour_powder_snow";
				case "block/minecraft:redstone_wire" -> "lay_redstone";
				default -> throw new IllegalArgumentException(key);
			};
		}
		if (Vocabulary.placements(key).contains(Placement.HANGING)) {
			if (event.placement() == Placement.HANGING) return "hang_lantern";
			return event.placement() == Placement.STANDING ? "place" : "install";
		}
		if (Vocabulary.stackablePlant(key)) {
			if (event.placement() == Placement.ROOT) return "plant";
			if (event.placement() == Placement.EXTENSION)
				return key.endsWith(":cactus") ? "add_cactus" : "add_cane";
			return "place"; // A saved event with no supporting block cannot prove planting.
		}
		if (key.endsWith(":cactus_flower")) return "place_cactus_flower";
		if (key.endsWith(":spore_blossom")) return "hang_blossom";
		if (smallFlowers(key)) return "plant_small_flowers";
		if (key.endsWith(":bamboo")) return "place_bamboo";
		if (key.endsWith(":grass_block")) return "place_grass";
		// These are placed blocks. Shovelling a path and tilling soil have their own events.
		if (key.endsWith(":dirt_path")) return "place_path";
		if (key.endsWith(":farmland")) return "place_farmland";
		String noun = beginner ? names.beginner : names.intermediate;
		if (Set.of("墙", "石墙", "栏杆", "铜栏杆").contains(noun)) return "place_section";
		if (beginner && Set.of("工作台", "箱子", "炉子").contains(noun)) return "place_one";
		if (key.endsWith(":scaffolding")) return "place_scaffolding";
		if (key.endsWith(":bell")) return "place_bell";
		if (key.endsWith("_wall_sign") || key.endsWith("_wall_hanging_sign")) return "wall_sign";
		if (key.endsWith("_hanging_sign")) return "hang_sign";
		if (key.endsWith("_sign")) return "stand_sign";
		if (key.endsWith(":wall_torch") || key.endsWith("_wall_torch")) return "wall_torch";
		if (names.rule.equals("torch")) return "place_torch";
		if (names.rule.equals("plank")) return "place_plank";
		if (names.rule.equals("rail")) return "lay_rail";
		if (key.endsWith("_bed")) return "place_bed";
		if (names.beginner.equals("地毯")) return "lay_carpet";
		if (key.endsWith("_wool")) return "place_wool";
		if (Vocabulary.door(key) || key.endsWith(":ladder") || key.endsWith("_fence")
				|| key.endsWith("glass_pane") || FIXTURES.contains(names.beginner)) return "install";
		// The hanging, decorative and clustered flowers were handled above.
		// A chorus flower planted on end stone grows into a chorus plant.
		if (names.rule.equals("seedling") || names.beginner.startsWith("种着的")
				|| Vocabulary.removedPlant(key, false) == PICK_FLOWER || key.equals("block/minecraft:pitcher_plant")
				|| key.equals("block/minecraft:azalea") || key.equals("block/minecraft:flowering_azalea")
				|| Set.of("block/minecraft:bamboo_sapling", "block/minecraft:sweet_berry_bush",
						"block/minecraft:pumpkin_stem", "block/minecraft:melon_stem",
						"block/minecraft:firefly_bush").contains(key)) return "plant";
		if (beginner && Set.of("土", "石头", "冰", "玻璃").contains(names.beginner)) return "place_one_block";
		return "place";
	}

	// Only use a classifier for an observed stack size and a reviewed pairing.
	// A server click may collect several results from one recipe.
	private Sentence countedResult(Event event, Names names, boolean beginner) {
		String id = event.object().substring("item/minecraft:".length());
		boolean single = event.count() == 1;
		String key = event.key() + (beginner ? "_basic" : "_intermediate");
		if (event.action() == PICKUP) {
			if (!single) return null;
			if (id.equals("milk_bucket") || id.equals("water_bucket") || id.equals("honey_bottle"))
				return line("pickup_" + id, beginner ? 0 : 1, PICKUP, key + "_contents",
						EMPTY, EMPTY, vocabulary.name(event));
			if (!beginner || !(id.equals("stick") || id.equals("apple"))) return null;
		} else if (single) {
			if (!beginner && id.equals("leather_leggings"))
				return line("craft_pants", 0, CRAFT, key + "_pants", EMPTY, EMPTY, vocabulary.name(event));
			boolean tool = id.endsWith("_axe") || id.endsWith("_shovel") || id.endsWith("_sword");
			boolean clothes = id.endsWith("_boots") || id.equals("leather_leggings");
			boolean basic = beginner && (names.beginner.equals("炉子") || id.endsWith("_hoe")
					|| Set.of("crafting_table", "chest", "barrel", "bookshelf", "campfire", "golden_apple").contains(id));
			if (!tool && !clothes && !basic && !id.equals("stick") && !id.equals("bucket")) return null;
		} else if (event.count() > 9) {
			return null;
		} else if (beginner && (id.equals("paper") || id.equals("bowl") || names.beginner.equals("木板"))) {
			String frame = names.beginner.equals("木板") ? "craft_planks" : "craft_" + id;
			return line(frame, 0, CRAFT, key + "_several", EMPTY, EMPTY, vocabulary.name(event));
		} else if (!(id.equals("stick") || id.endsWith("_door") || id.equals("torch"))) {
			return null;
		}
		var name = phrase(beginner ? names.beginner : names.intermediate);
		// The everyday noun 炉子 takes 个 here, independent of the exact inventory name.
		var unit = name.zh.equals("炉子") ? "个" : vocabulary.wordFor(event).classifier();
		String first = switch (unit) {
			case "个" -> "yí ge";
			case "扇" -> "yí shàn";
			case "把", "双", "根", "支", "条" -> "yì " + MEASURES.get(unit);
			default -> null;
		};
		if (first == null) return null;
		String english = unit.equals("双") || unit.equals("条") ? "a pair of " + name.en : indefinite(name.en);
		var noun = new Phrase((single ? "一" : "几") + unit + name.zh,
				(single ? first : "jǐ " + MEASURES.get(unit)) + " " + name.py,
				single ? english : "several " + Vocabulary.plural(name.en));
		return line(event.action().key(), 0, event.action(), key + (single ? "_single" : "_several"),
				noun, EMPTY, name.zh.equals(names.original) ? null : vocabulary.name(event));
	}

	// The offhand slot reports the item, not the stack size or how it was obtained.
	// A filled bucket cannot stack. A honey bottle or an empty bucket can.
	private Sentence carriedContainer(Event event, int index, String key) {
		String item = event.object();
		String detail = vocabulary.name(event);
		if (item.equals("item/minecraft:honey_bottle"))
			return line("bottled_honey", index, OFFHAND, key + "_honey", EMPTY, EMPTY, detail);
		if (item.equals("item/minecraft:bucket"))
			return line("carry_bucket", index, OFFHAND, key + "_empty",
					new Phrase("空桶", "kōng tǒng", "an empty bucket"), EMPTY, detail);
		if (!item.endsWith("_bucket")) return null;
		var contents = CONTENTS.get(item);
		if (contents != null)
			return line("carry_bucket", index, OFFHAND, key + "_carry", contents, EMPTY, detail);

		// Each creature bucket contains one animal. Use the animal's classifier, not the bucket's.
		String entity = item.replace("item/", "entity/").replaceFirst("_bucket$", "");
		var names = DICTIONARY.entries.get(entity);
		if (names == null || names.use != null) return null;
		var animal = phrase(index == 0 ? names.beginner : names.intermediate);
		var noun = Vocabulary.bucketFish(entity)
				? new Phrase("一条" + animal.zh, "yì tiáo " + animal.py, indefinite(animal.en))
				: new Phrase(animal.zh, animal.py, indefinite(animal.en));
		return line("bucket_creature", index, OFFHAND, key + "_inside", noun, EMPTY, detail);
	}

	private Sentence object(Event event, Action action, String frame, LearningLevel level, Sentence original) {
		var names = DICTIONARY.entries.get(event.object());
		// A water bottle, an unknown component or a technical entry cannot inherit a generic noun.
		if (event.water() || names == null || names.use != null) return original;
		boolean beginner = level == BEGINNER;
		int index = beginner ? 0 : 1;
		String key = action.key() + "_" + event.key();
		if (action == WEAR_HEAD || action == WEAR_ARMOR) key += "_put_on";
		if (!beginner && action == GUARD) key += "_raised";
		if (action == SHIELD_BLOCK) key += "_blocked";
		if (action == SHOOT_CROSSBOW && event.count() > 1) {
			frame = "crossbow_volley";
			key += "_volley";
		}
		if (!beginner && (action == WEAR_HEAD || action == WEAR_ARMOR)) {
			String leather = switch (event.object()) {
				case "item/minecraft:leather_helmet" -> "wear_cap";
				case "item/minecraft:leather_chestplate" -> "wear_jacket";
				case "item/minecraft:leather_leggings" -> "wear_pants";
				default -> null;
			};
			if (leather != null) return line(leather, 0, action, key + "_leather", EMPTY, EMPTY, vocabulary.name(event));
		}
		if (names.rule.equals("ore") && (action == BREAK_BLOCK || action == PICKAXE_MINING || frame.equals("mine"))) {
			Action ore = Evidence.match("break", event.object().substring("block/".length()), null);
			if (ore == MINE_COAL) {
				String coal = action == PICKAXE_MINING ? "pickaxe_coal" : "mine_coal";
				return line(coal, index, action, key + "_coal", EMPTY, EMPTY, vocabulary.name(event));
			}
			if (beginner && ore != null) {
				// Reuse the reviewed short name (铁矿, 铜矿, …) for hand and tool mining alike.
				var named = core(library.actions().get(ore).getFirst(), null, BEGINNER);
				return new Sentence("study_" + key + (ore == MINE_QUARTZ ? "_quartz" : "_ore"), named.chinese(), named.pinyin(),
						named.english(), action, vocabulary.name(event));
			}
		}
		// Keep the previous sentence IDs available to saved cards and replay history.
		if (beginner && action == HARVEST) key += "_harvested";
		if (action == PICK_FLOWER) {
			if (smallFlowers(event.object())) {
				var flowers = phrase(beginner ? names.beginner : names.intermediate);
				return line("pick_small_flowers", 0, action, key + (beginner ? "_small" : "_group"),
						flowers, EMPTY, vocabulary.name(event));
			}
			if (Vocabulary.tallFlower(event.object())) {
				frame = "pull_up";
				key += "_pull_up";
			} else if (beginner) {
				if (!names.beginner.equals("花"))
					return line("pick_blossom", 0, action, key + "_blossom", EMPTY, EMPTY, vocabulary.name(event));
				if (!vocabulary.singleBlossom(event))
					return line("pick_flowers", 0, action, key + "_flowers", EMPTY, EMPTY, vocabulary.name(event));
				key += "_one";
			}
		}
		if (beginner && action == TILL) key += "_one";
		if (Vocabulary.recoveredFromGrid(event)) {
			if (!beginner && event.object().equals("item/minecraft:netherite_ingot"))
				return line("take_ingots", 0, action, key + "_take_ingots", EMPTY, EMPTY, vocabulary.name(event));
			String output = switch (event.object()) {
				case "item/minecraft:honey_bottle" -> event.count() == 1 ? "take_honey" : "take_honey_many";
				case "item/minecraft:melon" -> event.count() == 1 ? "take_melon" : "craft_output";
				// The stack counts inventory units. Both icons show seeds in groups.
				case "item/minecraft:melon_seeds", "item/minecraft:pumpkin_seeds" -> "take_grid_seeds";
				default -> "craft_output";
			};
			String name = beginner ? names.beginner : names.intermediate;
			var noun = objectPhrase(event, name, output, names.rule);
			// Recovered items use their own wording even when a click combines several takes.
			return line(output, index, action, key + "_" + output + (event.count() > 1 ? "_many" : "_one"),
					noun, EMPTY, vocabulary.name(event));
		}
		if (action == CRAFT || action == PICKUP) {
			var counted = countedResult(event, names, beginner);
			if (counted != null) return counted;
		}
		if (action == OFFHAND) {
			var carried = carriedContainer(event, index, key);
			if (carried != null) return carried;
		}
		if (beginner && event.count() == 1 && (action == PICKUP
				|| action == STORE || action == TAKE_OUT || action == PUT_HOPPER || action == TAKE_HOPPER)) {
			var contents = CONTENTS.get(event.object());
			if (contents != null)
				return line(frame, 0, action, key + "_contents",
						contents, EMPTY, vocabulary.name(event));
		}
		if (action == FINISH_EATING && event.object().equals("item/minecraft:melon_slice"))
			return line("finish_melon", index, action, key + "_slice", EMPTY, EMPTY, vocabulary.name(event));
		if (action == CRAFT && event.object().equals("item/minecraft:coarse_dirt") && event.count() > 1)
			return line("craft_coarse_dirt", index, action, key + "_coarse", EMPTY, EMPTY, vocabulary.name(event));
		if (!FRAMES.get(frame).get(index).getFirst().contains("{object}"))
			return line(frame, index, action, key, EMPTY, EMPTY, null);
		String name = beginner ? names.beginner : names.intermediate;
		if (action == RELEASE_FISH && beginner) name = "鱼";
		// Keep the full colour. Longer colour names fit the same sentence without 的.
		if (action == PLACE_CUSHION && !beginner && syllables(frame, index, phrase(name), EMPTY) > level.syllables)
			name = names.original;
		if (name.equals("书与笔")) {
			name = "书和笔";
			key += "_pair";
		}
		if (!beginner && action == TAKE_HOPPER && Set.of("小麦", "苹果", "铁锭").contains(name)) {
			frame = "take_from_hopper";
			index = 0;
			key += "_from";
		}
		if ((action == FINISH_DIG || action == PICKUP) && names.rule.equals("ore")) name = names.intermediate;
		if (action == PICKUP && event.object().equals("item/minecraft:grass_block")) name = "草方块";
		if (action == PICKUP && event.object().equals("item/minecraft:leaf_litter"))
			return line("pickup_leaves", index, action, key + "_fallen", EMPTY, EMPTY, vocabulary.name(event));
		if ((action == PICKUP || action == BREAK_BLOCK || action == PLACE) && beginner && event.object().endsWith(":firefly_bush"))
			name = "灌木";
		// Record only newly disambiguated pickups here. The existing wool and
		// pickaxe aliases below already have saved keys.
		if (action == PICKUP && !name.equals(beginner ? names.beginner : names.intermediate)) key += "_precise";
		if (action == BREAK_BLOCK && beginner && event.object().endsWith(":soul_lantern")) name = "灯笼";
		// Mooshrooms are cows. Retain the precise type in the card detail.
		if ((action == FEED || action == DEFEAT) && event.object().equals("entity/minecraft:mooshroom"))
			name = "牛";
		if (action == FINISH_REMOVE && Vocabulary.knockedOff(event.object())) frame = "knock_off";
		else if (action == FINISH_REMOVE && names.rule.equals("torch")) frame = "took_down";
		else if (action == FINISH_REMOVE && !beginner) {
			if (event.object().equals("block/minecraft:ladder")) frame = "take_down_ladder";
			else key += "_removed";
		}
		if (action == DEFEAT && PASSIVE.contains(event.object().substring("entity/minecraft:".length())))
			frame = "animal_result";
		// Making sandstone is more specific than the everyday 石头 used when mining stone.
		// Only describe the result here. A saved result does not establish its ingredients.
		if (action == CRAFT && (event.object().equals("item/minecraft:sandstone")
				|| event.object().equals("item/minecraft:red_sandstone"))) {
			return line("craft_sandstone", event.count() == 1 ? 0 : 1, action, key + "_sandstone",
					phrase(names.original), EMPTY, null);
		}
		if (action == CRAFT && name.equals("石头"))
			return line("process_stone", 0, action, key + "_process", EMPTY, EMPTY, vocabulary.name(event));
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
			if (event.object().endsWith("_wool"))
				return line("dismantle_wool", index, action, key + "_wool", EMPTY, EMPTY, vocabulary.name(event));
			if (beginner && (names.rule.equals("debarked_log") || names.rule.equals("solid_wood"))) name = "木头";
			// A left click targets the cake, even when its candle is lit. Keep
			// the precise colour and block name in the card detail.
			if (names.rule.equals("candle_cake")) {
				name = "蛋糕";
				key += "_cake";
			}
			// Classify both levels by the same object. Digging does not prove a shovel was used.
			frame = breakingFrame(names.rule, beginner ? name : names.beginner);
			if (Vocabulary.removedPlant(event.object(), false) == PICK_FLOWER) {
				frame = Vocabulary.tallFlower(event.object()) ? "pull_plant" : "picking";
				if (beginner && frame.equals("picking") && !smallFlowers(event.object())) name = "花";
			}
			if (event.object().equals("block/minecraft:flowering_azalea")) frame = "clear";
			if (names.rule.equals("banner"))
				frame = event.object().endsWith("_wall_banner") ? "take_down_banner" : "remove_fixture";
			if (name.equals("地毯") || name.equals("白色的地毯")) frame = "take_up_carpet";
			if (event.object().equals("block/minecraft:moss_block")) frame = "dig_moss";
		}
		// A planted crop and the item in the inventory are different observations.
		if (action == PLACE) {
			frame = placementFrame(event, names, beginner);
			name = switch (event.object()) {
				case "block/minecraft:torchflower_crop" -> event.placement() == Placement.FROM_ITEM ? "火把花" : name;
				case "block/minecraft:pitcher_crop" -> event.placement() == Placement.FROM_ITEM ? "瓶子草" : name;
				case "block/minecraft:bamboo_sapling" -> "竹子";
				case "block/minecraft:pumpkin_stem" -> "南瓜";
				case "block/minecraft:melon_stem" -> "西瓜";
				case "block/minecraft:sweet_berry_bush" -> "甜浆果";
				case "block/minecraft:rose_bush", "block/minecraft:chorus_flower",
						"block/minecraft:open_eyeblossom", "block/minecraft:closed_eyeblossom",
						"block/minecraft:torchflower", "block/minecraft:wither_rose",
						"block/minecraft:golden_dandelion" -> beginner ? "花" : name;
				default -> name;
			};
			if (FRAMES.get(frame).size() == 1) index = 0;
			if (!FRAMES.get(frame).get(index).getFirst().contains("{object}"))
				return line(frame, index, action, key + "_" + frame, EMPTY, EMPTY, vocabulary.name(event));
		}
		var noun = objectPhrase(event, name, frame, names.rule);
		boolean inventoryResult = action == PICKUP || action == CRAFT;
		// Existing plural readings of 花 already used "some flowers".
		if (pluralFlowers(event, name) && !(inventoryResult && event.count() > 1 && name.equals("花")))
			key += "_flowers";
		// The crop and its dropped item can share a Chinese name (胡萝卜). Keep the crop answer.
		String detail = action == HARVEST || !noun.zh.equals(names.original) ? vocabulary.name(event) : null;
		if (beginner && inventoryResult) {
			var single = PREFERRED.singular.get(name);
			// Completing the picking action does not establish a blossom count.
			if (single != null && (!name.equals("花") || vocabulary.singleBlossom(event))) {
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
		if (!beginner && syllables(frame, index, noun, EMPTY) > level.syllables) {
			// The short beginner 摘了一朵… is only for a verified single blossom.
			if (frame.equals("pick_flower")) frame = "pick_named_flower";
			index = 0;
		}
		// Long intermediate lines can also fall back to variant 0.
		if (index == 0 && (action == STORE || action == PUT_HOPPER || action == OFFHAND)) key += "_direction";
		return line(frame, index, action, key + "_" + level.name().toLowerCase(Locale.ROOT), noun, EMPTY, detail);
	}

	private static String indefinite(String noun) {
		return ("aeiou".indexOf(noun.charAt(0)) >= 0 ? "an " : "a ") + noun;
	}

	private Phrase objectPhrase(Event event, String name, String frame, String rule) {
		if ((frame.equals("plant") || frame.equals("harvest")) && name.startsWith("种着的")) {
			// 种着的小麦 is useful for lookup. 我种了种着的小麦 would repeat the state in the verb.
			var term = DICTIONARY.terms.get(name);
			var py = term.pinyin.subList(3, term.pinyin.size());
			return new Phrase(name.substring(3), String.join(" ", py), term.english.replaceFirst("^growing ", ""));
		}
		var term = phrase(name);
		if (pluralFlowers(event, name)) {
			String flowers = name.equals("花") ? "flowers" : term.en;
			String article = switch (event.action()) {
				case PLACE -> "";
				case PICKUP, CRAFT -> "some ";
				default -> "the ";
			};
			return new Phrase(name, term.py, article + flowers);
		}
		boolean loose = loose(term.en, rule);
		String english = (loose ? "" : "the ") + term.en;
		if (event.action() == PLACE_CUSHION) english = indefinite(term.en);
		if (event.action() == RELEASE_FISH) english = name.equals("鱼") ? "a fish" : "the " + term.en;
		if (event.action() == BREAK_BLOCK && event.count() > 1) english = "the " + Vocabulary.plural(term.en);
		if (frame.equals("place_one_block") && name.equals("玻璃")) english = term.en;
		if (frame.equals("place_section")) english = term.en.replace("bars", "railing");
		if (frame.equals("knock")) english = "the " + term.en;
		if ((frame.equals("plant") || frame.equals("pick_flower")) && name.equals("花")) english = "a flower";
		if (frame.equals("plant")) {
			english = switch (name) {
				case "甘蔗", "竹子" -> term.en;
				case "仙人掌" -> "a cactus";
				case "火把花", "瓶子草" -> indefinite(term.en);
				case "南瓜" -> "pumpkins";
				case "西瓜" -> "melons";
				case "甜浆果" -> "a sweet berry bush";
				default -> english;
			};
		}
		if (frame.equals("place_bed") || frame.equals("lay_carpet") || frame.equals("lay_rail")
				|| frame.equals("place_one") || frame.equals("dig_moss")) english = indefinite(term.en);
		if (event.action() == PICKUP || event.action() == CRAFT || event.action().transfer()) {
			boolean countable = countable(event, term.en, rule);
			if (frame.equals("take_from_hopper")) {
				if (!countable) english = term.en;
				else if (event.count() > 1) english = Vocabulary.plural(term.en);
				else english = indefinite(term.en);
			} else if (!countable) english = "some " + term.en;
			else if (event.count() > 1) english = "some " + Vocabulary.plural(term.en);
			else if (event.action() == CRAFT) english = indefinite(term.en);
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

	private static String attackFrame(String weapon) {
		if (weapon.endsWith("_sword")) return "slash";
		if (weapon.endsWith("_axe")) return "chop_at";
		if (weapon.equals("item/minecraft:mace")) return "smash_at";
		if (weapon.endsWith("_spear") || weapon.equals("item/minecraft:trident")) return "thrust_at";
		throw new IllegalArgumentException("Unreviewed weapon: " + weapon);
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
		if (event.tool() != null) {
			// Keep the verb even when the target is too long to name the weapon as well.
			frame = attackFrame(event.tool());
			var held = new Event(STRIKE, event.tool(), 1);
			tool = shortTool(held);
			if (syllables(frame, index, noun, tool) > level.syllables) index = 0;
			key = event.key() + "_" + frame;
			detail = detail == null ? vocabulary.name(held) : detail + " / " + vocabulary.name(held);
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
