package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.LearnerNarration.Observation;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import com.plortinus.comprehensibleinput.VoicePack.Reading;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.LearningLevel.*;
import static org.junit.jupiter.api.Assertions.*;

class FlowerWeaponTest {
	private static final Vocabulary WORDS = new Vocabulary();
	private static final SentenceLibrary LIBRARY = SentenceLibrary.load();
	private static final LearnerNarration LINES = new LearnerNarration(LIBRARY, WORDS);
	private static final Map<Reading, List<String>> SCRIPT = ReleaseReadings.collect(LIBRARY, WORDS);

	private Sentence check(Event event, LearningLevel level) {
		var original = event.action().fixed() ? LearnerNarration.fact(event.action(), level, event) : WORDS.render(event, 0);
		var line = LINES.describe(new Observation(original, event), level);
		assertEquals(event.action(), line.action());
		assertEquals(line.characters().size(), line.pinyin().size());
		assertTrue(HskGuide.analyze(line).available(), line::chinese);
		assertEquals(line.pinyin(), SCRIPT.get(new Reading(line.chinese(), level.speechRate)), line::chinese);
		assertFalse(line.english().contains("{"));
		return line;
	}

	@Test void potsRequireAnActualFlowerAndASeparateInsertion() {
		int flowers = 0;
		for (String key : WORDS.keys()) {
			if (!Vocabulary.pottableFlower(key)) continue;
			flowers++;
			var source = new Event(POT_FLOWER, key, 1);
			assertEquals("我把花放进花盆里了。", check(source, BEGINNER).chinese());
			boolean singleRed = key.endsWith(":poppy") || key.endsWith(":red_tulip");
			assertEquals(singleRed ? "我把一朵红花放进了花盆。" : "我把花种进花盆了。",
					check(source, INTERMEDIATE).chinese());
			for (var level : List.of(BEGINNER, INTERMEDIATE)) {
				var plant = check(new Event(PLACE, key, 1), level);
				assertTrue(plant.chinese().contains("种"));
				assertEquals("zhòng", plant.pinyin().get(plant.chinese().indexOf("种")));
				assertFalse(plant.chinese().contains("盆"));
				assertFalse(check(new Event(PICK_FLOWER, key, 1), level).chinese().contains("捡"));
			}
		}
		assertEquals(17, flowers);
		for (String id : List.of("oak_sapling", "red_mushroom", "cactus", "flowering_azalea", "flower_pot",
				"pink_petals", "potted_poppy", "cherry_leaves")) {
			var source = new Event(POT_FLOWER, "block/minecraft:" + id, 1);
			for (var level : List.of(BEGINNER, INTERMEDIATE))
				assertEquals(LearnerNarration.fact(POT_FLOWER, level), check(source, level));
		}
		assertEquals("我放下了花盆。", check(new Event(PLACE, "block/minecraft:flower_pot", 1), BEGINNER).chinese());
	}

