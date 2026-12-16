package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.Vocabulary.Event;
import org.junit.jupiter.api.Test;
import java.util.Set;
import java.util.stream.Collectors;

import static com.plortinus.comprehensibleinput.Action.*;
import static org.junit.jupiter.api.Assertions.*;

class GearTest {
	private final Vocabulary vocabulary = new Vocabulary();

	@Test void verbsFollowTheObservedAction() {
		assertEquals("我戴上了铁头盔。", first(WEAR_HEAD, "item/minecraft:iron_helmet"));
		assertEquals("我穿上了铁靴子。", first(WEAR_ARMOR, "item/minecraft:iron_boots"));
		assertEquals("我在用镐挖铁矿石。", first(PICKAXE_MINING, "block/minecraft:iron_ore"));
		assertEquals("我在用锹挖沙子。", first(SHOVELING, "block/minecraft:sand"));
		assertEquals("我正举着盾牌。", first(GUARD, "item/minecraft:shield"));
		assertEquals("我用盾牌挡住了伤害。", first(SHIELD_BLOCK, "item/minecraft:shield"));
		assertEquals("我用铁剑发起了攻击。", first(STRIKE, "item/minecraft:iron_sword"));
		assertEquals("我在拉弓。", first(DRAW_BOW, "item/minecraft:bow"));
		assertEquals("我用弓射出了一支箭。", first(SHOOT_BOW, "item/minecraft:bow"));
	}

	private String first(Action action, String key) {
		return vocabulary.render(new Event(action, key, 1), 0).chinese();
	}

	@Test void rejectsIncompatibleActionsAndItems() {
		assertFalse(vocabulary.supports(new Event(WEAR_HEAD, "item/minecraft:iron_boots", 1)));
		assertFalse(vocabulary.supports(new Event(GUARD, "item/minecraft:iron_sword", 1)));
		assertFalse(vocabulary.supports(new Event(STRIKE, "item/minecraft:shield", 1)));
		assertFalse(vocabulary.supports(new Event(ATTACK, "block/minecraft:stone", 1)));
		assertFalse(vocabulary.supports(new Event(SHOOT_BOW, "item/minecraft:bow", 2)));
		assertFalse(vocabulary.supports(new Event(TILL, "item/minecraft:iron_shovel", 1)));
	}

	@Test void allGearVariantsHaveOfflineReadingsAndDistinctMeaningsAreKeptSeparate() {
		Set<String> audio = new VoicePack(SentenceLibrary.load(), vocabulary).lines(true).stream()
				.map(SentenceLibrary.Sentence::chinese).collect(Collectors.toSet());
		for (var event : vocabulary.gearEvents()) {
			assertNotEquals(vocabulary.render(event, 0).chinese(), vocabulary.render(event, 1).chinese());
			for (int i = 0; i < vocabulary.variantCount(event); i++) {
				var line = vocabulary.render(event, i);
				assertTrue(audio.contains(line.chinese()));
				if (event.action() == GUARD) assertFalse(line.chinese().contains("挡住"));
				if (event.action() == STRIKE || event.action() == ATTACK)
					assertFalse(line.chinese().matches(".*(击中|打中|击败|击杀).*"));
			}
		}
	}
}
