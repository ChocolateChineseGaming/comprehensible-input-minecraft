package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.LearningLevel.*;
import static org.junit.jupiter.api.Assertions.*;

class LearnerNarrationTest {
	private static final Vocabulary WORDS = new Vocabulary();
	private static final SentenceLibrary LIBRARY = SentenceLibrary.load();
	private static final LearnerNarration LINES = new LearnerNarration(LIBRARY, WORDS);

	private Event attack(String item, String target) {
		return WORDS.attack(item == null ? null : new Event(STRIKE, "item/minecraft:" + item, 1),
				new Event(ATTACK, "entity/minecraft:" + target, 1));
	}

	private Sentence study(Event e, LearningLevel level) {
		return LINES.event(e, level, WORDS.render(e, 0));
	}

	@Test void flowersFollowTheVisibleShapeAndTheObservedAction() {
		for (String id : List.of("blue_orchid", "azure_bluet", "lily_of_the_valley")) {
			String item = "item/minecraft:" + id;
			assertEquals("flowers", study(new Event(HOTBAR, item, 1), BEGINNER).english());
			for (int n : List.of(1, 4)) {
				var pickup = study(new Event(PICKUP, item, n), BEGINNER);
				assertEquals("我捡到了花。", pickup.chinese());
				assertEquals("I picked up some flowers.", pickup.english());
				assertEquals("我把东西扔出去了。", study(new Event(DROP, item, n), BEGINNER).chinese());
				for (Action a : List.of(HOLD, HAVE, LOOK)) {
					var query = new Event(a, item, n);
					for (int i = 0; i < WORDS.variantCount(query); i++) {
						var answer = WORDS.render(query, i);
						assertFalse(answer.chinese().contains("朵"));
						if (a == HAVE) assertTrue(answer.detail().endsWith(" × " + n));
					}
				}
			}
		}
		for (String id : List.of("pink_petals", "wildflowers")) {
			var place = new Event(PLACE, "block/minecraft:" + id, 1);
			assertEquals("我种了些小花。", study(place, BEGINNER).chinese());
			assertEquals("I planted some small flowers.", study(place, BEGINNER).english());
			assertEquals(id.equals("pink_petals") ? "我种了些粉色的花。" : "我种了些野花。", study(place, INTERMEDIATE).chinese());
			assertEquals(WORDS.name(place), study(place, INTERMEDIATE).detail());
		}
		var hanging = new Event(PLACE, "block/minecraft:spore_blossom", 1);
		assertEquals("我挂上了花。", study(hanging, BEGINNER).chinese());
		assertEquals("我挂上了孢子花。", study(hanging, INTERMEDIATE).chinese());
	}

	@Test void seedIconsDoNotTellUsHowManyIndividualSeedsThereAre() {
		for (String crop : List.of("melon", "pumpkin")) {
			String key = "item/minecraft:" + crop + "_seeds";
			String name = crop.equals("melon") ? "西瓜" : "南瓜";
			String py = crop.equals("melon") ? "xī guā" : "nán guā";
			for (int n : List.of(1, 2, 4, 64)) {
				var event = new Event(CRAFT, key, n);
				var basic = study(event, BEGINNER);
				var full = study(event, INTERMEDIATE);
				assertEquals("我拿出了种子。", basic.chinese());
				assertEquals("Wǒ ná chū le zhǒng zi", String.join(" ", basic.pinyin()));
				assertEquals("I took out some seeds.", basic.english());
				assertEquals("我取出了" + name + "种子。", full.chinese());
				assertEquals("Wǒ qǔ chū le " + py + " zhǒng zi", String.join(" ", full.pinyin()));
				assertEquals("I took out some " + crop + " seeds.", full.english());
				assertEquals(WORDS.name(event), basic.detail());
				assertEquals(WORDS.name(event), full.detail());
				assertNotEquals("study_craft_craft_item_melon_seeds_take_seed_one_1", full.id());
				assertTrue(HskGuide.analyze(basic).available());
				assertTrue(HskGuide.analyze(full).available());
				assertEquals("我捡到了" + name + "种子。", study(new Event(PICKUP, key, n), INTERMEDIATE).chinese());
			}
		}
	}

