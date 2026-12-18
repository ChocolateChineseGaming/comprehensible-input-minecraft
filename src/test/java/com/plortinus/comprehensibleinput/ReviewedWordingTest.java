package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.LearnerNarration.Observation;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import com.plortinus.comprehensibleinput.VoicePack.Reading;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.LearningLevel.*;
import static org.junit.jupiter.api.Assertions.*;

/** The same observation must keep its meaning across variants, history and study levels. */
class ReviewedWordingTest {
	private static final SentenceLibrary LIBRARY = SentenceLibrary.load();
	private static final Vocabulary WORDS = new Vocabulary();
	private static final LearnerNarration LINES = new LearnerNarration(LIBRARY, WORDS);
	private static final Map<Reading, List<String>> TEXT = ReleaseReadings.collect(LIBRARY, WORDS);

	static {
		SerenaReadings.collect(LIBRARY, WORDS).forEach(TEXT::putIfAbsent);
	}

	@Test void dropHasOneAnswerAndAnkiKeyButPreservesTheConfirmedStack(@TempDir Path temp) {
		var sample = item(DROP, "apple", 1);
		var shared = WORDS.render(sample, 0);
		assertEquals("我把东西扔出去了。", shared.chinese());
		assertEquals("Wǒ bǎ dōng xi rēng chū qu le", String.join(" ", shared.pinyin()));
		assertEquals("I dropped something.", shared.english());
		var fields = new AnkiCard(shared, "", null, null).fields();
		assertEquals("minecraft:zh:study_drop_any_0", fields.get("SentenceKey"));
		var settings = new LearningSettings(temp.resolve("learning.json"));
		assertTrue(settings.mark(shared));
		var random = new java.util.Random(1);
		for (String key : WORDS.keys()) {
			for (int count : List.of(1, 16, 64)) {
				var event = new Event(DROP, key, count);
				if (!WORDS.supports(event)) continue;
				var observed = new Observation(WORDS.next(event, random), event);
				for (var level : LearningLevel.values()) assertEquals(shared, LINES.describe(observed, level));
			}
		}
		var water = new Event(DROP, "item/minecraft:potion", 1, true);
		assertTrue(WORDS.supports(water));
		assertEquals(shared, WORDS.render(water, 0));
		var stack = item(DROP, "snowball", 16);
		var answer = say(stack, INTERMEDIATE);
		assertTrue(settings.understood(answer));
		assertFalse(settings.understood(LearnerNarration.fact(THROW_SNOWBALL, BEGINNER)));
		var card = new AnkiCard(answer, "", null, null);
		assertEquals(fields, card.fields());
		var file = temp.resolve("history.jsonl");
		try (var log = new ActionLog(file)) {
			log.add(card, new Observation(shared, sample), ActionLog.Status.SHOWN, BEGINNER);
			log.add(card, new Observation(shared, stack), ActionLog.Status.QUIET, INTERMEDIATE);
		}
		try (var log = new ActionLog(file)) {
			var entries = log.find(ActionLog.Filter.ALL, "扔出去");
			assertEquals(2, entries.size());
			assertEquals(stack, entries.getFirst().observation().source());
			assertEquals(sample, entries.getLast().observation().source());
			assertEquals(ActionLog.Status.QUIET, entries.getFirst().status());
		}
	}

	private static Event item(Action action, String name, int count) {
		return new Event(action, "item/minecraft:" + name, count);
	}

	private static Event block(Action action, String name) {
		return new Event(action, "block/minecraft:" + name, 1);
	}

	private static Sentence check(Sentence line, LearningLevel level, String chinese) {
		assertEquals(chinese, line.chinese());
		assertTrue(line.id().startsWith("study_"), line.id());
		assertEquals(line.pinyin(), TEXT.get(new Reading(chinese, level.speechRate)), chinese);
		var lesson = HskGuide.analyze(line);
		assertTrue(lesson.available(), chinese);
		assertNotNull(lesson.focus(), chinese);
		assertEquals(String.join(" ", line.pinyin()), String.join(" ", lesson.words().stream()
				.map(HskGuide.Word::pinyin).toList()), chinese);
		return line;
	}

