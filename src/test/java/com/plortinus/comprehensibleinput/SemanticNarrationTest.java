package com.plortinus.comprehensibleinput;

import com.google.gson.Gson;
import com.plortinus.comprehensibleinput.LearnerNarration.Observation;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import com.plortinus.comprehensibleinput.VoicePack.Reading;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.LearningLevel.*;
import static com.plortinus.comprehensibleinput.Vocabulary.Placement.*;
import static org.junit.jupiter.api.Assertions.*;

class SemanticNarrationTest {
	private static final SentenceLibrary LIBRARY = SentenceLibrary.load();
	private static final Vocabulary WORDS = new Vocabulary();
	private static final LearnerNarration LINES = new LearnerNarration(LIBRARY, WORDS);
	private static final Gson GSON = new Gson();

	private static Event item(Action action, String name, int count) {
		return new Event(action, "item/minecraft:" + name, count);
	}

	private static Event place(String name) {
		return new Event(PLACE, "block/minecraft:" + name, 1);
	}

	private static Sentence say(Event event, LearningLevel level) {
		return LINES.describe(new Observation(WORDS.render(event, 0), event), level);
	}

	private static void check(Observation observation, String beginner, String intermediate) {
		var saved = GSON.fromJson(GSON.toJson(observation), Observation.class);
		assertEquals(observation, saved);
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			var line = LINES.describe(saved, level);
			assertEquals(level == BEGINNER ? beginner : intermediate, line.chinese());
			assertEquals(line.characters().size(), line.pinyin().size());
			assertFalse(line.english().isBlank());
			assertEquals(observation.original().action(), line.action());
			if (level == BEGINNER) assertTrue(HskGuide.analyze(line).available(), line.chinese());
		}
	}

	private static void fixed(Event source, String beginner, String intermediate) {
		var line = LearnerNarration.fact(source.action(), BEGINNER, source);
		check(new Observation(line, source), beginner, intermediate);
	}

	@Test void equipmentNamesComeFromTheStackBeforeRemoval() {
		fixed(item(REMOVE_HELMET, "leather_helmet", 1), "我脱了帽子。", "我摘下了皮帽子。");
		fixed(item(REMOVE_HELMET, "turtle_helmet", 1), "我摘下了海龟壳。", "我摘下了海龟壳。");
		fixed(item(REMOVE_HELMET, "iron_helmet", 1), "我摘下了头盔。", "我摘下了头盔。");
		fixed(item(REMOVE_CHESTPLATE, "leather_chestplate", 1), "我脱下了外套。", "我脱下了皮外套。");
		fixed(item(REMOVE_CHESTPLATE, "iron_chestplate", 1), "我脱下了胸甲。", "我脱下了胸甲。");
		fixed(item(REMOVE_LEGGINGS, "leather_leggings", 1), "我脱下了裤子。", "我脱下了皮裤。");
		fixed(item(REMOVE_LEGGINGS, "iron_leggings", 1), "我脱下了护腿。", "我脱下了护腿。");
	}

	@Test void throwingDistinguishesWaterAndUnknownContentsWithoutClaimingAnImpact() {
		for (String type : List.of("splash_potion", "lingering_potion")) {
			fixed(new Event(THROW_POTION, "item/minecraft:" + type, 1, true), "我扔出了一瓶水。", "我扔出了一瓶水。");
			fixed(item(THROW_POTION, type, 1), "我扔了药水。", "我扔了药水。");
		}
		var unknown = LearnerNarration.fact(THROW_POTION, BEGINNER);
		check(new Observation(unknown, null), "我扔出了一个瓶子。", "我扔出了一个瓶子。");
		assertEquals(unknown, LearnerNarration.fact(THROW_POTION, BEGINNER, item(PICKUP, "splash_potion", 1)));
	}

	@Test void plantingAndAddingASectionAreDifferentActionsEvenWithinTheRepeatWindow() {
		for (var pair : Map.of("cactus", "仙人掌", "sugar_cane", "甘蔗").entrySet()) {
			String noun = pair.getValue();
			var root = place(pair.getKey()).withPlacement(ROOT);
			var top = place(pair.getKey()).withPlacement(EXTENSION);
			check(new Observation(WORDS.render(root, 0), root), "我种了" + noun + "。", "我把" + noun + "种下了。");
			check(new Observation(WORDS.render(top, 0), top), "我加了一节" + noun + "。", "我加了一节" + noun + "。");
			var session = new ActionSession();
			assertTrue(session.instant(root));
			assertTrue(session.instant(top));
			assertFalse(session.instant(top));
			assertNotEquals(say(root, BEGINNER).id(), say(top, BEGINNER).id());
		}
		assertThrows(IllegalArgumentException.class, () -> place("dirt").withPlacement(ROOT));
		assertFalse(WORDS.supports(new Event(PLACE, "block/minecraft:dirt", 1, false, null, false, ROOT)));
		assertThrows(IllegalArgumentException.class, () -> item(PICKUP, "cactus", 1).withPlacement(EXTENSION));
	}

	@Test void verifiedPlantingAndMaterialsKeepThePlacedObjectForLookup() {
		for (var row : List.of(
				List.of("torchflower_crop", "torchflower_seeds", "我种了火把花。", "我把火把花种下了。", "火把花植株"),
				List.of("pitcher_crop", "pitcher_pod", "我种了瓶子草。", "我把瓶子草种下了。", "瓶子草植株"),
				List.of("cocoa", "cocoa_beans", "我种了可可。", "我把可可豆种下了。", "可可果"),
				List.of("cave_vines", "glow_berries", "我种了发光浆果。", "我把发光浆果种上了。", "洞穴藤蔓"),
				List.of("powder_snow", "powder_snow_bucket", "我倒出了细雪。", "我把细雪倒出来了。", "细雪"),
				List.of("redstone_wire", "redstone", "我铺了红石粉。", "我把红石粉铺上了。", "红石线"))) {
			var unknown = place(row.get(0));
			assertEquals("minecraft:" + row.get(1), Vocabulary.placementItem(unknown.object()));
			var event = unknown.withPlacement(FROM_ITEM);
			check(new Observation(WORDS.render(event, 0), event), row.get(2), row.get(3));
			assertEquals(row.get(4), WORDS.lookup(new Event(LOOK, event.object(), 1)).chinese());
			for (var level : List.of(BEGINNER, INTERMEDIATE)) {
				var confirmed = say(event, level);
				assertTrue(confirmed.detail().startsWith(row.get(4) + " · "));
				assertTrue(HskGuide.analyze(confirmed).available());
				assertFalse(say(unknown, level).chinese().matches(".*[种倒铺].*"));
				assertNotEquals(say(unknown, level).id(), confirmed.id());
			}
		}
		assertThrows(IllegalArgumentException.class, () -> place("cave_vines_plant").withPlacement(FROM_ITEM));
		assertThrows(IllegalArgumentException.class, () -> place("cocoa").withPlacement(STANDING));
		assertThrows(IllegalArgumentException.class, () -> place("lantern").withPlacement(FROM_ITEM));
		assertFalse(WORDS.supports(new Event(PLACE, "block/minecraft:cocoa", 2, false, null, false, FROM_ITEM)));
		assertFalse(WORDS.supports(new Event(LOOK, "block/minecraft:lantern", 1, false, null, false, HANGING)));
	}

	@Test void standingAndHangingLanternsAreDifferentEvenBackToBack() {
		for (var pair : Map.of("lantern", "灯笼", "soul_lantern", "灵魂灯笼").entrySet()) {
			var old = place(pair.getKey());
			var hanging = old.withPlacement(HANGING);
			var standing = old.withPlacement(STANDING);
			String name = pair.getValue();
			check(new Observation(WORDS.render(hanging, 0), hanging), "我挂上了" + name + "。", "我把" + name + "挂上了。");
			check(new Observation(WORDS.render(standing, 0), standing), "我放下了" + name + "。", "我把" + name + "放下了。");
			check(new Observation(WORDS.render(old, 0), old), "我装上了" + name + "。", "我把" + name + "装上了。");
			var session = new ActionSession();
			assertTrue(session.instant(standing));
			assertTrue(session.instant(hanging));
			assertFalse(session.instant(hanging));
			assertNotEquals(say(standing, BEGINNER).id(), say(hanging, BEGINNER).id());
		}
	}

	@Test void spokenBookAndQuillDoesNotRenameTheItem() {
		var book = item(PICKUP, "writable_book", 1);
		check(new Observation(WORDS.render(book, 0), book), "我捡到了书和笔。", "我把书和笔捡起来了。");
		assertEquals("书与笔", say(item(HOTBAR, "writable_book", 1), INTERMEDIATE).chinese());
		assertEquals("书与笔 · Book and Quill", say(book, INTERMEDIATE).detail());
	}

	@Test void oldEventsWithoutSupportInformationCannotClaimPlanting() {
		var old = GSON.fromJson("""
				{"action":"PLACE","object":"block/minecraft:cactus","count":1,"water":false}
				""", Event.class);
		assertNull(old.placement());
		assertEquals(place("cactus"), old);
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			assertFalse(say(old, level).chinese().contains("种"));
			assertFalse(say(old, level).chinese().contains("一节"));
			assertTrue(say(place("bamboo_sapling"), level).chinese().contains("种"));
			assertTrue(say(place("bamboo"), level).chinese().contains("一节竹子"));
			assertFalse(say(place("cactus_flower"), level).chinese().contains("种"));
		}
	}

	@Test void aGridResultIsNotAPickupOrAnAssumedIngredient() {
		for (String id : List.of("wheat", "diamond", "coal", "raw_iron", "iron_ingot", "dried_kelp", "slime_ball")) {
			var output = item(CRAFT, id, 9);
			for (var level : LearningLevel.values()) {
				assertTrue(say(output, level).chinese().contains("取"), id + " " + level);
				assertFalse(say(output, level).chinese().contains("做"));
			}
			assertFalse(Vocabulary.recoveredFromGrid(item(PICKUP, id, 9)));
		}
		assertFalse(Vocabulary.recoveredFromGrid(item(CRAFT, "iron_ingot", 1)));
		assertEquals("我取出了小麦。", say(item(CRAFT, "wheat", 9), BEGINNER).chinese());
		assertEquals("我捡到了小麦。", say(item(PICKUP, "wheat", 9), BEGINNER).chinese());
		assertEquals("我种了小麦。", say(place("wheat"), BEGINNER).chinese());
		assertEquals("我收了小麦。", say(new Event(HARVEST, "block/minecraft:wheat", 1), BEGINNER).chinese());
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			assertEquals("我做了一根木棍。", say(item(CRAFT, "stick", 1), level).chinese());
			assertEquals("我做了几根木棍。", say(item(CRAFT, "stick", 4), level).chinese());
			assertFalse(say(item(CRAFT, "stick", 64), level).chinese().contains("几根"));
		}
	}

	@Test void existingPickupsKeepTheirSavedKeysWhileChangedNounsGetNewOnes() {
		assertEquals("study_pickup_pickup_item_white_wool_intermediate_1",
				say(item(PICKUP, "white_wool", 1), INTERMEDIATE).id());
		assertEquals("study_pickup_pickup_item_iron_pickaxe_material_beginner_0",
				say(item(PICKUP, "iron_pickaxe", 1), BEGINNER).id());
		var ore = say(item(PICKUP, "iron_ore", 1), BEGINNER);
		assertEquals("我捡到了铁矿石。", ore.chinese());
		assertNotEquals("study_pickup_pickup_item_iron_ore_beginner_0", ore.id());
	}

	@Test void visualCountsStayDistinctOnSavedCards() {
		var two = WORDS.render(item(HAVE, "wheat", 2), 0);
		var three = WORDS.render(item(HAVE, "wheat", 3), 0);
		assertNotEquals(two.id(), three.id());
		assertEquals("小麦 × 2", two.detail());
		assertEquals("小麦 × 3", three.detail());
		assertEquals(two.chinese(), three.chinese());
		assertTrue(new AnkiCard(two, "", null, null).fields().get("English").contains("小麦 × 2"));
	}

	@Test void hungerDescribesTheCorrectEndOfTheBar() {
		for (var e : Map.of(0, "我的饥饿条空了。", 1, "我很饿。", 6, "我很饿。",
				7, "我的饥饿条没满。", 19, "我的饥饿条没满。", 20, "我不饿。").entrySet()) {
			var action = Environment.food(e.getKey());
			for (var original : LIBRARY.actions().get(action)) {
				assertEquals(e.getValue(), LINES.core(original, null, BEGINNER).chinese());
				assertTrue(LINES.core(original, null, INTERMEDIATE).chinese().contains("饥饿条"));
				assertEquals(original, LINES.core(original, null, ORIGINAL));
			}
		}
	}

	@Test void textInventoryKeepsHistoryAndTheNewContextualReadings() {
		var readings = ReleaseReadings.collect(LIBRARY, WORDS);
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			for (var line : List.of(
					LearnerNarration.fact(REMOVE_HELMET, level, item(REMOVE_HELMET, "leather_helmet", 1)),
					LearnerNarration.fact(THROW_POTION, level, new Event(THROW_POTION, "item/minecraft:splash_potion", 1, true)),
					LearnerNarration.fact(THROW_POTION, level, item(THROW_POTION, "splash_potion", 1)),
					say(place("cactus").withPlacement(EXTENSION), level),
					say(place("sugar_cane").withPlacement(ROOT), level),
					say(item(CRAFT, "wheat", 9), level)))
				assertEquals(line.pinyin(), readings.get(new Reading(line.chinese(), level.speechRate)), line.chinese());
		}
		assertTrue(readings.containsKey(new Reading("我上岸了。", BEGINNER.speechRate)));
		assertEquals("我从水里出来了。", LearnerNarration.fact(LEAVE_WATER, BEGINNER).chinese());
	}
}