	@Test void targetComesFirstAndAnkiKeepsTheExactItem() {
		var cow = attack("iron_sword", "cow");
		var zombie = attack("iron_sword", "zombie");
		assertEquals("我在砍这头牛。", study(cow, BEGINNER).chinese());
		assertEquals("我用剑砍这头牛。", study(cow, INTERMEDIATE).chinese());
		assertEquals("我用铁剑攻击了一头牛。", study(cow, ORIGINAL).chinese());
		assertEquals("I attacked a cow with an iron sword.", study(cow, ORIGINAL).english());
		assertEquals("我在砍僵尸。", study(zombie, BEGINNER).chinese());
		var line = study(zombie, INTERMEDIATE);
		assertEquals("我用剑砍僵尸。", line.chinese());
		assertEquals("Wǒ yòng jiàn kǎn jiāng shī", String.join(" ", line.pinyin()));
		assertEquals("I'm slashing at the zombie with a sword.", line.english());
		assertTrue(new AnkiCard(line, "", null, null).fields().get("English").contains("铁剑 · Iron Sword"));
		assertNotEquals(line.id(), study(cow, INTERMEDIATE).id());
		assertNotEquals(line.id(), study(attack("diamond_sword", "zombie"), INTERMEDIATE).id());
		assertEquals("我在打这条鱼。", study(attack(null, "cod"), BEGINNER).chinese());
		assertEquals("我攻击了这条鳕鱼。", study(attack(null, "cod"), INTERMEDIATE).chinese());
		assertEquals("我在打这只羊。", study(attack(null, "sheep"), BEGINNER).chinese());
		assertEquals("我在打冻尸。", study(attack(null, "frostbite"), BEGINNER).chinese());
		assertEquals("我在打山羊。", study(attack(null, "goat"), BEGINNER).chinese());
	}

	@Test void incompatibleHeldItemsNeverReplaceOrInventTargets() {
		assertEquals(attack(null, "cow"), attack("apple", "cow"));
		assertEquals(attack(null, "cow"), attack("bow", "cow"));
		assertEquals(attack(null, "cow"), attack("unknown", "cow"));
		assertEquals(STRIKE, attack("iron_sword", "unknown").action());
		assertNull(attack(null, "unknown"));
		assertNull(attack("iron_sword", "arrow"));
		assertNull(WORDS.attack(new Event(STRIKE, "item/minecraft:iron_sword", 1), null));
		assertEquals("I attacked a nautilus.", WORDS.render(attack(null, "nautilus"), 1).english());
		assertFalse(WORDS.supports(new Event(ATTACK, "entity/minecraft:cow", 1, false, "item/minecraft:apple")));
		assertFalse(WORDS.supports(new Event(HOLD, "item/minecraft:apple", 1, false, "item/minecraft:iron_sword")));
		var session = new ActionSession();
		assertTrue(session.instant(attack("iron_sword", "cow")));
		assertFalse(session.instant(attack("iron_sword", "cow")));
		assertTrue(session.instant(attack("iron_sword", "zombie")));
	}

	@Test void everyLivingTargetAndHeldItemKeepsOneAlignedDescriptionAndNoInventedOutcome() {
		var targets = WORDS.keys().stream().map(k -> new Event(ATTACK, k, 1)).filter(WORDS::supports).toList();
		var tools = WORDS.keys().stream().map(k -> new Event(STRIKE, k, 1)).filter(WORDS::supports).toList();
		assertEquals(94, targets.size());
		assertEquals(23, tools.size());
		var ids = new HashSet<String>();
		for (var target : targets) {
			String name = WORDS.wordFor(target).chinese();
			for (var tool : tools) {
				var e = WORDS.attack(tool, target);
				for (int i = 0; i < WORDS.variantCount(e); i++) {
					var line = WORDS.render(e, i);
					assertTrue(ids.add(line.id()));
					assertTrue(line.chinese().contains(name) && line.chinese().contains(WORDS.wordFor(tool).chinese()));
					check(line);
				}
				for (var level : List.of(BEGINNER, INTERMEDIATE)) {
					var line = study(e, level);
					check(line);
					assertTrue(line.chinese().contains(name) || line.detail() != null && line.detail().contains(name));
					assertFalse(line.chinese().matches(".*(击中|打中|刺中|打到|杀死|打死|击败|击杀|伤害).*"));
					String verb = tool.object().endsWith("_sword") || tool.object().endsWith("_axe") ? "砍"
							: tool.object().endsWith(":mace") ? "砸" : "刺";
					assertTrue(line.chinese().contains(verb), line.toString());
					assertTrue(line.english().contains(" at "), line.toString());
					assertTrue(HskGuide.analyze(line).available(), line.toString());
					assertTrue(line.pinyin().size() <= (level == BEGINNER ? Math.max(6, name.length() + 3) : 9), line.toString());
				}
			}
		}
	}