	private static Sentence check(Event event, LearningLevel level, String chinese) {
		var expected = LINES.event(event, level, WORDS.render(event, 0));
		for (int i = 0; i < WORDS.variantCount(event); i++) {
			var original = WORDS.render(event, i);
			var saved = new Observation(original, event);
			assertEquals(expected, LINES.describe(saved, level));
			assertEquals(original, LINES.describe(saved, ORIGINAL));
		}
		return check(expected, level, chinese);
	}

	private static Sentence say(Event event, LearningLevel level) {
		return LINES.event(event, level, WORDS.render(event, 0));
	}

	@Test void carryingContainersDoesNotImplyFillingThemOrSwappingHands() {
		var water = check(item(OFFHAND, "water_bucket", 1), BEGINNER, "我拿着一桶水。");
		assertEquals("Wǒ ná zhe yì tǒng shuǐ", String.join(" ", water.pinyin()));
		assertEquals("I'm holding a bucket of water.", water.english());
		assertEquals(OFFHAND, water.action());
		assertEquals("2.72", HskGuide.analyze(water).focus());
		var intermediate = check(item(OFFHAND, "water_bucket", 1), INTERMEDIATE, "我提着一桶水。");
		assertEquals("Wǒ tí zhe yì tǒng shuǐ", String.join(" ", intermediate.pinyin()));
		assertEquals("I'm carrying a bucket of water.", intermediate.english());
		check(item(OFFHAND, "milk_bucket", 1), BEGINNER, "我提着一桶牛奶。");
		check(item(OFFHAND, "bucket", 1), BEGINNER, "我拿着铁桶。");
		check(item(OFFHAND, "honey_bottle", 1), BEGINNER, "瓶子里有蜂蜜。");
		check(item(OFFHAND, "honey_bottle", 1), INTERMEDIATE, "瓶子里装着蜂蜜。");
		var fish = check(item(OFFHAND, "cod_bucket", 1), BEGINNER, "桶里有一条鱼。");
		assertEquals("Tǒng lǐ yǒu yì tiáo yú", String.join(" ", fish.pinyin()));
		assertEquals("There's a fish in the bucket.", fish.english());
		assertEquals("1.55", HskGuide.analyze(fish).focus());
		var cod = check(item(OFFHAND, "cod_bucket", 1), INTERMEDIATE, "桶里装着一条鳕鱼。");
		assertEquals("2.60", HskGuide.analyze(cod).focus());
		for (String key : WORDS.keys()) {
			var event = new Event(OFFHAND, key, 1);
			if (!WORDS.supports(event)) continue;
			for (var level : List.of(BEGINNER, INTERMEDIATE)) {
				var line = say(event, level);
				assertFalse(line.chinese().contains("拿着装着"), line.chinese());
				if (key.endsWith("_bucket")) {
					assertFalse(line.chinese().contains("副手"), line.chinese());
					check(line, level, line.chinese());
				}
			}
		}
	}

