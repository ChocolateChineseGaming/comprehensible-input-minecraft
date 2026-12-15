package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.Vocabulary.Event;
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
		count("wheat_seeds", "粒小麦种子", "wheat seeds");
		count("iron_ore", "块铁矿石", "blocks of iron ore");
		count("oak_chest_boat", "艘橡木运输船", "oak boats with chests");
		count("chest_minecart", "辆运输矿车", "minecarts with chests");
		count("water_bucket", "个水桶", "water buckets");
		count("iron_boots", "双铁靴子", "pairs of iron boots");
	}

	@Test void inventoryCountsRespectBoundsAndPinyin() {
		for (String key : vocabulary.keys()) {
			if (!key.startsWith("item/") || key.endsWith(":air")) continue;
			for (int n : new int[]{2, 11, 99, 100}) {
				var line = vocabulary.render(new Event(Action.HAVE, key, n), 0);
				assertEquals(line.characters().size(), line.pinyin().size());
				assertFalse(line.english().contains("null"));
				if (n == 100) assertFalse(line.english().contains("100"));
			}
		}
	}
}