	@Test void beginnerSandKeepsTheWholeNounAcrossDiggingAndPickup() {
		var sand = new Event(BREAK_BLOCK, "block/minecraft:sand", 1);
		var shovel = new Event(SHOVELING, sand.object(), 1);
		for (var original : LIBRARY.actions().get(DIG_SAND)) {
			var observation = new LearnerNarration.Observation(original, sand);
			var line = LINES.describe(observation, BEGINNER);
			assertEquals("我在挖沙子。", line.chinese());
			assertEquals(List.of("Wǒ", "zài", "wā", "shā", "zi"), line.pinyin());
			assertEquals("I'm digging up sand.", line.english());
			assertEquals("dig_sand", line.id());
			assertEquals(original.id().equals("dig_sand__alt") ? "我正在挖沙子。" : "我在挖沙子。",
					LINES.describe(observation, INTERMEDIATE).chinese());
			assertEquals(original, LINES.describe(observation, ORIGINAL));
			assertEquals(line.chinese(), study(sand, BEGINNER).chinese());
			assertEquals(line.chinese(), study(shovel, BEGINNER).chinese());
		}
		assertEquals("我捡到了沙子。", study(new Event(PICKUP, "item/minecraft:sand", 1), BEGINNER).chinese());
		assertEquals("我在挖红沙。", study(new Event(BREAK_BLOCK, "block/minecraft:red_sand", 1), BEGINNER).chinese());
	}

	@Test void beginnerFollowsReviewedWordsEvenIfTheLibraryIsReorderedOrAddsAShorterAlternative() {
		var groups = new java.util.EnumMap<Action, List<Sentence>>(Action.class);
		LIBRARY.actions().forEach((action, group) -> groups.put(action, group.reversed()));
		var shorter = new Sentence("sprint_short", "我在跑。", List.of("Wǒ", "zài", "pǎo"), "I'm running.", SPRINT);
		var running = new java.util.ArrayList<>(groups.get(SPRINT));
		running.addFirst(shorter);
		groups.put(SPRINT, running);
		var reordered = new LearnerNarration(new SentenceLibrary(groups), WORDS);
		for (var group : groups.values()) {
			for (var original : group) {
				assertEquals(LINES.core(group.getFirst(), null, BEGINNER), reordered.core(original, null, BEGINNER));
				assertEquals(original, reordered.core(original, null, ORIGINAL));
			}
		}
		assertEquals("我在跑步。", reordered.core(shorter, null, BEGINNER).chinese());
		assertEquals("我在坐船。", reordered.core(groups.get(RIDE_BOAT).getFirst(), null, BEGINNER).chinese());
		assertEquals("我在挖土。", reordered.core(groups.get(DIG_DIRT).getFirst(), null, BEGINNER).chinese());
	}

	@Test void keepVerbsAndTheSameFamiliarNounWhileChangingGrammar() {
		assertEquals("我在砍木头。", LINES.sample(BEGINNER).chinese());
		assertEquals("我在用斧头砍木头。", LINES.sample(INTERMEDIATE).chinese());
		assertFalse(LINES.sample(INTERMEDIATE).coreAudio());
		assertTrue(LINES.sample(ORIGINAL).coreAudio());
		for (String key : List.of("oak_log", "spruce_log", "white_wool", "red_wool")) {
			var e = new Event(PICKUP, "item/minecraft:" + key, 3);
			String familiar = key.endsWith("_log") ? "木头" : "羊毛";
			assertEquals("我捡到了" + familiar + "。", study(e, BEGINNER).chinese());
			assertEquals("我把" + familiar + "捡起来了。", study(e, INTERMEDIATE).chinese());
			assertEquals(WORDS.name(e), study(e, INTERMEDIATE).detail());
		}
		assertEquals("我在挖铁矿。", study(new Event(PICKAXE_MINING, "block/minecraft:deepslate_iron_ore", 1), BEGINNER).chinese());
		assertEquals("我在用镐挖铁矿石。", study(new Event(PICKAXE_MINING, "block/minecraft:deepslate_iron_ore", 1), INTERMEDIATE).chinese());
		assertEquals("我剪下了羊毛。", study(new Event(SHEAR_SHEEP, "item/minecraft:shears", 1), BEGINNER).chinese());
		assertEquals("我把箱子打开了。", study(new Event(OPEN, "block/minecraft:chest", 1), INTERMEDIATE).chinese());
		assertEquals("我吃完金苹果了。", study(new Event(FINISH_EATING, "item/minecraft:golden_apple", 1), BEGINNER).chinese());
		// The longer 把 form would exceed nine syllables. Keep the distinguishing property.
		assertEquals("我吃完有毒的土豆了。", study(new Event(FINISH_EATING, "item/minecraft:poisonous_potato", 1), INTERMEDIATE).chinese());
		assertEquals("我在喝奶。", LINES.core(LIBRARY.actions().get(DRINK_MILK).getFirst(), null, BEGINNER).chinese());
	}