	@Test void carryingWaterIsDistinctFromFillingAndPouringAtBothLevels(@TempDir Path directory) {
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			var carried = say(item(OFFHAND, "water_bucket", 1), level);
			var filled = check(LearnerNarration.fact(FILL_WATER, level), level,
					level == BEGINNER ? "我打了一桶水。" : "我用铁桶打了水。");
			var poured = check(LearnerNarration.fact(POUR_WATER, level), level,
					level == BEGINNER ? "我把水倒出来了。" : "我把桶里的水倒出来了。");
			assertEquals(FILL_WATER, filled.action());
			assertEquals(POUR_WATER, poured.action());
			assertEquals(level == BEGINNER ? "1.39" : "1.57", HskGuide.analyze(filled).focus());
			assertEquals("3.69", HskGuide.analyze(poured).focus());
			var file = directory.resolve(level.name() + ".json");
			assertTrue(new LearningSettings(file).mark(carried));
			var saved = new LearningSettings(file);
			assertTrue(saved.understood(carried));
			assertFalse(saved.understood(filled));
			assertFalse(saved.understood(poured));
		}
	}

	@Test void filledContainersSayWhatIsInsideWhenOneItemWasObserved() {
		check(item(STORE, "milk_bucket", 1), BEGINNER, "我把一桶牛奶放进去了。");
		check(item(TAKE_OUT, "honey_bottle", 1), BEGINNER, "我拿出了一瓶蜂蜜。");
		check(item(DROP, "water_bucket", 1), BEGINNER, "我把东西扔出去了。");
		var stack = say(item(TAKE_OUT, "honey_bottle", 3), BEGINNER);
		assertFalse(stack.chinese().contains("一瓶"));
		assertNotEquals(stack.id(), say(item(TAKE_OUT, "honey_bottle", 1), BEGINNER).id());
	}

	@Test void stoneProcessingAndBlockVerbsDescribeTheObservedOperation() {
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			check(item(CRAFT, "granite", 1), level, "我加工了石头。");
			String prefix = level == BEGINNER ? "我在" : "我正在";
			check(block(BREAK_BLOCK, "piston"), level, prefix + "拆活塞。");
			check(block(BREAK_BLOCK, "gold_block"), level, prefix + "挖金块。");
		}
	}

	@Test void confirmedRemovalDoesNotImplyPickingAnythingUp() {
		var results = Map.of(
				"flower_pot", List.of("我敲掉了花盆。", "我把花盆敲掉了。"),
				"icicle", List.of("我敲掉了冰锥。", "我把冰锥敲掉了。"),
				"mushroom_stem", List.of("我敲掉了蘑菇柄。", "我把蘑菇柄敲掉了。"),
				"brown_mushroom_block", List.of("我敲掉了蘑菇方块。", "我敲掉了棕色蘑菇方块。"),
				"red_mushroom_block", List.of("我敲掉了蘑菇方块。", "我敲掉了红色蘑菇方块。"),
				"bee_nest", List.of("我拆掉了蜂巢。", "我把蜂巢拆掉了。"),
				"dried_kelp_block", List.of("我拆掉了干海带块。", "我把干海带块拆掉了。"));
		results.forEach((key, lines) -> {
			Event event = block(FINISH_REMOVE, key);
			assertEquals(FINISH_REMOVE, Vocabulary.finishedBlock(event.object()));
			assertFalse(WORDS.supports(block(FINISH_DIG, key)));
			assertFalse(WORDS.supports(new Event(FINISH_REMOVE, event.object(), 2)));
			for (var level : List.of(BEGINNER, INTERMEDIATE)) {
				var result = check(event, level, lines.get(level == BEGINNER ? 0 : 1));
				assertNotEquals(say(block(BREAK_BLOCK, key), level).id(), result.id());
				assertFalse(result.english().contains("picked up"));
			}
		});
		for (String key : List.of("dragon_egg", "turtle_egg", "sniffer_egg", "brown_mushroom", "red_mushroom",
				"beehive", "honeycomb_block", "kelp", "ice_crystal", "sulfur_spike", "candle_cake")) {
			assertNull(Vocabulary.finishedBlock("block/minecraft:" + key), key);
		}
		assertNull(Vocabulary.finishedBlock("item/minecraft:icicle"));
		assertNull(Vocabulary.finishedBlock("block/other:icicle"));
		assertTrue(WORDS.supports(block(LOOK, "dragon_egg")));
		assertTrue(WORDS.supports(block(PLACE, "dragon_egg")));
	}

	@Test void verbsFollowTheActualBlockAndItsMounting() {
		for (var entry : Map.of("ice_crystal", "冰晶", "sulfur_spike", "硫黄尖锥", "icicle", "冰锥",
				"turtle_egg", "海龟蛋", "sniffer_egg", "嗅探兽蛋").entrySet()) {
			var target = block(BREAK_BLOCK, entry.getKey());
			check(target, BEGINNER, "我在敲" + entry.getValue() + "。");
			check(target, INTERMEDIATE, "我正在敲" + entry.getValue() + "。");
		}
		check(block(BREAK_BLOCK, "bee_nest"), BEGINNER, "我在拆蜂巢。");
		check(block(BREAK_BLOCK, "red_banner"), BEGINNER, "我在拆旗子。");
		check(block(BREAK_BLOCK, "red_wall_banner"), BEGINNER, "我在取下旗子。");
		check(block(BREAK_BLOCK, "red_banner"), INTERMEDIATE, "我正在拆红色的旗子。");
		check(block(BREAK_BLOCK, "red_wall_banner"), INTERMEDIATE, "我在取下红色的旗子。");
	}

	@Test void candlesShareOneTargetButTheCakeAndEggsKeepTheirOwnMeaning() {
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			var cake = block(BREAK_BLOCK, "orange_candle_cake");
			var line = check(cake, level, level == BEGINNER ? "我在破坏蛋糕。" : "我正在破坏蛋糕。");
			assertEquals(WORDS.name(cake), line.detail());
			assertEquals("I'm breaking the cake.", line.english());
			assertNotEquals(say(block(BREAK_BLOCK, "cake"), level).id(), line.id());
			for (String key : List.of("candle", "red_candle")) {
				var one = block(BREAK_BLOCK, key);
				var single = say(one, level);
				assertTrue(single.english().endsWith("candle."));
				for (int n : List.of(2, 3, 4)) {
					var many = check(new Event(BREAK_BLOCK, one.object(), n), level, single.chinese());
					assertNotEquals(single.id(), many.id());
					assertEquals(single.english().replace("candle.", "candles."), many.english());
				}
				assertFalse(WORDS.supports(new Event(BREAK_BLOCK, one.object(), 5)));
				assertFalse(WORDS.supports(new Event(PLACE, one.object(), 4)));
			}
		}
		for (String key : List.of("red_candle_cake", "candle_cake", "turtle_egg", "stone"))
			assertFalse(WORDS.supports(new Event(BREAK_BLOCK, "block/minecraft:" + key, 4)));
		assertFalse(WORDS.supports(item(BREAK_BLOCK, "red_candle", 2)));
	}

	@Test void fixedActionsKeepTheirEvidenceAndOriginalWording() {
		for (var e : Map.of(TRADE, "交易成功了。", SWAP_BOTH, "我手里的东西对调了。",
				POT_FLOWER, "花盆里有东西了。", FILL_LAVA, "我装了一桶岩浆。").entrySet()) {
			check(LearnerNarration.fact(e.getKey(), BEGINNER), BEGINNER, e.getValue());
		}
		for (var e : Map.of(TALK_VILLAGER, "我跟村民说话了。", ENTER_WATER, "我进到水里了。",
				GAIN_LEVEL, "我升级了。", POT_FLOWER, "我往花盆里放了东西。").entrySet()) {
			var saved = new Observation(LearnerNarration.fact(e.getKey(), BEGINNER), null);
			check(LINES.describe(saved, INTERMEDIATE), INTERMEDIATE, e.getValue());
		}
		assertEquals("我换手了。", LearnerNarration.fact(SWAP_HANDS, BEGINNER).chinese());
		assertEquals("我打开了交易界面。", LearnerNarration.fact(TRADE_MENU, BEGINNER).chinese());
		assertEquals("我获得了经验值。", LearnerNarration.fact(GAIN_XP, INTERMEDIATE).chinese());
		assertEquals("我跟村民交谈了。", LearnerNarration.fact(TALK_VILLAGER, ORIGINAL).chinese());
		assertEquals("我的经验等级提高了。", LearnerNarration.fact(GAIN_LEVEL, ORIGINAL).chinese());
		assertEquals("我把两手的东西对调了。", LearnerNarration.fact(SWAP_BOTH, INTERMEDIATE).chinese());
	}

	@Test void quantitiesDescribeOnlyTheStackTakenFromTheResultSlot() {
		for (var e : Map.of("paper", "几张纸", "bowl", "几个碗", "oak_planks", "几块木板").entrySet()) {
			for (int count : List.of(2, 3, 4, 9)) {
				boolean exact = count == 4 && !e.getKey().equals("paper");
				String amount = exact ? e.getValue().replace("几", "四") : e.getValue();
				var line = check(item(CRAFT, e.getKey(), count), BEGINNER, "我做了" + amount + "。");
				assertEquals(exact ? "1.39" : "2.76", HskGuide.analyze(line).focus());
			}
			for (int count : List.of(1, 10, 64))
				assertFalse(say(item(CRAFT, e.getKey(), count), BEGINNER).chinese().contains("几"));
		}
		assertEquals("我做了一张纸。", say(item(CRAFT, "paper", 1), BEGINNER).chinese());
		assertEquals("我做了一个碗。", say(item(CRAFT, "bowl", 1), BEGINNER).chinese());
		check(item(CRAFT, "furnace", 1), BEGINNER, "我做了一个炉子。");
		check(item(CRAFT, "iron_hoe", 1), BEGINNER, "我做了一把锄头。");
		assertFalse(say(item(CRAFT, "furnace", 2), BEGINNER).chinese().contains("一个"));
		check(item(CRAFT, "netherite_ingot", 9), INTERMEDIATE, "我取出了下界合金锭。");
		assertEquals("我做了下界合金锭。", say(item(CRAFT, "netherite_ingot", 1), INTERMEDIATE).chinese());
	}

	@Test void equipmentUsesShortNamesOnlyWhereTheObjectIsKnown() {
		var spy = item(SPY, "spyglass", 1);
		check(spy, BEGINNER, "我在用望远镜。");
		check(spy, INTERMEDIATE, "我正在用望远镜。");
		check(item(GUARD, "shield", 1), INTERMEDIATE, "我正举着盾牌。");
		for (var e : Map.of(item(CRAFT, "leather_leggings", 1), "我做了一条皮裤。",
				item(WEAR_ARMOR, "leather_chestplate", 1), "我把皮外套穿上了。",
				item(WEAR_ARMOR, "leather_leggings", 1), "我把皮裤穿上了。",
				item(WEAR_HEAD, "leather_helmet", 1), "我把皮帽子戴上了。").entrySet()) {
			var line = check(e.getKey(), INTERMEDIATE, e.getValue());
			assertEquals(WORDS.name(e.getKey()), line.detail());
		}
		assertFalse(say(item(WEAR_ARMOR, "iron_chestplate", 1), INTERMEDIATE).chinese().contains("外套"));
	}

	@Test void droppingAndUsingRemainDifferentEvenForStacks() {
		for (int count : List.of(1, 16)) {
			for (var level : List.of(BEGINNER, INTERMEDIATE)) {
				check(item(DROP, "ender_pearl", count), level, "我把东西扔出去了。");
				check(item(DROP, "snowball", count), level, "我把东西扔出去了。");
				check(item(DROP, "egg", count), level, "我把东西扔出去了。");
				check(LearnerNarration.fact(THROW_SNOWBALL, level), level,
						level == BEGINNER ? "我把雪球丢出去了。" : "我扔出了一个雪球。");
				for (Action action : List.of(THROW_EGG, THROW_PEARL))
					assertTrue(LearnerNarration.fact(action, level).chinese().contains("扔"));
			}
		}
		assertEquals("I dropped something.", say(item(DROP, "snowball", 4), INTERMEDIATE).english());
		assertEquals("我把东西扔出去了。", say(item(DROP, "wheat", 1), BEGINNER).chinese());
	}

	@Test void sourceSurvivesIntermediateLengthFallbackOnlyForHopperTakes() {
		var wheat = check(item(TAKE_HOPPER, "wheat", 5), INTERMEDIATE, "我从漏斗里拿了小麦。");
		assertEquals("I took wheat from the hopper.", wheat.english());
		var apple = check(item(TAKE_HOPPER, "apple", 1), INTERMEDIATE, "我从漏斗里拿了苹果。");
		assertEquals("I took an apple from the hopper.", apple.english());
		assertEquals("I took apples from the hopper.", say(item(TAKE_HOPPER, "apple", 2), INTERMEDIATE).english());
		var ingots = check(item(TAKE_HOPPER, "iron_ingot", 2), INTERMEDIATE, "我从漏斗里拿了铁锭。");
		assertEquals("I took iron ingots from the hopper.", ingots.english());
		assertEquals("I took an iron ingot from the hopper.", say(item(TAKE_HOPPER, "iron_ingot", 1), INTERMEDIATE).english());
		assertEquals("我拿出了小麦。", say(item(TAKE_HOPPER, "wheat", 5), BEGINNER).chinese());
		assertEquals("我把苹果拿出来了。", say(item(TAKE_OUT, "apple", 1), INTERMEDIATE).chinese());
	}

	@Test void sharedBeginnerNamesPreserveTheExactItemAndItsAction() {
		for (String wood : List.of("oak", "spruce", "birch", "jungle", "acacia", "dark_oak",
				"cherry", "mangrove", "pale_oak", "poplar", "crimson", "warped")) {
			Event planks = item(CRAFT, wood + "_planks", 4);
			var made = check(planks, BEGINNER, "我做了四块木板。");
			assertEquals(WORDS.name(planks), made.detail());
			assertEquals("I made four wooden planks.", made.english());
		}
		assertEquals("我捡到了一些纸。", say(item(PICKUP, "paper", 3), BEGINNER).chinese());
		assertEquals("我装上了玻璃板。", say(block(PLACE, "glass_pane"), BEGINNER).chinese());
		var glass = check(block(PLACE, "blue_stained_glass"), BEGINNER, "我放了一块玻璃。");
		assertEquals("I placed a block of glass.", glass.english());
		assertEquals("I dropped something.", say(item(DROP, "blue_egg", 3), BEGINNER).english());
		var carpet = block(BREAK_BLOCK, "red_carpet");
		check(carpet, BEGINNER, "我在拆地毯。");
		assertTrue(say(carpet, INTERMEDIATE).chinese().contains("红色"));
	}

	@Test void placingOneBlockDoesNotImplyFinishingAProjectOrUsingATool() {
		check(block(PLACE, "crafting_table"), BEGINNER, "我放了一个工作台。");
		check(block(PLACE, "chest"), BEGINNER, "我放了一个箱子。");
		check(block(PLACE, "glass"), BEGINNER, "我放了一块玻璃。");
		check(block(PLACE, "furnace"), BEGINNER, "我放了一个炉子。");
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			check(block(PLACE, "dirt_path"), level, "这里多了一段土路。");
			check(block(PLACE, "farmland"), level, "这里多了一块耕地。");
			check(block(PLACE, "andesite_wall"), level, level == BEGINNER ? "我放了一段墙。" : "我放了一段石墙。");
			check(block(PLACE, "copper_bars"), level, level == BEGINNER ? "我放了一段栏杆。" : "我放了一段铜栏杆。");
			assertEquals("我铲出了一段土路。", say(item(MAKE_PATH, "iron_shovel", 1), level).chinese());
			assertTrue(say(item(TILL, "iron_hoe", 1), level).chinese().contains("耕了"));
		}
		check(block(BREAK_BLOCK, "white_carpet"), BEGINNER, "我在拆地毯。");
		check(block(BREAK_BLOCK, "white_carpet"), INTERMEDIATE, "我正在拆白色的地毯。");
		check(block(BREAK_BLOCK, "moss_block"), BEGINNER, "我在挖苔藓块。");
		check(block(BREAK_BLOCK, "moss_block"), INTERMEDIATE, "我正在挖苔藓块。");
	}
}
