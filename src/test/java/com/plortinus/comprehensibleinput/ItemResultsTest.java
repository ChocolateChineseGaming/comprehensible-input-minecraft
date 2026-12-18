package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.LearnerNarration.Observation;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import com.plortinus.comprehensibleinput.VoicePack.Reading;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.LearningLevel.*;
import static com.plortinus.comprehensibleinput.NarrationScheduler.Decision.*;
import static org.junit.jupiter.api.Assertions.*;

class ItemResultsTest {
	private final SentenceLibrary library = SentenceLibrary.load();
	private final Vocabulary words = new Vocabulary();
	private final LearnerNarration narrator = new LearnerNarration(library, words);

	private Observation observation(Action action, String key) {
		var event = new Event(action, key, 1);
		assertTrue(words.supports(event), key);
		return new Observation(words.render(event, 0), event);
	}

	@Test void oneObjectPerResultAndNoOtherBuckets() {
		var fish = Set.of("entity/minecraft:cod", "entity/minecraft:salmon", "entity/minecraft:tropical_fish",
				"entity/minecraft:pufferfish");
		for (String key : words.keys()) {
			boolean cushion = key.startsWith("item/minecraft:") && key.endsWith("_cushion");
			assertEquals(cushion, words.supports(new Event(PLACE_CUSHION, key, 1)), key);
			assertEquals(fish.contains(key), words.supports(new Event(RELEASE_FISH, key, 1)), key);
			for (var action : List.of(PLACE_CUSHION, RELEASE_FISH)) {
				assertFalse(words.supports(new Event(action, key, 2)));
				assertFalse(words.supports(new Event(action, key, 1, true)));
			}
		}
	}

	@Test void everyGradedResultHasAnExactScriptAndBreakdown() {
		var script = ReleaseReadings.collect(library, words);
		var ids = new HashSet<String>();
		var readings = new HashSet<Reading>();
		var observations = new ArrayList<Observation>();
		for (String key : words.keys()) for (var action : List.of(PLACE_CUSHION, RELEASE_FISH))
			if (words.supports(new Event(action, key, 1))) observations.add(observation(action, key));
		observations.add(new Observation(LearnerNarration.fact(HANG_PAINTING, BEGINNER), null));
		observations.add(new Observation(LearnerNarration.vehicleChange(SIT_DOWN, BEGINNER), null));
		assertEquals(22, observations.size());
		for (var obs : observations) for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			var line = narrator.describe(obs, level);
			assertTrue(ids.add(line.id()), line.id());
			// Keep both the direction 出 and the count 一条 in this seven-syllable line.
			if (level == BEGINNER && line.action() == RELEASE_FISH)
				assertEquals("Wǒ fàng chū le yì tiáo yú", String.join(" ", line.pinyin()));
			else assertTrue(line.pinyin().size() <= level.syllables, line.chinese());
			var lesson = HskGuide.analyze(line);
			assertTrue(lesson.available(), line.chinese());
			assertNotNull(lesson.grammarLevel(), line.chinese());
			var reading = new Reading(line.chinese(), level.speechRate);
			assertEquals(line.pinyin(), script.get(reading), line.chinese());
			readings.add(reading);
			if (obs.source() == null) continue;
			var event = obs.source();
			boolean cushion = event.action() == PLACE_CUSHION;
			if (level == BEGINNER) {
				assertEquals(cushion ? "我放下了坐垫。" : "我放出了一条鱼。", line.chinese());
				assertEquals(cushion ? "I put down a cushion." : "I let a fish out.", line.english());
				assertEquals(words.name(event), line.detail());
			} else {
				String name = words.name(event).split(" · ")[0];
				assertEquals(cushion ? "我放了个" + name + "。" : "我把" + name + "放出来了。", line.chinese().replace("的", ""));
			}
			for (int i = 0; i < words.variantCount(event); i++)
				assertEquals(line, narrator.describe(new Observation(words.render(event, i), event), level));
		}
		assertEquals(26, readings.size());
	}

	@Test void switchingLevelsAfterReloadDoesNotGuessFromTheCurrentHand(@TempDir Path temp) {
		var rows = List.of(observation(PLACE_CUSHION, "item/minecraft:orange_cushion"),
				observation(PLACE_CUSHION, "item/minecraft:light_blue_cushion"),
				observation(RELEASE_FISH, "entity/minecraft:pufferfish"),
				new Observation(LearnerNarration.vehicleChange(SIT_DOWN, BEGINNER), null),
				new Observation(LearnerNarration.fact(HANG_PAINTING, BEGINNER), null));
		var file = temp.resolve("history.jsonl");
		try (var log = new ActionLog(file)) {
			for (var row : rows) {
				var card = new AnkiCard(narrator.describe(row, BEGINNER), "", null, null, BEGINNER.speechRate);
				log.add(card, row, ActionLog.Status.INTERRUPTED, BEGINNER);
			}
		}
		try (var log = new ActionLog(file)) {
			var restored = log.find(ActionLog.Filter.INTERRUPTED, "").reversed();
			assertEquals(rows, restored.stream().map(ActionLog.Entry::observation).toList());
			var lines = restored.stream().map(e -> narrator.describe(e.observation(), INTERMEDIATE)).toList();
			assertEquals("我放了个橙色的坐垫。", lines.get(0).chinese());
			assertEquals("I put down an orange cushion.", lines.get(0).english());
			assertEquals("我放了个淡蓝色坐垫。", lines.get(1).chinese());
			assertEquals("我把河豚放出来了。", lines.get(2).chinese());
			assertEquals("我坐到坐垫上了。", lines.get(3).chinese());
			assertEquals("我把画挂上了。", lines.get(4).chinese());
			assertEquals("我坐下了。", restored.get(3).card().sentence().chinese());
			assertEquals("我挂了一幅画。", restored.get(4).card().sentence().chinese());
		}
	}

	@Test void newColourRepeatsTheBeginnerLineButSittingIsANewAction() {
		var red = observation(PLACE_CUSHION, "item/minecraft:red_cushion");
		var blue = observation(PLACE_CUSHION, "item/minecraft:blue_cushion");
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			var scheduler = new NarrationScheduler();
			var pace = NarrationPace.DEFAULT;
			assertEquals(SHOW, scheduler.decide(1, level, pace, narrator.describe(red, level), red.source(), false, false, false));
			assertEquals(level == BEGINNER ? SKIP : SHOW,
					scheduler.decide(3, level, pace, narrator.describe(blue, level), blue.source(), false, false, false));
			var sit = LearnerNarration.vehicleChange(SIT_DOWN, level);
			assertEquals(REPLACE, scheduler.decide(5, level, pace, sit, null, false, true, false));
			assertEquals(HISTORY, scheduler.decide(6, level, pace, sit, null, true, true, false));
		}
	}
}