	@Test void grassUnderfootIsNotAPlantAndHittingWoodIsNotChopping() {
		var turf = new Event(BREAK_BLOCK, "block/minecraft:grass_block", 1);
		var digging = study(turf, BEGINNER);
		assertEquals("我在挖土。", digging.chinese());
		assertEquals("Wǒ zài wā tǔ", String.join(" ", digging.pinyin()));
		assertEquals("I'm digging dirt.", digging.english());
		assertEquals("草方块 · Grass Block", digging.detail());
		assertTrue(new AnkiCard(digging, "", null, null).fields().get("English").contains(digging.detail()));
		assertEquals("我正在挖土。", study(turf, INTERMEDIATE).chinese());
		assertEquals(WORDS.render(turf, 0), study(turf, ORIGINAL));
		assertEquals("我放了一个草方块。", study(new Event(PLACE, turf.object(), 1), BEGINNER).chinese());
		assertEquals("I placed a block of stone.", study(new Event(PLACE, "block/minecraft:stone", 1), BEGINNER).english());
		for (var id : List.of("oak_log", "spruce_log", "birch_wood", "stripped_oak_log")) {
			var wood = new Event(BREAK_BLOCK, "block/minecraft:" + id, 1);
			var hit = study(wood, BEGINNER);
			assertEquals("我在敲木头。", hit.chinese());
			assertEquals("I'm hitting the wood.", hit.english());
			assertEquals(WORDS.name(wood), hit.detail());
			assertFalse(hit.chinese().contains("砍"));
		}
		assertEquals("我在拆箱子。", study(new Event(BREAK_BLOCK, "block/minecraft:chest", 1), BEGINNER).chinese());
		assertEquals("我在挖雪。", study(new Event(SHOVELING, "block/minecraft:snow_block", 1), BEGINNER).chinese());
		assertEquals("我在挖石头。", study(new Event(BREAK_BLOCK, "block/minecraft:granite", 1), BEGINNER).chinese());
	}

	@Test void onlyConfirmedPlantsAndObservedMovementHaveTheNewVocabulary() {
		for (var action : List.of(WALK, JUMP, CROUCH)) {
			var movement = LINES.movement(action, BEGINNER);
			var observation = new LearnerNarration.Observation(movement, null);
			assertEquals(movement, LINES.describe(observation, BEGINNER));
			assertFalse(movement.coreAudio());
			assertTrue(movement.pinyin().size() <= 6);
			check(LINES.describe(observation, INTERMEDIATE));
			assertNotEquals(movement.id(), LINES.describe(observation, INTERMEDIATE).id());
		}
		assertThrows(IllegalArgumentException.class, () -> LINES.movement(CHOPPING, BEGINNER));
		assertNull(Vocabulary.removedPlant("item/minecraft:poppy", false));
		assertNull(Vocabulary.removedPlant("block/other:poppy", false));
		for (String id : List.of("grass_block", "potted_poppy", "cherry_leaves", "wheat", "flowering_azalea")) {
			assertNull(Vocabulary.removedPlant("block/minecraft:" + id, false));
		}
		int plants = 0;
		for (String key : WORDS.keys()) {
			Action action = Vocabulary.removedPlant(key, false);
			if (action == null) continue;
			plants++;
			var e = new Event(action, key, 1);
			assertTrue(WORDS.supports(e));
			assertFalse(WORDS.supports(new Event(action, key, 2)));
			assertFalse(WORDS.supports(new Event(action == CLEAR_GRASS ? PICK_FLOWER : CLEAR_GRASS, key, 1)));
			var line = study(e, BEGINNER);
			boolean tall = Vocabulary.tallFlower(key);
			boolean cluster = key.endsWith(":pink_petals") || key.endsWith(":wildflowers");
			if (action == CLEAR_GRASS) {
				assertEquals("我除掉了草。", line.chinese());
				assertEquals("I cleared the grass.", line.english());
			} else if (tall) {
				assertTrue(line.chinese().startsWith("我拔掉了"));
				assertTrue(line.english().startsWith("I pulled up "));
			} else if (cluster) {
				assertEquals("我摘了些小花。", line.chinese());
				assertEquals("I picked some small flowers.", line.english());
			} else if (WORDS.singleBlossom(e)) {
				assertEquals("我摘了一朵花。", line.chinese());
				assertEquals("I picked a flower.", line.english());
			} else {
				assertTrue(List.of("我摘了花。", "我摘下了花。").contains(line.chinese()));
				assertTrue(line.english().startsWith("I picked "));
			}
			assertEquals(WORDS.name(e), line.detail());
			check(line);
			var intermediate = study(e, INTERMEDIATE);
			check(intermediate);
			if (action == PICK_FLOWER) {
				assertTrue(tall ? intermediate.chinese().endsWith("拔掉了。") : intermediate.chinese().startsWith("我摘"));
				boolean one = key.equals("block/minecraft:poppy") || key.equals("block/minecraft:red_tulip");
				assertEquals(one, intermediate.chinese().contains("一朵"));
				if (one) assertTrue(WORDS.singleBlossom(e));
				var observation = new LearnerNarration.Observation(WORDS.render(e, 0), e);
				assertEquals(line, LINES.describe(observation, BEGINNER));
				assertEquals(intermediate, LINES.describe(observation, INTERMEDIATE));
				assertTrue(HskGuide.analyze(intermediate).available());
			}
		}
		assertEquals(28, plants); // 26 flower blocks and two kinds of grass
	}

