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
	public record Event(Action action, String object, int count, boolean water) {
		public Event(Action action, String object, int count) { this(action, object, count, false); }
		public String key() {
			return action.key() + "_" + object.replace("/minecraft:", "_") + (water ? "_water" : "");
		}
	}

	private final Map<String, Word> words = read("objects", new TypeToken<>() {});
	private final Map<String, String> measures = read("classifiers", new TypeToken<>() {});
	private final Map<String, List<List<String>>> templates = read("templates", new TypeToken<>() {});
	private record GearRule(String kind, String targets, List<List<String>> lines) {}
	private final Map<Action, Set<String>> gear = new EnumMap<>(Action.class);

	public Vocabulary() {
		Map<String, GearRule> rules = read("gear", new TypeToken<>() {});
		rules.forEach((name, rule) -> {
			var action = Action.valueOf(name.toUpperCase(Locale.ROOT));
			if (!action.generated || templates.putIfAbsent(name, rule.lines) != null || rule.lines.size() < 2)
				throw new IllegalArgumentException(name);
			var targets = new LinkedHashSet<String>();
			for (String key : rule.targets.split(" ")) {
				String object = rule.kind + "/minecraft:" + key;
				if (!words.containsKey(object) || !targets.add(object)) throw new IllegalArgumentException(object);
			}
			gear.put(action, Collections.unmodifiableSet(targets));
		});
	}

	List<Event> gearEvents() {
		var events = new ArrayList<Event>();
		gear.forEach((action, keys) -> keys.forEach(key -> events.add(new Event(action, key, 1))));
		return events;
	}

	private final Map<String, Integer> last = new HashMap<>();

	private static <T> T read(String file, TypeToken<T> type) {
		String path = "/assets/comprehensible-input/language/" + file + ".json";
		var stream = Objects.requireNonNull(Vocabulary.class.getResourceAsStream(path), path);
		try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
			return new Gson().fromJson(reader, type);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private Word wordFor(Event event) {
		if (!event.water) return words.get(event.object);
		return switch (event.object) {
			case "item/minecraft:potion" -> new Word("水瓶", List.of("shuǐ", "píng"), "Water Bottle", "a", "drink", "个");
			case "item/minecraft:splash_potion" -> new Word("喷溅型水瓶", List.of("pēn", "jiàn", "xíng", "shuǐ", "píng"), "Splash Water Bottle", "a", "item", "个");
			case "item/minecraft:lingering_potion" -> new Word("滞留型水瓶", List.of("zhì", "liú", "xíng", "shuǐ", "píng"), "Lingering Water Bottle", "a", "item", "个");
			default -> null;
		};
	}

	public String name(Event event) {
		Word word = wordFor(event);
		return word.chinese + " · " + word.english;
	}

	public Set<String> keys() { return Collections.unmodifiableSet(words.keySet()); }
	public void reset() { last.clear(); }

	public boolean supports(Event event) {
		if (event == null || event.count < 1) return false;
		Word word = wordFor(event);
		if (word == null || Set.of("item/minecraft:air", "block/minecraft:air", "block/minecraft:cave_air",
				"block/minecraft:void_air").contains(event.object)) return false;
		if (gear.containsKey(event.action)) return event.count == 1 && !event.water && gear.get(event.action).contains(event.object);
		if (event.count != 1 && switch (event.action) {
			case PLACE, BREAK_BLOCK, OPEN, EAT, FINISH_EATING, DRINK -> true;
			case LOOK -> !event.object.startsWith("item/");
			default -> false;
		}) return false;
		boolean item = event.object.startsWith("item/");
		boolean block = event.object.startsWith("block/");
		return switch (event.action) {
			case LOOK -> true;
			case HOLD, HAVE, DROP, CRAFT, PICKUP -> item;
			case BREAK_BLOCK, PLACE -> block;
			case OPEN -> block && (event.object.endsWith("shulker_box") ||
					Set.of("chest", "trapped_chest", "ender_chest", "barrel")
							.contains(event.object.substring("block/minecraft:".length())));
			case DRINK -> item && word.category.equals("drink") && !event.water;
			case EAT, FINISH_EATING -> item && word.category.equals("food");
			default -> false;
		};
	}

	public Sentence next(Event event, RandomGenerator random) {
		if (!supports(event)) throw new IllegalArgumentException("Invalid action and object: " + event);
		var variants = templates.get(event.action.key());
		int skip = last.getOrDefault(event.key(), -1);
		int index = random.nextInt(skip < 0 || variants.size() == 1 ? variants.size() : variants.size() - 1);
		if (skip >= 0 && index >= skip && variants.size() > 1) index++;
		last.put(event.key(), index);
		return render(event, index);
	}

	private static final String[] NUMBERS = {"零","一","二","三","四","五","六","七","八","九","十"};
	private static final String[] READINGS = {"líng","yī","èr","sān","sì","wǔ","liù","qī","bā","jiǔ","shí"};

	static String number(int n, List<String> py, boolean useLiang) {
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
					case "bamboo_sapling", "furnace", "torch", "redstone_torch", "soul_torch", "painting",
							"snowball", "cookie", "turtle_helmet", "stone", "cobblestone", "ice", "obsidian",
							"dirt", "cooked_cod", "cooked_salmon", "cooked_beef", "porkchop", "cooked_porkchop" -> true;
					default -> false;
				};
	}

	private static String plural(String noun) {
		if (noun.equals("book and quill")) return "books and quills";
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

	int variantCount(Event event) { return templates.get(event.action.key()).size(); }

	Sentence render(Event event, int index) {
		if (!supports(event)) throw new IllegalArgumentException("Unverified event: " + event);
		var template = templates.get(event.action.key()).get(index);
		String id = "obj_" + event.key() + "_" + index;
		if (!template.getFirst().contains("{object}")) {
			return new Sentence(id, template.getFirst(), List.of(template.get(1).split(" ")), template.get(2), event.action);
		}
		String suffix = template.size() > 3 ? template.get(3) : "";
		boolean soup = event.object.equals("item/minecraft:beetroot_soup");
		if (soup && (event.action == Action.EAT || event.action == Action.FINISH_EATING)) {
			template = List.of(template.getFirst().replace("吃", "喝"), template.get(1).replace("chī", "hē"), template.get(2));
		}
		Word word = wordFor(event);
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
			case HAVE -> event.count < 100;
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
		else if (event.count > 1 && !word.article.isEmpty()) id += "_many";
		return new Sentence(id, chinese, py, template.get(2).replace("{object}", english), event.action);
	}
}
