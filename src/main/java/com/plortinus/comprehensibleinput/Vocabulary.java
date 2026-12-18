package com.plortinus.comprehensibleinput;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.random.RandomGenerator;

public final class Vocabulary {
	public record Word(String chinese, List<String> pinyin, String english, String article, String category,
			String classifier, String countChinese, String countEnglish) {
		Word(String chinese, List<String> pinyin, String english, String article, String category, String classifier) {
			this(chinese, pinyin, english, article, category, classifier, null, null);
		}
	}
	public enum Placement { ROOT, EXTENSION, HANGING, STANDING, FROM_ITEM }

	// Older history entries have no placement evidence and default to unconfirmed ingredients.
	public record Event(Action action, String object, int count, boolean water, String tool, boolean materialConfirmed,
			Placement placement) {
		public Event(Action action, String object, int count, boolean water, String tool, boolean materialConfirmed) {
			this(action, object, count, water, tool, materialConfirmed, null);
		}
		public Event(Action action, String object, int count, boolean water, String tool) {
			this(action, object, count, water, tool, false);
		}
		public Event(Action action, String object, int count, boolean water) { this(action, object, count, water, null); }
		public Event(Action action, String object, int count) { this(action, object, count, false); }
		public String key() {
			return action.key() + "_" + object.replace("/minecraft:", "_") + (water ? "_water" : "")
					+ (tool == null ? "" : "_with_" + tool.replace("/minecraft:", "_"))
					+ (placement == null ? "" : "_" + placement.name().toLowerCase(Locale.ROOT));
		}
		public Event withPlacement(Placement evidence) {
			if (action != Action.PLACE || count != 1 || !placements(object).contains(Objects.requireNonNull(evidence)))
				throw new IllegalArgumentException("Invalid placement evidence for " + object);
			return new Event(action, object, count, water, tool, materialConfirmed, evidence);
		}
		public Event withoutTool() { return tool == null ? this : new Event(action, object, count, water); }
		public Event withCraftMaterial() {
			if (action != Action.CRAFT || count != 1 || !object.endsWith("_pickaxe"))
				throw new IllegalArgumentException("Expected a single crafted pickaxe");
			return new Event(action, object, count, water, tool, true);
		}
	}

	private final Map<String, Word> words = read("objects", new TypeToken<>() {});
	private final Map<String, String> measures = read("classifiers", new TypeToken<>() {});
	private final Map<String, List<List<String>>> templates = read("templates", new TypeToken<>() {});
	private record GearRule(String kind, String targets, String offlineTargets, List<List<String>> lines,
			List<List<String>> withTool) {}
	private static final Map<String, GearRule> GEAR = read("gear", new TypeToken<>() {});
	private static final Set<String> ATTACK_TARGETS = Set.of(GEAR.get("attack").targets.split(" "));
	private final Map<Action, Set<String>> gear = new EnumMap<>(Action.class);
	private final List<Event> offlineGear = new ArrayList<>();

	public Vocabulary() {
		GEAR.forEach((name, rule) -> {
			var action = Action.valueOf(name.toUpperCase(Locale.ROOT));
			if (!action.generated || templates.putIfAbsent(name, rule.lines) != null || rule.lines.size() < 2)
				throw new IllegalArgumentException(name);
			var targets = new LinkedHashSet<String>();
			for (String key : rule.targets.split(" ")) {
				String object = rule.kind + "/minecraft:" + key;
				if (!words.containsKey(object) || !targets.add(object)) throw new IllegalArgumentException(object);
			}
			gear.put(action, Collections.unmodifiableSet(targets));
			if (rule.withTool != null) {
				if (action != Action.ATTACK || rule.withTool.size() < 2) throw new IllegalArgumentException(name);
				templates.put("attack_with_tool", rule.withTool);
			}
			// Live combinations are composed on demand. Keep existing offline packs usable.
			for (String key : Objects.requireNonNullElse(rule.offlineTargets, rule.targets).split(" ")) {
				String object = rule.kind + "/minecraft:" + key;
				if (!targets.contains(object)) throw new IllegalArgumentException(object);
				offlineGear.add(new Event(action, object, 1));
			}
		});
	}

