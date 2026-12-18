package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ClassifierTest {
	private final Vocabulary vocabulary = new Vocabulary();

	private void count(String item, String chinese, String english) {
		var line = vocabulary.render(new Event(Action.HAVE, "item/minecraft:" + item, 2), 0);
		assertEquals("我有两" + chinese + "。", line.chinese());
		assertEquals("I have 2 " + english + ".", line.english());
	}

	@Test void logsAndLongObjects() {
		count("oak_log", "块橡木原木", "oak logs");
		count("stripped_birch_log", "块去皮白桦原木", "stripped birch logs");
		count("stick", "根木棍", "sticks");
		count("carrot", "根胡萝卜", "carrots");
		var pickup = vocabulary.render(new Event(Action.PICKUP, "item/minecraft:oak_log", 1), 0);
		assertEquals("我捡到了一块橡木原木。", pickup.chinese());
		assertEquals("kuài", pickup.pinyin().get(5));
		assertNotEquals("obj_pickup_item_oak_log_0_n1", pickup.id());
	}

	@Test void nounAndRegistryDetermineUnit() {
		count("oak_sapling", "棵橡树树苗", "oak saplings");
		count("chicken", "块生鸡肉", "pieces of raw chicken");
		count("turtle_helmet", "个海龟壳", "turtle shells");
		count("painting", "幅画", "paintings");
		count("iron_helmet", "顶铁头盔", "iron helmets");
		count("melon_slice", "片西瓜", "melon slices");
		var plant = vocabulary.render(new Event(Action.LOOK, "block/minecraft:potted_oak_sapling", 1), 0);
		assertTrue(plant.chinese().endsWith("一盆橡树树苗。"));
		var animal = vocabulary.render(new Event(Action.LOOK, "entity/minecraft:chicken", 1), 0);
		assertTrue(animal.chinese().endsWith("一只鸡。"));
	}

	@Test void ongoingActionsDoNotCount() {
		for (int i = 0; i < 2; i++) {
			assertTrue(vocabulary.render(new Event(Action.BREAK_BLOCK, "block/minecraft:oak_log", 1), i)
					.chinese().endsWith("破坏橡木原木。"));
			assertTrue(vocabulary.render(new Event(Action.EAT, "item/minecraft:apple", 1), i)
					.chinese().endsWith("吃苹果。"));
			assertTrue(vocabulary.render(new Event(Action.DRINK, "item/minecraft:potion", 1), i)
					.chinese().endsWith("喝药水。"));
		}
	}

	@Test void englishCountsTheRightNoun() {
		count("beetroot_soup", "碗甜菜汤", "bowls of beetroot soup");
		count("oak_planks", "块橡木木板", "oak planks");
		count("iron_ore", "块铁矿石", "blocks of iron ore");
		count("oak_chest_boat", "艘橡木运输船", "oak boats with chests");
		count("chest_minecart", "辆运输矿车", "minecarts with chests");
		count("water_bucket", "个水桶", "water buckets");
		count("iron_boots", "双铁靴子", "pairs of iron boots");
	}

	@Test void seedsKeepTheInventoryNumberInTheDetails() {
		for (String crop : new String[]{"wheat", "beetroot", "melon", "pumpkin", "torchflower"}) {
			String key = "item/minecraft:" + crop + "_seeds";
			var noun = vocabulary.lookup(new Event(Action.LOOK, key, 1));
			assertEquals(crop + " seeds", noun.english());
			for (int n : new int[]{1, 2, 4, 64, 100, 9999, 10000}) {
				for (Action action : new Action[]{Action.LOOK, Action.HOLD, Action.HAVE}) {
					var event = new Event(action, key, n);
					for (int i = 0; i < vocabulary.variantCount(event); i++) {
						var line = vocabulary.render(event, i);
						assertFalse(line.chinese().contains("粒"));
						assertTrue(line.chinese().contains(noun.chinese()));
						assertTrue(line.english().contains(noun.english()));
						assertEquals(line.characters().size(), line.pinyin().size());
						if (action == Action.HAVE) assertEquals(noun.chinese() + " × " + n, line.detail());
					}
				}
			}
		}
	}

	@Test void anInventoryUnitNeedNotBeASingleVisibleObject() {
		for (var pair : Map.of("sugar_cane", "甘蔗", "raw_iron", "粗铁", "writable_book", "书和笔",
				"gold_nugget", "金粒", "iron_nugget", "铁粒", "copper_nugget", "铜粒").entrySet()) {
			String key = "item/minecraft:" + pair.getKey();
			String spoken = pair.getValue();
			String exact = spoken.equals("书和笔") ? "书与笔" : spoken;
			var lookup = vocabulary.lookup(new Event(Action.LOOK, key, 1));
			assertEquals(exact, lookup.chinese());
			var held = vocabulary.render(new Event(Action.HOLD, key, 1), 0);
			assertEquals("我拿着" + spoken + "。", held.chinese());
			if (spoken.equals("书和笔")) {
				assertEquals(List.of("shū", "yǔ", "bǐ"), lookup.pinyin());
				assertEquals(List.of("Wǒ", "ná", "zhe", "shū", "hé", "bǐ"), held.pinyin());
			}
			for (int n : new int[]{1, 2, 64, 9999, 10000}) {
				var have = new Event(Action.HAVE, key, n);
				for (int i = 0; i < vocabulary.variantCount(have); i++) {
					var line = vocabulary.render(have, i);
					assertTrue(line.chinese().endsWith("有" + spoken + "。"));
					assertEquals(exact + " × " + n, line.detail());
					assertEquals(line.characters().size(), line.pinyin().size());
					assertFalse(line.english().contains("piece"));
				}
			}
		}
		assertEquals("我的准星对着甘蔗。", vocabulary.render(new Event(Action.LOOK, "block/minecraft:sugar_cane", 1), 0).chinese());
		count("written_book", "本成书", "written books");
		count("raw_gold", "块粗金", "pieces of raw gold");
	}

	@Test void powderSnowHasABucketMeasureOnlyWhenCountingTheBucketItem() {
		var key = "item/minecraft:powder_snow_bucket";
		assertEquals("细雪桶", vocabulary.lookup(new Event(Action.LOOK, key, 1)).chinese());
		var held = vocabulary.render(new Event(Action.HOLD, key, 1), 0);
		assertEquals("我拿着一桶细雪。", held.chinese());
		assertEquals("I'm holding a bucket of powder snow.", held.english());
		assertEquals(List.of("tǒng", "xì", "xuě"), held.pinyin().subList(4, 7));
		assertNotEquals("obj_hold_item_powder_snow_bucket_0_n1", held.id());
		count("powder_snow_bucket", "桶细雪", "buckets of powder snow");
		assertEquals("细雪", vocabulary.lookup(new Event(Action.LOOK, "block/minecraft:powder_snow", 1)).chinese());
	}

	@Test void inventoryCountsRespectBoundsAndPinyin() {
		for (String key : vocabulary.keys()) {
			if (!key.startsWith("item/") || key.endsWith(":air")) continue;
			for (int n : new int[]{2, 11, 99, 100}) {
				var line = vocabulary.render(new Event(Action.HAVE, key, n), 0);
				assertEquals(line.characters().size(), line.pinyin().size());
				assertFalse(line.english().contains("null"));
				if (n == 100) {
					if (line.detail() == null) {
						assertTrue(line.chinese().startsWith("我有一百"), key);
						assertTrue(line.english().startsWith("I have 100 "), key);
					} else assertTrue(line.detail().endsWith(" × 100"), key);
				}
			}
		}
	}

	@Test void inventoryUnitsHaveAConcreteReferent() {
		count("arrow", "支箭", "arrows");
		count("bow", "把弓", "bows");
		count("bell", "口钟", "bells");
		count("ladder", "架梯子", "ladders");
		count("string", "根线", "pieces of string");
		count("feather", "根羽毛", "feathers");
		count("shield", "面盾牌", "shields");
		count("leather_leggings", "条皮革裤子", "pairs of leather pants");
		count("dandelion", "朵蒲公英", "dandelions");
		count("hay_block", "捆干草", "hay bales");
		count("glass", "块玻璃", "blocks of glass");
		for (int variant = 0; variant < 2; variant++) {
			var wheat = vocabulary.render(new Event(Action.HAVE, "item/minecraft:wheat", 2), variant);
			assertEquals("小麦 × 2", wheat.detail());
			assertFalse(wheat.chinese().contains("两"));
		}
	}

	@Test void hundredsAndThousandsAreReadInFull() {
		for (var example : java.util.Map.of(100, "一百", 101, "一百零一", 110, "一百一十", 112, "一百一十二",
				200, "两百", 202, "两百零二", 1002, "一千零二", 1012, "一千零一十二",
				2304, "两千三百零四", 9999, "九千九百九十九").entrySet()) {
			var answer = vocabulary.render(new Event(Action.HAVE, "item/minecraft:apple", example.getKey()), 0);
			assertEquals("我有" + example.getValue() + "个苹果。", answer.chinese());
			assertTrue(HskGuide.analyze(answer).available());
		}
		assertEquals("苹果 × 10000", vocabulary.render(new Event(Action.HAVE, "item/minecraft:apple", 10000), 0).detail());
	}
}