	@Test void harvestRequiresAMatureCropAndNeverClaimsAPickup() {
		for (var crop : java.util.Map.of("wheat", "小麦", "carrots", "胡萝卜", "beetroots", "甜菜", "potatoes", "土豆").entrySet()) {
			String block = "block/minecraft:" + crop.getKey();
			assertNull(Vocabulary.removedPlant(block, false));
			assertEquals(HARVEST, Vocabulary.removedPlant(block, true));
			var e = new Event(HARVEST, block, 1);
			var line = study(e, BEGINNER);
			boolean wheat = crop.getKey().equals("wheat");
			assertEquals((wheat ? "我收了" : "我收获了") + crop.getValue() + "。", line.chinese());
			var prefix = wheat ? List.of("Wǒ", "shōu", "le") : List.of("Wǒ", "shōu", "huò", "le");
			assertEquals(prefix, line.pinyin().subList(0, prefix.size()));
			assertTrue(line.english().startsWith("I harvested ") && !line.english().contains("growing"));
			assertEquals(WORDS.name(e), line.detail());
			assertEquals(wheat ? "我收获了小麦。" : "我把" + crop.getValue() + "收了。", study(e, INTERMEDIATE).chinese());
			assertFalse(WORDS.supports(new Event(HARVEST, block, 2)));
			assertNotEquals(line.id(), study(new Event(PLACE, block, 1), BEGINNER).id());
			var item = switch (crop.getKey()) {
				case "carrots" -> "carrot";
				case "potatoes" -> "potato";
				case "beetroots" -> "beetroot";
				default -> "wheat";
			};
			for (int count : List.of(1, 3)) {
				var pickup = new Event(PICKUP, "item/minecraft:" + item, count);
				var picked = study(pickup, BEGINNER);
				String noun = item.equals("beetroot") ? "甜菜根" : crop.getValue();
				boolean simple = wheat && count == 1;
				assertEquals((simple ? "我拿到了" : "我捡到了") + noun + "。", picked.chinese());
				assertTrue(picked.english().startsWith(simple ? "I got " : "I picked up "));
				assertEquals(List.of("Wǒ", simple ? "ná" : "jiǎn", "dào", "le"), picked.pinyin().subList(0, 4));
				assertNotEquals(line.id(), picked.id());
				assertFalse(WORDS.supports(new Event(HARVEST, pickup.object(), 1)));
				check(picked);
			}
		}
		assertNull(Vocabulary.removedPlant("item/minecraft:wheat", true));
		assertFalse(WORDS.supports(new Event(HARVEST, "block/minecraft:grass_block", 1)));
	}

	@Test void ordinaryDoorActionsAreSeparateFromContainersAndHeadedByTheActualVerb() {
		for (String key : List.of("oak_door", "bamboo_door", "copper_door", "oak_trapdoor", "oak_fence_gate")) {
			String block = "block/minecraft:" + key;
			assertFalse(WORDS.supports(new Event(OPEN, block, 1)));
			assertFalse(WORDS.supports(new Event(OPEN_DOOR, block, 2)));
			for (var level : List.of(BEGINNER, INTERMEDIATE, ORIGINAL)) {
				var open = study(new Event(OPEN_DOOR, block, 1), level);
				var close = study(new Event(CLOSE_DOOR, block, 1), level);
				check(open);
				check(close);
				assertTrue(open.chinese().contains("打开") && open.english().contains("opened"));
				assertEquals(open.chinese().replace("打开", "关上"), close.chinese());
				assertEquals(open.english().replace("opened", "closed"), close.english());
				assertNotEquals(open.id(), close.id());
			}
		}
		for (String key : List.of("block/minecraft:iron_door", "block/minecraft:iron_trapdoor",
				"block/minecraft:chest", "item/minecraft:oak_door", "block/minecraft:oak_fence")) {
			assertFalse(WORDS.supports(new Event(OPEN_DOOR, key, 1)));
			assertFalse(WORDS.supports(new Event(CLOSE_DOOR, key, 1)));
		}
		assertEquals("我打开了门。", study(new Event(OPEN_DOOR, "block/minecraft:oak_door", 1), BEGINNER).chinese());
		assertEquals("我把木门关上了。", study(new Event(CLOSE_DOOR, "block/minecraft:oak_door", 1), INTERMEDIATE).chinese());
		assertEquals("我把铜箱子打开了。", study(new Event(OPEN, "block/minecraft:oxidized_copper_chest", 1), INTERMEDIATE).chinese());
	}