	List<Event> gearEvents() { return List.copyOf(offlineGear); }

	static boolean attackTarget(String key) {
		return key.startsWith("entity/minecraft:") && ATTACK_TARGETS.contains(key.substring("entity/minecraft:".length()));
	}

	public Event attack(Event held, Event target) {
		if (target == null || target.action != Action.ATTACK || !target.object.startsWith("entity/")
				|| target.count != 1 || target.water || target.tool != null) return null;
		boolean namedTool = held != null && held.action == Action.STRIKE && supports(held);
		// The mixin verifies LivingEntity before handing us an unknown modded type.
		if (!supports(target)) return namedTool && !words.containsKey(target.object) ? held : null;
		return namedTool ? new Event(Action.ATTACK, target.object, 1, false, held.object) : target;
	}

	private final Map<String, Integer> last = new HashMap<>();

	static <T> T read(String file, TypeToken<T> type) {
		String path = "/assets/comprehensible-input/language/" + file + ".json";
		var stream = Objects.requireNonNull(Vocabulary.class.getResourceAsStream(path), path);
		try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
			return new Gson().fromJson(reader, type);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	Word wordFor(Event event) {
		if (!event.water) return words.get(event.object);
		return switch (event.object) {
			case "item/minecraft:potion" -> new Word("水瓶", List.of("shuǐ", "píng"), "Water Bottle", "a", "drink", "个");
			case "item/minecraft:splash_potion" -> new Word("喷溅型水瓶", List.of("pēn", "jiàn", "xíng", "shuǐ", "píng"), "Splash Water Bottle", "a", "item", "个");
			case "item/minecraft:lingering_potion" -> new Word("滞留型水瓶", List.of("zhì", "liú", "xíng", "shuǐ", "píng"), "Lingering Water Bottle", "a", "item", "个");
			default -> null;
		};
	}

	// A picked plant is a block, but its item carries the reviewed classifier.
	boolean singleBlossom(Event event) {
		var item = words.get(event.object.replace("block/", "item/"));
		return item != null && item.classifier.equals("朵");
	}

	public Sentence lookup(Event event) {
		if (!supports(event) || event.action != Action.LOOK) throw new IllegalArgumentException("Invalid lookup");
		var word = wordFor(event);
		return new Sentence("name_" + event.key(), word.chinese, word.pinyin,
				word.english.toLowerCase(Locale.ROOT).replace("tnt", "TNT"), Action.LOOK);
	}

	public String name(Event event) {
		Word word = wordFor(event);
		return word.chinese + " · " + word.english;
	}

	public Set<String> keys() { return Collections.unmodifiableSet(words.keySet()); }
	public void reset() { last.clear(); }

	static boolean door(String key) {
		return key.endsWith("_door") || key.endsWith("_trapdoor") || key.endsWith("_fence_gate");
	}

	public static boolean stackablePlant(String key) {
		return key.equals("block/minecraft:sugar_cane") || key.equals("block/minecraft:cactus");
	}

	// A planted crop or a wire is a different object from the stack used to place it.
	// Only these exact pairs can supply the missing noun in a placement sentence.
	public static String placementItem(String block) {
		return switch (block) {
			case "block/minecraft:torchflower_crop" -> "minecraft:torchflower_seeds";
			case "block/minecraft:pitcher_crop" -> "minecraft:pitcher_pod";
			case "block/minecraft:cocoa" -> "minecraft:cocoa_beans";
			case "block/minecraft:cave_vines" -> "minecraft:glow_berries";
			case "block/minecraft:redstone_wire" -> "minecraft:redstone";
			case "block/minecraft:powder_snow" -> "minecraft:powder_snow_bucket";
			default -> null;
		};
	}

	public static List<Placement> placements(String key) {
		if (stackablePlant(key)) return List.of(Placement.ROOT, Placement.EXTENSION);
		if (key.equals("block/minecraft:lantern") || key.equals("block/minecraft:soul_lantern"))
			return List.of(Placement.HANGING, Placement.STANDING);
		return placementItem(key) == null ? List.of() : List.of(Placement.FROM_ITEM);
	}

	// 26.4 small_flowers. The broader flowers tag includes leaves, shrubs and a propagule.
	public static boolean pottableFlower(String key) {
		if (!key.startsWith("block/minecraft:")) return false;
		return switch (key.substring("block/minecraft:".length())) {
			case "poppy", "dandelion", "blue_orchid", "allium", "azure_bluet", "cornflower",
					"lily_of_the_valley", "oxeye_daisy", "red_tulip", "orange_tulip", "pink_tulip", "white_tulip",
					"open_eyeblossom", "closed_eyeblossom", "wither_rose", "torchflower", "golden_dandelion" -> true;
			default -> false;
		};
	}

	static boolean tallFlower(String key) {
		return switch (key) {
			case "block/minecraft:sunflower", "block/minecraft:lilac", "block/minecraft:peony",
					"block/minecraft:rose_bush" -> true;
			default -> false;
		};
	}

	// Avoid guessing from a drop. Only the original crop block knows whether it was mature.
	public static Action removedPlant(String block, boolean mature) {
		if (!block.startsWith("block/minecraft:")) return null;
		if (pottableFlower(block) || tallFlower(block)) return Action.PICK_FLOWER;
		return switch (block.substring("block/minecraft:".length())) {
			case "short_grass", "tall_grass" -> Action.CLEAR_GRASS;
			case "wheat", "potatoes", "carrots", "beetroots" -> mature ? Action.HARVEST : null;
			case "wildflowers", "pink_petals", "cactus_flower", "spore_blossom", "chorus_flower" -> Action.PICK_FLOWER;
			default -> null;
		};
	}

	public boolean supports(Event event) {
		if (event == null || event.count < 1) return false;
		if (event.placement != null && (event.action != Action.PLACE || event.count != 1
				|| !placements(event.object).contains(event.placement))) return false;
		if (event.materialConfirmed && (event.action != Action.CRAFT || event.count != 1
				|| !event.object.endsWith("_pickaxe"))) return false;
		if (event.tool != null && (event.action != Action.ATTACK || !gear.get(Action.STRIKE).contains(event.tool))) return false;
		Word word = wordFor(event);
		if (word == null || Set.of("item/minecraft:air", "block/minecraft:air", "block/minecraft:cave_air",
				"block/minecraft:void_air").contains(event.object)) return false;
		// One crossbow trigger can launch multiple arrows. The count is the confirmed projectile count.
		if (gear.containsKey(event.action)) return (event.count == 1 || event.action == Action.SHOOT_CROSSBOW)
				&& !event.water && gear.get(event.action).contains(event.object);
		if (event.count != 1 && switch (event.action) {
			case BREAK_BLOCK -> event.count > 4 || !(event.object.equals("block/minecraft:candle") || event.object.endsWith("_candle"));
			case PLACE, OPEN, OPEN_DOOR, CLOSE_DOOR, EAT, FINISH_EATING, DRINK -> true;
			case LOOK -> !event.object.startsWith("item/");
			default -> false;
		}) return false;
		boolean item = event.object.startsWith("item/");
		boolean block = event.object.startsWith("block/");
		return switch (event.action) {
			case RING_BELL -> event.count == 1 && event.object.equals("block/minecraft:bell");
			case PRESS_BUTTON -> event.count == 1 && block && event.object.endsWith("_button");
			case PULL_LEVER -> event.count == 1 && event.object.equals("block/minecraft:lever");
			case TUNE_NOTE -> event.count == 1 && event.object.equals("block/minecraft:note_block");
			case LOOK -> true;
			case HOTBAR -> item && event.count == 1;
			case HOLD, HAVE, DROP, CRAFT, PICKUP, STORE, TAKE_OUT, COLLECT_OUTPUT, PUT_HOPPER, TAKE_HOPPER -> item;
			case OFFHAND -> item && event.count == 1;
			case DEFEAT -> event.count == 1 && gear.get(Action.ATTACK).contains(event.object)
					&& !Set.of("entity/minecraft:player", "entity/minecraft:armor_stand",
							"entity/minecraft:mannequin").contains(event.object);
			case FEED -> event.count == 1 && FEEDABLE.contains(event.object);
			case TAME -> event.count == 1 && TAMABLE.contains(event.object);
			case PLACE_CUSHION -> event.count == 1 && !event.water && item && event.object.endsWith("_cushion");
			case RELEASE_FISH -> event.count == 1 && !event.water && bucketFish(event.object);
			case FINISH_DIG, FINISH_REMOVE -> event.count == 1 && finishedBlock(event.object) == event.action;
			case BREAK_BLOCK, PLACE -> block;
			case CLEAR_GRASS, PICK_FLOWER, HARVEST -> event.count == 1 && removedPlant(event.object, true) == event.action;
			case OPEN, CLOSE_STORAGE -> event.count == 1 && block && (event.object.endsWith("shulker_box") || event.object.endsWith("copper_chest") ||
					Set.of("chest", "trapped_chest", "ender_chest", "barrel")
							.contains(event.object.substring("block/minecraft:".length())));
			case OPEN_DOOR, CLOSE_DOOR -> block && !event.object.equals("block/minecraft:iron_door")
					&& !event.object.equals("block/minecraft:iron_trapdoor")
					&& door(event.object);
			case DRINK -> item && word.category.equals("drink") && !event.water;
			case EAT, FINISH_EATING -> item && word.category.equals("food");
			default -> false;
		};
	}

	public static boolean bucketFish(String object) {
		return switch (object) {
			case "entity/minecraft:cod", "entity/minecraft:salmon", "entity/minecraft:tropical_fish",
					"entity/minecraft:pufferfish" -> true;
			default -> false;
		};
	}

	private static final Set<String> TAMABLE = Set.of("entity/minecraft:wolf", "entity/minecraft:cat",
			"entity/minecraft:parrot", "entity/minecraft:horse", "entity/minecraft:donkey", "entity/minecraft:mule",
			"entity/minecraft:llama", "entity/minecraft:trader_llama", "entity/minecraft:nautilus",
			"entity/minecraft:zombie_nautilus");

	private static final Set<String> FEEDABLE = Set.of("entity/minecraft:cow", "entity/minecraft:sheep",
			"entity/minecraft:chicken", "entity/minecraft:pig", "entity/minecraft:rabbit", "entity/minecraft:goat",
			"entity/minecraft:mooshroom", "entity/minecraft:bee", "entity/minecraft:turtle", "entity/minecraft:frog",
			"entity/minecraft:sniffer", "entity/minecraft:armadillo");

	// Only a confirmed removal may use these result verbs. Harvesting and picking up
	// a drop are separate observations, even when the block vanished in one tick.
	static boolean knockedOff(String object) {
		return switch (object) {
			case "block/minecraft:flower_pot", "block/minecraft:icicle", "block/minecraft:mushroom_stem",
					"block/minecraft:brown_mushroom_block", "block/minecraft:red_mushroom_block" -> true;
			default -> false;
		};
	}

	public static Action finishedBlock(String object) {
		if (!object.startsWith("block/minecraft:")) return null;
		if (knockedOff(object)) return Action.FINISH_REMOVE;
		return switch (object.substring("block/minecraft:".length())) {
			case "sand", "red_sand", "dirt", "gravel", "clay", "mud", "snow", "snow_block", "stone", "deepslate",
					"cobblestone", "coal_ore", "iron_ore", "gold_ore", "diamond_ore", "copper_ore",
					"deepslate_coal_ore", "deepslate_iron_ore", "deepslate_diamond_ore" -> Action.FINISH_DIG;
			case "torch", "wall_torch", "ladder", "crafting_table", "furnace", "chest", "barrel",
					"smoker", "blast_furnace", "brewing_stand", "bookshelf", "scaffolding",
					"bee_nest", "dried_kelp_block" -> Action.FINISH_REMOVE;
			default -> null;
		};
	}

	public Sentence next(Event event, RandomGenerator random) {
		if (!supports(event)) throw new IllegalArgumentException("Invalid action and object: " + event);
		if (event.action == Action.HOTBAR || event.action == Action.DROP) return render(event, 0);
		var variants = variants(event);
		int skip = last.getOrDefault(event.key(), -1);
		int index = random.nextInt(skip < 0 || variants.size() == 1 ? variants.size() : variants.size() - 1);
		if (skip >= 0 && index >= skip && variants.size() > 1) index++;
		last.put(event.key(), index);
		return render(event, index);
	}

	private static final String[] NUMBERS = {"零","一","二","三","四","五","六","七","八","九","十"};
	private static final String[] READINGS = {"líng","yī","èr","sān","sì","wǔ","liù","qī","bā","jiǔ","shí"};

	static String number(int n, List<String> py, boolean useLiang) {
		if (n < 0 || n > 9999) throw new IllegalArgumentException("Unsupported count: " + n);
		if (n >= 100) {
			int unit = n >= 1000 ? 1000 : 100;
			String prefix = number(n / unit, py, useLiang) + (unit == 1000 ? "千" : "百");
			py.add(unit == 1000 ? "qiān" : "bǎi");
			int rest = n % unit;
			if (rest == 0) return prefix;
			if (rest < unit / 10) prefix += number(0, py, false);
			// 10 starts with 十, but 110 ends in 一十. Only a standalone 2 takes 两.
			if (rest >= 10 && rest < 20) prefix += number(1, py, false);
			return prefix + number(rest, py, false);
		}
		if (n == 0) {
			py.add(READINGS[0]);
			return NUMBERS[0];
		}
		if (useLiang && n == 2) {
			py.add("liǎng");
			return "两";
		}
		String result = "";
		if (n >= 20) {
			result += NUMBERS[n / 10];
			py.add(READINGS[n / 10]);
		}
		if (n >= 10) {
			result += "十";
			py.add("shí");
		}
		if (n % 10 != 0) {
			result += NUMBERS[n % 10];
			py.add(READINGS[n % 10]);
		}
		return result;
	}

	// Preserve existing Anki keys unless the counted wording was corrected.
	private static boolean revisedCount(String object) {
		String key = object.substring(object.indexOf(':') + 1);
		return key.endsWith("_log") || (key.startsWith("potted_") && key.endsWith("_sapling"))
				|| switch (key) {
					case "bamboo_sapling", "furnace", "torch", "redstone_torch", "soul_torch", "painting", "powder_snow_bucket",
							"snowball", "cookie", "turtle_helmet", "stone", "cobblestone", "ice", "obsidian",
							"dirt", "cooked_cod", "cooked_salmon", "cooked_beef", "porkchop", "cooked_porkchop" -> true;
					default -> false;
				};
	}

	static String plural(String noun) {
		if (noun.equals("book and quill")) return "books and quills";
		if (noun.endsWith("shelf")) return noun.substring(0, noun.length() - 1) + "ves";
		if (noun.equals("rabbit foot")) return "rabbit feet";
		if (noun.endsWith("fungus")) return noun.substring(0, noun.length() - 2) + "i";
		if (noun.equals("cactus")) return "cacti";
		if (noun.startsWith("bucket containing ")) return "buckets" + noun.substring("bucket".length());
		if (noun.equals("bottle o' enchanting")) return "bottles o' enchanting";
		int of = noun.indexOf(" of ");
		if (of >= 0) return plural(noun.substring(0, of)) + noun.substring(of);
		int with = noun.indexOf(" with ");
		if (with >= 0) {
			String cargo = noun.substring(with + 6);
			return plural(noun.substring(0, with)) + " with " + (cargo.startsWith("a ") ? plural(cargo.substring(2)) : cargo);
		}
		if (noun.endsWith("fish") || noun.endsWith("sheep") || noun.endsWith("salmon") || noun.endsWith("cod")) return noun;
		if (noun.endsWith("potato") || noun.matches(".*(ch|sh|s|x|z)$")) return noun + "es";
		if (noun.matches(".*[^aeiou]y$")) return noun.substring(0, noun.length() - 1) + "ies";
		return noun + "s";
	}

	// A grid output proves what was taken. Gems, crops and raw materials can be
	// recovered from a storage block. A single ingot also has distinct recipes.
	static boolean recoveredFromGrid(Event event) {
		if (event.action != Action.CRAFT) return false;
		return switch (event.object) {
			case "item/minecraft:wheat", "item/minecraft:coal", "item/minecraft:diamond",
					"item/minecraft:emerald", "item/minecraft:dried_kelp", "item/minecraft:melon",
					"item/minecraft:melon_seeds", "item/minecraft:pumpkin_seeds", "item/minecraft:honey_bottle",
					"item/minecraft:raw_iron", "item/minecraft:raw_copper", "item/minecraft:raw_gold",
					"item/minecraft:redstone", "item/minecraft:lapis_lazuli", "item/minecraft:slime_ball" -> true;
			case "item/minecraft:iron_ingot", "item/minecraft:copper_ingot", "item/minecraft:gold_ingot",
					"item/minecraft:netherite_ingot", "item/minecraft:iron_nugget", "item/minecraft:copper_nugget",
					"item/minecraft:gold_nugget" -> event.count > 1;
			default -> false;
		};
	}

	private List<List<String>> variants(Event event) {
		if (recoveredFromGrid(event)) return templates.get("collect_output");
		if (event.action == Action.FINISH_REMOVE && knockedOff(event.object)) return templates.get("knock_off");
		return templates.get(event.tool == null ? event.action.key() : "attack_with_tool");
	}

	int variantCount(Event event) { return event.action == Action.HOTBAR ? 1 : variants(event).size(); }

	public Sentence render(Event event, int index) {
		if (!supports(event)) throw new IllegalArgumentException("Unverified event: " + event);
		if (event.action == Action.HOTBAR) {
			if (index != 0) throw new IndexOutOfBoundsException(index);
			Word word = wordFor(event);
			return new Sentence("obj_" + event.key(), word.chinese, word.pinyin,
					word.english.toLowerCase(Locale.ROOT).replace("tnt", "TNT"), event.action);
		}
		var template = variants(event).get(index);
		if (event.tool != null) {
			Word tool = words.get(event.tool);
			template = List.of(template.getFirst().replace("{tool}", tool.chinese),
					template.get(1).replace("{tool}", String.join(" ", tool.pinyin)),
					template.get(2).replace("{tool}", tool.article + " " + tool.english.toLowerCase(Locale.ROOT)));
		}
		// History retains the actual stack in the observation. Every ordinary drop teaches one sentence.
		String id = event.action == Action.DROP ? "study_drop_any_0" : "obj_" + event.key() + "_" + index;
		if (recoveredFromGrid(event)) id += "_output";
		if (event.action == Action.WEAR_HEAD || event.action == Action.WEAR_ARMOR) id += "_put_on";
		if (!template.getFirst().contains("{object}")) {
			return new Sentence(id, template.getFirst(), List.of(template.get(1).split(" ")), template.get(2), event.action);
		}
		String suffix = template.size() > 3 ? template.get(3) : "";
		boolean soup = event.object.equals("item/minecraft:beetroot_soup");
		if (soup && (event.action == Action.EAT || event.action == Action.FINISH_EATING)) {
			template = List.of(template.getFirst().replace("吃", "喝"), template.get(1).replace("chī", "hē"), template.get(2));
		}
		Word word = wordFor(event);
		// Say the conjunction naturally. Lookup and the inventory detail keep the registry name.
		if (event.object.equals("item/minecraft:writable_book")) {
			word = new Word("书和笔", List.of("shū", "hé", "bǐ"), word.english, word.article, word.category, "");
			id += "_pair";
		}
		if (event.action == Action.DRINK) {
			word = switch (event.object) {
				case "item/minecraft:milk_bucket" -> new Word("牛奶", List.of("niú", "nǎi"), "milk", "", "drink", "");
				case "item/minecraft:honey_bottle" -> new Word("蜂蜜", List.of("fēng", "mì"), "honey", "", "drink", "");
				case "item/minecraft:ominous_bottle" -> new Word("不祥之瓶里的液体",
						List.of("bù", "xiáng", "zhī", "píng", "lǐ", "de", "yè", "tǐ"),
						"the liquid from an ominous bottle", "", "drink", "");
				default -> word;
			};
		}
		var py = new ArrayList<>(List.of(template.get(1).split(" ")));
		String noun = word.english.toLowerCase(Locale.ROOT).replace("tnt", "TNT");
		if (word.category.equals("vehicle") && !noun.endsWith(" with TNT")) {
			noun = noun.replace(" with ", " with a ");
		}
		String english = word.article.isEmpty() ? noun : event.count > 1 ? plural(noun) : word.article + " " + noun;
		String quantity = "";
		String chineseNoun = word.chinese;
		boolean countable = !word.classifier.isEmpty() && switch (event.action) {
			case BREAK_BLOCK, EAT, DRINK, SHOVELING, PICKAXE_MINING, CLIPPING, STRIKE, WEAR_HEAD, WEAR_ARMOR -> false;
			case HAVE -> event.count <= 9999;
			default -> event.count == 1;
		};
		if (countable) {
			quantity = number(event.count, py, true) + word.classifier;
			py.add(Objects.requireNonNull(measures.get(word.classifier)));
			if (word.countChinese != null) chineseNoun = word.countChinese;
			String counted = word.countEnglish == null ? noun : word.countEnglish;
			String article = word.countEnglish == null ? word.article : "aeiou".indexOf(counted.charAt(0)) >= 0 ? "an" : "a";
			english = event.count == 1 ? article + " " + counted : event.count + " " + plural(counted);
		}
		// Counted names are prefixes, e.g. 一片西瓜 for the inventory item 西瓜片.
		py.addAll(word.pinyin.subList(0, chineseNoun.codePointCount(0, chineseNoun.length())));
		if (!suffix.isEmpty()) py.addAll(List.of(suffix.split(" ")));
		String chinese = template.getFirst().replace("{object}", quantity + chineseNoun);
		if (event.action == Action.LOOK || !suffix.isEmpty() || (event.action == Action.DRINK && event.object.endsWith(":ominous_bottle"))) id += "_v2";
		if (countable) id += (revisedCount(event.object) ? "_unit2" : "") + "_n" + event.count;
		else if (event.action == Action.HAVE) id += "_qty" + event.count;
		else if (event.count > 1 && !word.article.isEmpty()) id += "_many";
		// The inventory counts game items. A stack of wheat does not tell us how
		// many stalks, grains or bundles it represents. Keep that count visual.
		String detail = event.action == Action.HAVE && !countable ? wordFor(event).chinese + " × " + event.count : null;
		return new Sentence(id, chinese, py, template.get(2).replace("{object}", english), event.action, detail);
	}
}
