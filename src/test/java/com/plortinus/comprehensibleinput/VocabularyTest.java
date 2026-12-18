package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.HashSet;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VocabularyTest {
	private final Vocabulary vocabulary = new Vocabulary();

	@Test
	void exactItemReadingsKeepTheWordBoundaryUsedByTheNarrator() {
		for (var entry : java.util.Map.of(
				"spruce_planks", "yún shān mù bǎn",
				"spruce_log", "yún shān yuán mù",
				"granite", "huā gāng yán",
				"glass", "bō li",
				"diamond_helmet", "zuàn shí tóu kuī").entrySet()) {
			var event = new Event(Action.HOTBAR, "item/minecraft:" + entry.getKey(), 1);
			assertEquals(entry.getValue(), String.join(" ", vocabulary.render(event, 0).pinyin()));
		}
	}

	@Test
	void everySupportedCombinationHasAlignedDistinctVariants() {
		assertEquals(3160, vocabulary.keys().size());
		var ids = new HashSet<String>();
		for (String key : vocabulary.keys()) {
			for (Action action : Action.values()) {
				var event = new Event(action, key, 1);
				if (!vocabulary.supports(event)) continue;
				if (action == Action.LOOK) {
					var word = vocabulary.lookup(event);
					assertEquals(vocabulary.wordFor(event).chinese(), word.chinese());
					assertEquals("", word.punctuation());
					assertEquals(word.characters().size(), word.pinyin().size());
				}
				int variants = vocabulary.variantCount(event);
				if (action == Action.HOTBAR || action == Action.DROP) assertEquals(1, variants);
				else assertTrue(variants >= 2, event.toString());
				for (int i = 0; i < variants; i++) {
					var line = vocabulary.render(event, i);
					assertEquals(line.characters().size(), line.pinyin().size());
					if (action == Action.DROP) assertEquals("study_drop_any_0", line.id());
					else assertTrue(ids.add(line.id()));
					assertFalse(line.english().contains("{"));
					assertFalse(line.chinese().contains("{"));
				}
			}
		}
	}

	@Test
	void countsAndParaphrases() {
		var apples = new Event(Action.HAVE, "item/minecraft:apple", 3);
		var line = vocabulary.render(apples, 0);
		assertEquals("我有三个苹果。", line.chinese());
		assertEquals("I have 3 apples.", line.english());
		assertEquals("我有两颗钻石。", vocabulary.render(new Event(Action.HAVE, "item/minecraft:diamond", 2), 0).chinese());
		assertEquals("我有二十二个苹果。", vocabulary.render(new Event(Action.HAVE, apples.object(), 22), 0).chinese());
		assertEquals("I have 3 sheets of paper.", vocabulary.render(new Event(Action.HAVE, "item/minecraft:paper", 3), 0).english());
		assertEquals("我在喝甜菜汤。", vocabulary.render(new Event(Action.EAT, "item/minecraft:beetroot_soup", 1), 0).chinese());
		assertEquals("我在喝牛奶。", vocabulary.render(new Event(Action.DRINK, "item/minecraft:milk_bucket", 1), 0).chinese());
		var random = new Random(42);
		assertNotEquals(vocabulary.next(apples, random).chinese(), vocabulary.next(apples, random).chinese());
	}

	@Test
	void limitsActionsToCompatibleObjects() {
		assertFalse(vocabulary.supports(new Event(Action.LOOK, "item/mod:unknown", 1)));
		assertFalse(vocabulary.supports(new Event(Action.EAT, "item/minecraft:book", 1)));
		assertFalse(vocabulary.supports(new Event(Action.PLACE, "item/minecraft:stone", 1)));
		assertTrue(vocabulary.supports(new Event(Action.PLACE, "block/minecraft:stone", 1)));
		assertTrue(vocabulary.supports(new Event(Action.FINISH_EATING, "item/minecraft:apple", 1)));
	}

	@Test
	void changingTargetsRestartsDetection() {
		var session = new ActionSession();
		assertFalse(session.tick(Action.BREAK_BLOCK, "bookshelf"));
		assertFalse(session.tick(Action.BREAK_BLOCK, "glass"));
		assertTrue(session.tick(Action.BREAK_BLOCK, "glass"));
		assertFalse(session.tick(Action.BREAK_BLOCK, "glass"));
	}
}
