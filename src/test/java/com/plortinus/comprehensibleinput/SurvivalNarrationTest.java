package com.plortinus.comprehensibleinput;

import com.google.gson.JsonParser;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.LearningLevel.BEGINNER;
import static org.junit.jupiter.api.Assertions.*;

class SurvivalNarrationTest {
	private static final Vocabulary WORDS = new Vocabulary();
	private static final LearnerNarration LINES = new LearnerNarration(SentenceLibrary.load(), WORDS);

	@Test void aimHintUsesEnglishEvenWithTheChineseUi() throws IOException {
		for (String locale : List.of("en_us", "zh_cn")) {
			try (var stream = getClass().getResourceAsStream("/assets/comprehensible-input/lang/" + locale + ".json")) {
				assertNotNull(stream);
				var language = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
				assertEquals("Aim at a nearby block, mob, or dropped item.",
						language.getAsJsonObject().get("comprehensible-input.noTarget").getAsString());
			}
		}
	}

	@Test void everyFactAndMovementHasAnAlignedSentenceAtEachLevel() {
		for (Action action : Action.values()) {
			if (!action.fixed() && !action.learnerMovement()) continue;
			for (LearningLevel level : LearningLevel.values()) {
				var line = LearnerNarration.fact(action, level);
				assertEquals(action, line.action());
				assertEquals(line.chinese(), String.join("", line.characters()) + "。");
				assertFalse(line.english().contains("{"), action.key());
				assertFalse(line.pinyin().stream().anyMatch(word -> word.contains("{")), action.key());
			}
		}
		assertThrows(IllegalArgumentException.class, () -> LearnerNarration.fact(TAKE_OUT, BEGINNER));
	}

	private String beginner(Action action, String noun, int count) {
		var event = new Event(action, noun, count);
		assertTrue(WORDS.supports(event), noun);
		return LINES.event(event, BEGINNER, WORDS.render(event, 0)).chinese();
	}

	@Test void useResultsOnlyWithTheCorrectObjects() {
		assertEquals("我挖掉了沙子。", beginner(FINISH_DIG, "block/minecraft:sand", 1));
		assertEquals("我挖掉了煤矿石。", beginner(FINISH_DIG, "block/minecraft:coal_ore", 1));
		assertEquals("我打掉了火把。", beginner(FINISH_REMOVE, "block/minecraft:torch", 1));
		assertEquals("我把木头放进去了。", beginner(STORE, "item/minecraft:oak_log", 3));
		assertEquals("我拿出了木头。", beginner(TAKE_OUT, "item/minecraft:oak_log", 3));
		assertEquals("我喂了牛。", beginner(FEED, "entity/minecraft:cow", 1));
		assertEquals("我杀死了羊。", beginner(DEFEAT, "entity/minecraft:sheep", 1));
		assertEquals("我打败了僵尸。", beginner(DEFEAT, "entity/minecraft:zombie", 1));
		assertFalse(WORDS.supports(new Event(FINISH_REMOVE, "block/minecraft:sand", 1)));
		assertFalse(WORDS.supports(new Event(FINISH_DIG, "block/minecraft:torch", 1)));
		assertFalse(WORDS.supports(new Event(FEED, "entity/minecraft:zombie", 1)));
		assertFalse(WORDS.supports(new Event(DEFEAT, "entity/minecraft:player", 1)));
		assertFalse(WORDS.supports(new Event(TAKE_OUT, "block/minecraft:chest", 2)));
		assertFalse(WORDS.supports(new Event(STORE, "entity/minecraft:cow", 1)));
	}

	@Test void newWaterActivityCanFollowEntryWithoutInterruptingOtherReadings() {
		var scheduler = new NarrationScheduler();
		for (var line : List.of(SentenceLibrary.load().actions().get(SWIM).getFirst(),
				LearnerNarration.fact(WADE, BEGINNER))) {
			assertEquals(NarrationScheduler.Decision.REPLACE, scheduler.decide(16, BEGINNER,
					NarrationPace.DEFAULT, line, null, false, true, false, ENTER_WATER));
			assertEquals(NarrationScheduler.Decision.HISTORY, scheduler.decide(16, BEGINNER,
					NarrationPace.DEFAULT, line, null, false, true, false, CRAFT));
			assertEquals(NarrationScheduler.Decision.HISTORY, scheduler.decide(16, BEGINNER,
					NarrationPace.DEFAULT, line, null, true, true, false, ENTER_WATER));
			assertEquals(NarrationScheduler.Decision.HISTORY, scheduler.decide(16, BEGINNER,
					NarrationPace.DEFAULT.withReading(5), line, null, false, true, false, ENTER_WATER));
		}
	}

	@Test void incidentalUpdatesNeverPreemptADirectResult() {
		for (Action action : List.of(OPEN_INVENTORY, CLOSE_STORAGE, OPEN_CRAFTING_TABLE, OPEN_FURNACE,
				START_SMELTING, GAIN_XP, GAIN_LEVEL, HIT_TARGET, SURFACE, ENTER_WATER, LEAVE_WATER)) {
			assertFalse(NarrationScheduler.direct(action), action.key());
		}
		for (Action action : List.of(STORE, TAKE_OUT, TRADE, CRAFT, COLLECT_OUTPUT, CATCH_FISH, FINISH_WATER)) {
			assertTrue(NarrationScheduler.direct(action), action.key());
		}
	}

	@Test void aCakeSliceIsAlreadyACompletedMeal() {
		for (var level : List.of(BEGINNER, LearningLevel.INTERMEDIATE)) {
			for (var pace : List.of(NarrationPace.DEFAULT, NarrationPace.DEFAULT.withGap(level, 12))) {
				var cake = LearnerNarration.fact(EAT_CAKE, level);
				assertEquals(NarrationScheduler.Decision.SHOW, new NarrationScheduler().decide(
						1, level, pace, cake, null, false, false, false));
			}
		}
	}
}