	@Test void plantingInstallingAndDrinkingUseTheCorrectVerbAndKeepTheirEvidence() {
		var planted = new Event(PLACE, "block/minecraft:wheat", 1);
		assertEquals("我种了小麦。", study(planted, BEGINNER).chinese());
		var wheat = study(planted, INTERMEDIATE);
		assertEquals("我把小麦种下了。", wheat.chinese());
		assertEquals("Wǒ bǎ xiǎo mài zhòng xià le", String.join(" ", wheat.pinyin()));
		assertEquals("I planted wheat.", wheat.english());
		assertEquals(WORDS.name(planted), wheat.detail());
		assertEquals("我种了树苗。", study(new Event(PLACE, "block/minecraft:oak_sapling", 1), BEGINNER).chinese());
		assertEquals("我装上了门。", study(new Event(PLACE, "block/minecraft:oak_door", 1), BEGINNER).chinese());
		assertEquals("我把火把装在墙上了。", study(new Event(PLACE, "block/minecraft:wall_torch", 1), INTERMEDIATE).chinese());
		assertEquals("我在挖土。", study(new Event(SHOVELING, "block/minecraft:grass_block", 1), BEGINNER).chinese());
		assertEquals("我在喝甜菜汤。", study(new Event(EAT, "item/minecraft:beetroot_soup", 1), BEGINNER).chinese());
		assertEquals("我把甜菜汤喝完了。", study(new Event(FINISH_EATING, "item/minecraft:beetroot_soup", 1), INTERMEDIATE).chinese());
		assertEquals("我在吃炖蘑菇。", study(new Event(EAT, "item/minecraft:mushroom_stew", 1), BEGINNER).chinese());
		assertEquals("我在往上爬。", LINES.core(LIBRARY.actions().get(CLIMB_LADDER).getFirst(), null, BEGINNER).chinese());
		assertEquals("我在喝奶。", study(new Event(DRINK, "item/minecraft:milk_bucket", 1), BEGINNER).chinese());
		assertEquals("我耕了一块地。", study(new Event(TILL, "item/minecraft:iron_hoe", 1), BEGINNER).chinese());
		assertEquals("我铲出了一段土路。", study(new Event(MAKE_PATH, "item/minecraft:iron_shovel", 1), BEGINNER).chinese());
		assertEquals("我装上了按钮。", study(new Event(PLACE, "block/minecraft:stone_button", 1), BEGINNER).chinese());
		assertEquals("我在拆按钮。", study(new Event(BREAK_BLOCK, "block/minecraft:stone_button", 1), BEGINNER).chinese());
		for (String id : List.of("oak_button", "stone_button"))
			assertEquals("I'm removing the button.", study(new Event(BREAK_BLOCK, "block/minecraft:" + id, 1), BEGINNER).english());
		assertEquals("我在清理蜘蛛网。", study(new Event(BREAK_BLOCK, "block/minecraft:cobweb", 1), BEGINNER).chinese());
	}

	@Test void beginnerRestoresSpokenClassifiersOnlyWhenTheCountAndNounSupportThem() {
		var book = study(new Event(PICKUP, "item/minecraft:book", 1), BEGINNER);
		assertEquals("我拿到了一本书。", book.chinese());
		assertEquals("Wǒ ná dào le yì běn shū", String.join(" ", book.pinyin()));
		assertEquals("I got a book.", book.english());
		var books = study(new Event(PICKUP, "item/minecraft:book", 2), BEGINNER);
		assertEquals("我捡到了一些书。", books.chinese());
		assertEquals("I picked up some books.", books.english());
		assertNotEquals(book.id(), books.id());
		var bed = new Event(CRAFT, "item/minecraft:red_bed", 1);
		assertEquals("我做了一张床。", study(bed, BEGINNER).chinese());
		assertEquals(WORDS.name(bed), study(bed, BEGINNER).detail());
		assertEquals("我把东西扔出去了。", study(new Event(DROP, "item/minecraft:string", 1), BEGINNER).chinese());
		assertEquals("我做了几张纸。", study(new Event(CRAFT, "item/minecraft:paper", 3), BEGINNER).chinese());
		assertEquals("我拿到花了。", study(new Event(PICKUP, "item/minecraft:poppy", 1), BEGINNER).chinese());
		assertEquals("我捡到了花。", study(new Event(PICKUP, "item/minecraft:lilac", 1), BEGINNER).chinese());
		assertEquals("我拿到了木头。", study(new Event(PICKUP, "item/minecraft:oak_log", 1), BEGINNER).chinese());
	}

