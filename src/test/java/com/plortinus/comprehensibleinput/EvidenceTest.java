package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EvidenceTest {
	private final Vocabulary vocab = new Vocabulary();

	@Test void choppingRequiresTheLogAndTheTool() {
		assertNull(Evidence.match("break", "minecraft:oak_log", null));
		assertNull(Evidence.match("break", "minecraft:oak_log", "minecraft:stick"));
		assertNull(Evidence.match("break", "minecraft:oak_log", "other:wooden_axe"));
		assertNull(Evidence.match("break", "minecraft:oak_planks", "minecraft:wooden_axe"));
		assertNull(Evidence.match("break", "other:oak_log", "minecraft:wooden_axe"));
		assertEquals(Action.CHOPPING, Evidence.match("break", "minecraft:oak_log", "minecraft:wooden_axe"));
		for (var line : SentenceLibrary.load().actions().get(Action.CHOPPING)) {
			assertTrue(line.chinese().contains("斧头砍原木"));
			assertFalse(line.english().contains("tree"));
		}
	}

	@Test void everyCuratedObjectGroupHasRealRegistryEvidence() {
		var expected = EnumSet.noneOf(Action.class);
		for (Action action : Action.values()) if (!action.generated && !action.travel && !action.environment()) expected.add(action);
		var found = EnumSet.noneOf(Action.class);
		for (String key : vocab.keys()) {
			String id = key.substring(key.indexOf('/') + 1);
			if (key.startsWith("entity/")) continue;
			for (String trigger : key.startsWith("block/") ? List.of("break") : List.of("eat","drink","water","potion")) {
				Action action = Evidence.match(trigger, id, "minecraft:wooden_axe");
				if (action != null) found.add(action);
			}
		}
		assertEquals(expected, found);
	}

	@Test void unsupportedClaimsAreRejectedBeforeSelection() {
		for (var event : List.of(new Event(Action.LOOK, "block/minecraft:cave_air", 1),
				new Event(Action.LOOK, "entity/minecraft:cow", 2),
				new Event(Action.FINISH_EATING, "item/minecraft:apple", 2),
				new Event(Action.OPEN, "block/minecraft:bookshelf", 1),
				new Event(Action.DRINK, "item/minecraft:apple", 1),
				new Event(Action.HAVE, "item/minecraft:diamond", 0))) {
			assertThrows(IllegalArgumentException.class, () -> vocab.next(event, new Random()));
		}
	}

	@Test void waterAndPotionAreSeparateFacts() {
		var water = vocab.render(new Event(Action.HAVE, "item/minecraft:potion", 1, true), 0);
		var potion = vocab.render(new Event(Action.HAVE, "item/minecraft:potion", 1), 0);
		assertEquals("我有一个水瓶。", water.chinese());
		assertEquals("我有一瓶药水。", potion.chinese());
		assertNotEquals(water.id(), potion.id());
	}

	@Test void ongoingAndCompletedClaimsStaySeparate() {
		for (int i = 0; i < 2; i++) {
			var eating = vocab.render(new Event(Action.EAT, "item/minecraft:apple", 1), i);
			var done = vocab.render(new Event(Action.FINISH_EATING, "item/minecraft:apple", 1), i);
			assertFalse(eating.chinese().contains("完"));
			assertTrue(done.chinese().contains("吃完"));
			assertFalse(done.chinese().contains("刚"));
			assertFalse(vocab.render(new Event(Action.OPEN, "block/minecraft:chest", 1), i).chinese().contains("刚"));
		}
	}
}