	@Test void conditionalVerbsAndQuantitiesDoNotLeakBetweenFlowerActions() {
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			for (String id : List.of("wildflowers", "pink_petals")) {
				String name = level == BEGINNER ? "小花" : id.equals("wildflowers") ? "野花" : "粉色的花";
				assertEquals("我种了些" + name + "。", check(new Event(PLACE, "block/minecraft:" + id, 1), level).chinese());
				assertEquals("我摘了些" + name + "。", check(new Event(PICK_FLOWER, "block/minecraft:" + id, 1), level).chinese());
			}
			for (String key : WORDS.keys()) {
				if (Vocabulary.removedPlant(key, false) != PICK_FLOWER) continue;
				var flower = new Event(PICK_FLOWER, key, 1);
				if (!key.endsWith(":cactus_flower") && !key.endsWith(":spore_blossom"))
					assertTrue(check(new Event(PLACE, key, 1), level).chinese().contains("种"), key);
				assertFalse(check(new Event(BREAK_BLOCK, key, 1), level).chinese().contains("破坏"));
				if (!WORDS.singleBlossom(flower)) assertFalse(check(flower, level).chinese().contains("一朵"));
				assertFalse(check(new Event(DROP, key.replace("block/", "item/"), 1), level).chinese().contains("摘"));
			}
			assertTrue(check(new Event(PLACE, "block/minecraft:spore_blossom", 1), level).chinese().contains("挂"));
			assertFalse(check(new Event(PLACE, "block/minecraft:cactus_flower", 1), level).chinese().contains("种"));
		}
	}

	@Test void theSpearNamesOnlyTheDamagedTargetAndKeepsTheResultReadingOfZhong() {
		int targets = 0;
		for (String key : WORDS.keys()) {
			if (!WORDS.supports(new Event(ATTACK, key, 1))) continue;
			targets++;
			var event = new Event(SPEAR_HIT, key, 1);
			for (var level : List.of(BEGINNER, INTERMEDIATE)) {
				var line = check(event, level);
				assertTrue(line.chinese().contains("刺中了"));
				assertEquals("zhòng", line.pinyin().get(line.chinese().indexOf("中")));
				var exact = WORDS.wordFor(event).chinese();
				assertTrue(line.chinese().contains(exact) || line.detail() != null && line.detail().contains(exact));
				assertTrue(line.english().startsWith("I hit the "));
				assertFalse(line.chinese().contains("打败"));
			}
		}
		assertEquals(94, targets);
		var zombie = new Event(SPEAR_HIT, "entity/minecraft:zombie", 1);
		assertEquals("我刺中了僵尸。", check(zombie, BEGINNER).chinese());
		assertEquals(List.of("Wǒ", "yòng", "máo", "cì", "zhòng", "le", "jiāng", "shī"),
				check(zombie, INTERMEDIATE).pinyin());
		for (String id : List.of("entity/other:zombie", "entity/minecraft:arrow", "item/minecraft:iron_spear")) {
			var unknown = new Event(SPEAR_HIT, id, 1);
			assertEquals("我刺中了。", check(unknown, BEGINNER).chinese());
			assertEquals("我用矛刺中了。", check(unknown, INTERMEDIATE).chinese());
		}
		assertEquals("我刺了一下。", LearnerNarration.fact(SPEAR_JAB, BEGINNER, zombie).chinese());
		assertEquals("我用矛刺了一下。", LearnerNarration.fact(SPEAR_JAB, INTERMEDIATE).chinese());
	}

	@Test void multishotUsesOnlyTheNumberOfProjectilesThatActuallyLaunched() {
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			for (var action : List.of(SHOOT_CROSSBOW, CROSSBOW_FIREWORK)) {
				var single = check(new Event(action, "item/minecraft:crossbow", 1), level);
				var many = check(new Event(action, "item/minecraft:crossbow", 3), level);
				assertNotEquals(single.id(), many.id());
				assertTrue(many.pinyin().size() <= level.syllables);
				assertTrue(many.chinese().contains(action == SHOOT_CROSSBOW ? "几支箭" : "些烟花"));
				assertTrue(many.english().contains(action == SHOOT_CROSSBOW ? "arrows" : "fireworks"));
				assertFalse(single.english().contains(action == SHOOT_CROSSBOW ? "arrows" : "fireworks"));
			}
		}
		assertFalse(WORDS.supports(new Event(SHOOT_CROSSBOW, "item/minecraft:bow", 3)));
	}

	@Test void aWeaponInHandDoesNotProveDamageOrProjectileLaunch() {
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			for (String key : WORDS.keys()) {
				var weapon = new Event(STRIKE, key, 1);
				if (!WORDS.supports(weapon)) continue;
				var request = WORDS.attack(weapon, new Event(ATTACK, "entity/minecraft:zombie", 1));
				var unknown = WORDS.attack(weapon, new Event(ATTACK, "entity/other:unknown", 1));
				for (var event : List.of(unknown, request)) {
					var line = check(event, level);
					assertFalse(line.chinese().matches(".*(中|伤害|击败|扔出).*"));
					assertFalse(line.english().contains(" hit "));
				}
				assertEquals("我把东西扔出去了。", check(new Event(DROP, key, 1), level).chinese());
			}
			var trident = "item/minecraft:trident";
			assertTrue(check(new Event(RAISE_TRIDENT, trident, 1), level).chinese().contains("举"));
			assertTrue(LearnerNarration.fact(THROW_TRIDENT, level).chinese().contains("扔出"));
			assertTrue(check(new Event(SHOOT_CROSSBOW, "item/minecraft:crossbow", 1), level).chinese().contains("箭"));
			assertFalse(LearnerNarration.fact(CROSSBOW_FIREWORK, level).chinese().contains("箭"));
			assertTrue(check(new Event(GUARD, "item/minecraft:shield", 1), level).chinese().contains("举"));
			assertTrue(check(new Event(SHIELD_BLOCK, "item/minecraft:shield", 1), level).chinese().contains("挡"));
		}
	}

}