	@Test void craftingAndStackedItemsKeepGradedNounsAndNumberAgreement() {
		var planks = new Event(CRAFT, "item/minecraft:oak_planks", 4);
		assertEquals("我做了四块木板。", study(planks, BEGINNER).chinese());
		assertEquals("I made four wooden planks.", study(planks, BEGINNER).english());
		assertEquals("我把木板做好了。", study(planks, INTERMEDIATE).chinese());
		assertEquals(WORDS.name(planks), study(planks, BEGINNER).detail());
		var axes = new Event(CRAFT, "item/minecraft:iron_axe", 1);
		assertEquals("I made an axe.", study(axes, BEGINNER).english());
		assertEquals("I made an iron pickaxe.", study(new Event(CRAFT, "item/minecraft:iron_pickaxe", 1), BEGINNER).english());
		var torches = study(new Event(CRAFT, "item/minecraft:torch", 4), BEGINNER);
		assertEquals("我做了一些火把。", torches.chinese());
		assertEquals("I made some torches.", torches.english());
		assertEquals("I made some bookshelves.", study(new Event(CRAFT, "item/minecraft:bookshelf", 2), BEGINNER).english());
		assertEquals("I picked up some wooden doors.", study(new Event(PICKUP, "item/minecraft:oak_door", 3), INTERMEDIATE).english());
		assertEquals("I picked up some wood.", study(new Event(PICKUP, "item/minecraft:oak_log", 3), BEGINNER).english());
		assertEquals("I picked up some seeds.", study(new Event(PICKUP, "item/minecraft:wheat_seeds", 3), BEGINNER).english());
		assertEquals("我把土豆捡起来了。", study(new Event(PICKUP, "item/minecraft:potato", 3), INTERMEDIATE).chinese());
		assertEquals("I picked up some potatoes.", study(new Event(PICKUP, "item/minecraft:potato", 3), INTERMEDIATE).english());
		assertNotEquals(study(new Event(PICKUP, "item/minecraft:apple", 1), BEGINNER).id(),
				study(new Event(PICKUP, "item/minecraft:apple", 3), BEGINNER).id());
		for (var level : List.of(BEGINNER, INTERMEDIATE, ORIGINAL)) {
			var examples = LINES.examples(level);
			assertEquals(List.of(CHOPPING, ATTACK, PICKUP, PICKUP, OPEN_DOOR, CLOSE_DOOR, CRAFT, PLACE),
					examples.stream().map(Sentence::action).toList());
			examples.forEach(this::check);
		}
	}

	@Test void miningNamesTheDepositAndOnlyPickupsReportAnItem() {
		for (var kind : List.of("coal_ore", "deepslate_coal_ore")) {
			var hand = new Event(BREAK_BLOCK, "block/minecraft:" + kind, 1);
			var tool = new Event(PICKAXE_MINING, hand.object(), 1);
			var core = LIBRARY.actions().get(MINE_COAL).getFirst();
			assertEquals("我在挖煤。", LINES.core(core, hand, BEGINNER).chinese());
			assertEquals("我正在挖煤。", LINES.core(core, hand, INTERMEDIATE).chinese());
			assertEquals("我在挖煤。", study(hand, BEGINNER).chinese());
			assertEquals("我在挖煤。", study(tool, BEGINNER).chinese());
			assertEquals("我在用镐挖煤。", study(tool, INTERMEDIATE).chinese());
			assertEquals("I'm mining coal.", study(tool, BEGINNER).english());
			assertEquals(WORDS.name(tool), study(tool, BEGINNER).detail());
		}
		assertEquals("我在挖铜矿。", study(new Event(PICKAXE_MINING, "block/minecraft:copper_ore", 1), BEGINNER).chinese());
		assertEquals("我捡到了煤炭。", study(new Event(PICKUP, "item/minecraft:coal", 1), BEGINNER).chinese());
		assertEquals("我把煤炭捡起来了。", study(new Event(PICKUP, "item/minecraft:coal", 1), INTERMEDIATE).chinese());
		assertFalse(study(new Event(BREAK_BLOCK, "block/minecraft:coal_block", 1), BEGINNER).chinese().equals("我在挖煤。"));
	}

