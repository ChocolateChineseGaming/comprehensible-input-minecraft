package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.LearnerNarration.Observation;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.ActionLog.Filter.*;
import static com.plortinus.comprehensibleinput.LearningLevel.*;
import static com.plortinus.comprehensibleinput.NarrationScheduler.Decision.*;
import static org.junit.jupiter.api.Assertions.*;

class HotbarWordTest {
	private static final Vocabulary WORDS = new Vocabulary();
	private static final SentenceLibrary LIBRARY = SentenceLibrary.load();
	private static final LearnerNarration LEARNER = new LearnerNarration(LIBRARY, WORDS);

	private Event selected(String key) { return new Event(HOTBAR, "item/minecraft:" + key, 1); }
	private Sentence word(Event e, LearningLevel level) {
		return LEARNER.describe(new Observation(WORDS.render(e, 0), e), level);
	}

	@Test void wordOnlyAndExactLookupAreSeparate() {
		var stick = word(selected("stick"), BEGINNER);
		assertEquals("木棍", stick.chinese());
		assertEquals(List.of("mù", "gùn"), stick.pinyin());
		assertEquals("stick", stick.english());
		assertEquals("", stick.punctuation());
		assertEquals("木头", word(selected("oak_log"), BEGINNER).chinese());
		assertEquals("橡木原木 · Oak Log", word(selected("oak_log"), BEGINNER).detail());
		assertEquals("铁镐", word(selected("iron_pickaxe"), BEGINNER).chinese());
		assertEquals("铁镐", word(selected("iron_pickaxe"), INTERMEDIATE).chinese());
		var pickaxes = WORDS.keys().stream().filter(k -> k.startsWith("item/") && k.endsWith("_pickaxe")).toList();
		assertEquals(7, pickaxes.size());
		for (String key : pickaxes) {
			var e = new Event(HOTBAR, key, 1);
			var tool = word(e, BEGINNER);
			assertEquals(WORDS.wordFor(e).chinese(), tool.chinese());
			assertEquals("gǎo", tool.pinyin().getLast());
			assertEquals(word(e, INTERMEDIATE).english(), tool.english());
		}
		var holding = WORDS.render(new Event(HOLD, "item/minecraft:oak_log", 1), 0);
		assertTrue(holding.chinese().contains("橡木原木"));
		assertEquals("。", holding.punctuation());
		assertThrows(IllegalArgumentException.class, () -> new Sentence("bad", "木棍。", stick.pinyin(), "stick", HOTBAR));
		assertThrows(IllegalArgumentException.class, () -> new Sentence("bad", "木棍", List.of("mù"), "stick", HOTBAR));
		assertThrows(IllegalArgumentException.class, () -> new Sentence("bad", "木棍", stick.pinyin(), "stick", HOLD));
	}

	@Test void everyNonemptyItemHasAlignedWordsWithoutPreRecordingThem() {
		var ordered = new VoicePack(LIBRARY, WORDS).readings(true);
		var recordings = Set.copyOf(ordered);
		assertEquals(ordered.size(), recordings.size());
		for (int i = 1; i < ordered.size(); i++)
			assertTrue(ordered.get(i - 1).rate() <= ordered.get(i).rate());
		var names = new HashSet<String>();
		int items = 0;
		for (String key : WORDS.keys()) {
			Event e = new Event(HOTBAR, key, 1);
			boolean item = key.startsWith("item/") && !key.equals("item/minecraft:air");
			assertEquals(item, WORDS.supports(e), key);
			if (!item) continue;
			items++;
			for (var level : List.of(BEGINNER, INTERMEDIATE)) {
				var line = word(e, level);
				assertTrue(names.add(line.id() + "/" + level));
				assertEquals(line.chinese(), String.join("", line.characters()));
				assertEquals(line.characters().size(), line.pinyin().size());
				assertFalse(line.english().isBlank());
				assertFalse(line.chinese().contains("。"));
				assertTrue(line.chinese().equals(WORDS.wordFor(e).chinese()) || WORDS.name(e).equals(line.detail()), key);
				assertFalse(recordings.contains(new VoicePack.Reading(line.chinese(), level.speechRate)), key);
			}
		}
		assertEquals(1685, items);
		for (String potion : List.of("potion", "splash_potion", "lingering_potion")) {
			var bottle = new Event(HOTBAR, selected(potion).object(), 1, true);
			for (var level : List.of(BEGINNER, INTERMEDIATE)) {
				var water = word(bottle, level);
				assertTrue(water.chinese().endsWith("水瓶"));
				assertNotEquals(word(selected(potion), level).chinese(), water.chinese());
				assertFalse(recordings.contains(new VoicePack.Reading(water.chinese(), level.speechRate)));
			}
		}
		assertFalse(WORDS.supports(new Event(HOTBAR, "item/mod:unknown", 1)));
		assertFalse(WORDS.supports(new Event(HOTBAR, "item/minecraft:stick", 2)));
	}