	@Test void hskFourUsesTheObservedVerbAndOnlyMentionsVerifiedIngredients() {
		var station = new Event(BREAK_BLOCK, "block/minecraft:crafting_table", 1);
		assertEquals("我在拆工作台。", study(station, BEGINNER).chinese());
		assertEquals("我正在拆工作台。", study(station, INTERMEDIATE).chinese());
		assertEquals("Wǒ zhèng zài chāi gōng zuò tái", String.join(" ", study(station, INTERMEDIATE).pinyin()));
		var sand = new Event(BREAK_BLOCK, "block/minecraft:sand", 1);
		assertEquals("我正在挖沙子。", study(sand, INTERMEDIATE).chinese());
		var crafted = new Event(CRAFT, "item/minecraft:stone_pickaxe", 1);
		var known = crafted.withCraftMaterial();
		assertEquals("我做了一把石镐。", study(crafted, BEGINNER).chinese());
		assertEquals("我做了一把石镐。", study(crafted, INTERMEDIATE).chinese());
		assertEquals("我用石头做了一把镐。", study(known, INTERMEDIATE).chinese());
		assertEquals("I made a pickaxe out of stone.", study(known, INTERMEDIATE).english());
		assertEquals("Wǒ yòng shí tou zuò le yì bǎ gǎo", String.join(" ", study(known, INTERMEDIATE).pinyin()));
		assertNotEquals(study(crafted, INTERMEDIATE).id(), study(known, INTERMEDIATE).id());
		assertEquals("我捡到了石镐。", study(new Event(PICKUP, crafted.object(), 1), BEGINNER).chinese());
		assertEquals("石镐", study(new Event(HOTBAR, crafted.object(), 1), BEGINNER).chinese());
		assertEquals(List.of("mù", "jiàn"), study(new Event(HOTBAR, "item/minecraft:wooden_sword", 1), BEGINNER).pinyin());
		assertThrows(IllegalArgumentException.class, () -> new Event(PICKUP, crafted.object(), 1).withCraftMaterial());
	}

	@Test void craftingSandstoneKeepsTheResultDistinctFromGenericStone() {
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			var one = study(new Event(CRAFT, "item/minecraft:sandstone", 1), level);
			assertEquals("我做了一块砂岩。", one.chinese());
			assertEquals("Wǒ zuò le yí kuài shā yán", String.join(" ", one.pinyin()));
			assertEquals("I made a block of sandstone.", one.english());
			assertEquals("我做了一块红砂岩。", study(new Event(CRAFT, "item/minecraft:red_sandstone", 1), level).chinese());
			var more = study(new Event(CRAFT, "item/minecraft:sandstone", 2), level);
			assertEquals("我做了一些砂岩。", more.chinese());
			assertNotEquals(one.id(), more.id());
		}
	}

	@Test void allNewlyEquippedItemsDescribePuttingThemOn() {
		var leggings = new Event(WEAR_ARMOR, "item/minecraft:golden_leggings", 1);
		assertEquals("我穿上了护腿。", study(leggings, BEGINNER).chinese());
		assertEquals("我把金护腿穿上了。", study(leggings, INTERMEDIATE).chinese());
		int seen = 0;
		for (var event : WORDS.gearEvents()) {
			if (event.action() != WEAR_ARMOR && event.action() != WEAR_HEAD) continue;
			seen++;
			for (var level : LearningLevel.values()) {
				var line = study(event, level);
				assertTrue(line.chinese().contains(event.action() == WEAR_HEAD ? "戴上了" : "穿上了"));
				assertTrue(line.english().startsWith("I put on "), line::english);
				assertTrue(line.id().contains("_put_on"));
			}
		}
		assertEquals(30, seen);
	}

	private void check(Sentence line) {
		assertEquals(line.characters().size(), line.pinyin().size());
		assertFalse(line.chinese().contains("{") || line.english().contains("{") || line.pinyin().contains("{object}"), line.toString());
	}

	@Test void supportedLiveActionsStayAlignedAcrossBothLevels() {
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			for (var group : LIBRARY.actions().values()) for (var line : group) check(LINES.core(line, null, level));
			for (String key : WORDS.keys()) {
				for (var action : List.of(PICKUP, CRAFT, OPEN, OPEN_DOOR, CLOSE_DOOR, PLACE, DROP, EAT, BREAK_BLOCK, WEAR_ARMOR, WEAR_HEAD, SHOVELING,
						PICKAXE_MINING, CLIPPING, ATTACK, FINISH_EATING, GUARD, SHIELD_BLOCK, TILL, STRIP_LOG, SHEAR_SHEEP,
						DRINK, MAKE_PATH, CLEAR_GRASS, PICK_FLOWER, HARVEST)) {
					var e = new Event(action, key, 1);
					if (WORDS.supports(e)) check(study(e, level));
					if (action == PICKUP || action == DROP || action == CRAFT) {
						var many = new Event(action, key, 4);
						if (WORDS.supports(many)) check(study(many, level));
					}
				}
			}
		}
	}
}