	@Test void aWordDoesNotUseAnActionPromptOrOverrideAManualRequest() {
		var s = new NarrationScheduler();
		var stick = selected("stick");
		var line = word(stick, BEGINNER);
		var dig = LIBRARY.actions().get(DIG_SAND).getFirst();
		assertFalse(NarrationScheduler.direct(HOTBAR));
		for (var pace : List.of(NarrationPace.DEFAULT, NarrationPace.DEFAULT.withGap(BEGINNER, 12), NarrationPace.PRACTICE)) {
			s.reset();
			assertEquals(SHOW, s.decide(0, BEGINNER, pace, line, stick, false, false, false));
			assertEquals(SHOW, s.decide(1, BEGINNER, pace, dig, null, false, false, false));
			assertEquals(SKIP, s.decide(2, BEGINNER, pace, line, stick, true, true, false));
			assertEquals(SKIP, s.decide(3, BEGINNER, pace.withReading(7), line, stick, false, true, false));
			assertEquals(SHOW, s.decide(4, BEGINNER, pace, line, stick, false, false, false));
		}
		var demand = NarrationPace.DEFAULT.withMode(NarrationPace.Mode.ON_DEMAND);
		assertEquals(HISTORY, s.decide(0, BEGINNER, demand, line, stick, false, false, false));
		assertEquals(SKIP, s.decide(0, ORIGINAL, NarrationPace.DEFAULT, line, stick, false, false, false));
	}

	@Test void replayLookupUnderstoodAndAnkiKeepTheWordAndItsSource(@TempDir Path temp) {
		var event = selected("iron_axe");
		var line = word(event, BEGINNER);
		var card = new AnkiCard(line, "Yun (Premium)", null, null, BEGINNER.speechRate);
		var fields = card.fields();
		assertEquals("斧头", fields.get("Chinese"));
		assertEquals("fǔ tou", fields.get("Pinyin"));
		assertEquals("<ruby>斧<rt>fǔ</rt></ruby><ruby>头<rt>tou</rt></ruby>", fields.get("Annotated"));
		assertTrue(fields.get("English").contains("Iron Axe"));
		assertEquals("hotbar", fields.get("Action"));
		var file = temp.resolve("log.jsonl");
		try (var log = new ActionLog(file)) {
			log.add(card, new Observation(WORDS.render(event, 0), event), ActionLog.Status.SHOWN);
		}
		try (var log = new ActionLog(file)) {
			for (String key : List.of("futou", "斧头", "axe", "铁斧"))
				assertEquals(card, log.find(ALL, key).getFirst().card());
			assertEquals("铁斧", LEARNER.describe(log.find(ALL, "").getFirst().observation(), INTERMEDIATE).chinese());
		}
		var prefs = new LearningSettings(temp.resolve("learning.json"));
		assertTrue(prefs.mark(line));
		assertTrue(prefs.understood(word(selected("diamond_axe"), BEGINNER)));
		assertFalse(prefs.understood(word(event, INTERMEDIATE)));
		assertFalse(prefs.understood(WORDS.render(new Event(PICKUP, event.object(), 1), 0)));
		assertTrue(prefs.mark(word(selected("iron_pickaxe"), BEGINNER)));
		assertFalse(prefs.understood(word(selected("stone_pickaxe"), BEGINNER)));
	}
}
