package com.plortinus.comprehensibleinput;

import static org.junit.jupiter.api.Assertions.*;

import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LearningSettingsTest {
	@TempDir Path temp;
	private final List<Sentence> examples = SentenceLibrary.load().actions().get(Action.CHOPPING);

	@Test void narratorVolumeMigratesIndependentlyAndPreservesOtherPreferences() throws Exception {
		var path = temp.resolve("learning.json");
		Files.writeString(path, """
				{"pinyin":true,"english":false,"understood":["我在游泳。"],"level":"INTERMEDIATE"}
				""");
		var prefs = new LearningSettings(path);
		assertEquals(100, prefs.voiceVolume());
		assertTrue(prefs.setVoiceVolume(36));
		assertTrue(prefs.togglePinyin());
		var loaded = new LearningSettings(path);
		assertEquals(36, loaded.voiceVolume());
		assertEquals(LearningLevel.INTERMEDIATE, loaded.level());
		assertEquals(List.of("我在游泳。"), loaded.sentences());
		assertFalse(loaded.pinyin() || loaded.english());
		assertTrue(loaded.setVoiceVolume(0));
		assertEquals(0, new LearningSettings(path).voiceVolume());
		assertThrows(IllegalArgumentException.class, () -> loaded.setVoiceVolume(101));
		assertThrows(IllegalArgumentException.class, () -> loaded.setVoiceVolume(-1));
	}

	@Test void levelsSurviveRestartAndOldProfilesKeepAllProgress() throws Exception {
		Path file = temp.resolve("learning.json");
		assertEquals(LearningLevel.BEGINNER, new LearningSettings(file).level());
		Files.writeString(file, """
				{"pinyin":false,"english":true,"understood":["我在游泳。"]}
				""");
		var prefs = new LearningSettings(file);
		assertEquals(LearningLevel.BEGINNER, prefs.level());
		assertEquals(NarrationPace.PRACTICE, prefs.pace());
		for (var level : List.of(LearningLevel.INTERMEDIATE, LearningLevel.ORIGINAL, LearningLevel.BEGINNER)) {
			assertTrue(prefs.select(level));
			prefs = new LearningSettings(file);
			assertEquals(level, prefs.level());
			assertFalse(prefs.pinyin());
			assertTrue(prefs.english());
			assertEquals(List.of("我在游泳。"), prefs.sentences());
		}
	}

	@Test void newProfilesStartQuietlyAndCustomTimingSurvivesAllOtherChanges() {
		var file = temp.resolve("learning.json");
		var prefs = new LearningSettings(file);
		assertEquals(NarrationPace.DEFAULT, prefs.pace());
		assertEquals(100, prefs.pace().readingTicks(LearningLevel.BEGINNER));
		assertEquals(80, prefs.pace().readingTicks(LearningLevel.INTERMEDIATE));
		var custom = prefs.pace().withGap(LearningLevel.BEGINNER, 20).withReading(7).withMode(NarrationPace.Mode.ON_DEMAND);
		assertTrue(prefs.setPace(custom));
		assertTrue(prefs.select(LearningLevel.INTERMEDIATE));
		assertTrue(prefs.togglePinyin());
		assertTrue(prefs.mark(examples.getFirst()));
		var loaded = new LearningSettings(file);
		assertEquals(custom, loaded.pace());
		assertEquals(140, loaded.pace().readingTicks(loaded.level()));
		assertEquals(40, loaded.pace().readingTicks(LearningLevel.ORIGINAL));
		assertTrue(loaded.understood(examples.getFirst()));
		assertFalse(loaded.pinyin());
		assertThrows(IllegalArgumentException.class, () -> custom.withReading(1));
		assertThrows(IllegalArgumentException.class, () -> custom.withGap(LearningLevel.BEGINNER, -1));
		assertThrows(IllegalArgumentException.class, () -> custom.withGap(LearningLevel.INTERMEDIATE, -1));
	}

	@Test void migrateTheOldDefaultInMemoryButKeepANewExplicitTwelveSeconds() throws Exception {
		var file = temp.resolve("learning.json");
		var old = """
				{"pinyin":false,"english":true,"level":"INTERMEDIATE","understood":["我在游泳。"],"voiceVolume":63,
				 "pace":{"mode":"IMMERSIVE","gapSeconds":12,"readingSeconds":0,"beginnerGapSeconds":0}}
				""";
		Files.writeString(file, old);
		var prefs = new LearningSettings(file);
		assertEquals(old, Files.readString(file));
		assertTrue(prefs.pace().adaptsToActions(LearningLevel.BEGINNER));
		assertTrue(prefs.pace().adaptsToActions(LearningLevel.INTERMEDIATE));
		assertFalse(prefs.pace().followsActions(LearningLevel.ORIGINAL));
		assertTrue(prefs.setPace(prefs.pace().withGap(LearningLevel.INTERMEDIATE, 12)));
		var restored = new LearningSettings(file);
		assertEquals(12, restored.pace().gapFor(LearningLevel.INTERMEDIATE));
		assertEquals(0, restored.pace().gapFor(LearningLevel.BEGINNER));
		assertEquals(63, restored.voiceVolume());
		assertFalse(restored.pinyin());
		assertEquals(List.of("我在游泳。"), restored.sentences());
	}

	@Test void olderCustomizedDurationsKeepTheirOriginalTiming() throws Exception {
		for (int seconds : NarrationPace.GAPS) {
			var file = temp.resolve("old-" + seconds + ".json");
			Files.writeString(file, """
					{"pinyin":true,"english":false,"understood":["我在游泳。"],
					 "pace":{"mode":"IMMERSIVE","gapSeconds":%d,"readingSeconds":7}}
					""".formatted(seconds));
			var prefs = new LearningSettings(file);
			assertEquals(seconds == 12, prefs.pace().followsActions(LearningLevel.BEGINNER));
			assertFalse(prefs.pace().followsActions(LearningLevel.INTERMEDIATE));
			assertEquals(seconds, prefs.pace().gapFor(LearningLevel.INTERMEDIATE));
			assertEquals(7, prefs.pace().readingSeconds());
			assertTrue(prefs.setPace(prefs.pace().withGap(LearningLevel.BEGINNER, 12)));
			var restored = new LearningSettings(file);
			assertEquals(12, restored.pace().gapFor(LearningLevel.BEGINNER));
			assertEquals(seconds, restored.pace().gapFor(LearningLevel.INTERMEDIATE));
			assertFalse(restored.english());
			assertEquals(List.of("我在游泳。"), restored.sentences());
		}
	}

	@Test void bothHintsAreIndependentAndPersist() {
		Path file = temp.resolve("nested/learning.json");
		var prefs = new LearningSettings(file);
		assertTrue(prefs.pinyin());
		assertTrue(prefs.english());
		assertFalse(Files.exists(file));
		for (var state : List.of("01", "00", "10", "11")) {
			if (prefs.pinyin() != (state.charAt(0) == '1')) assertTrue(prefs.togglePinyin());
			else assertTrue(prefs.toggleEnglish());
			prefs = new LearningSettings(file);
			assertEquals(state.charAt(0) == '1', prefs.pinyin());
			assertEquals(state.charAt(1) == '1', prefs.english());
		}
	}

	@Test void exactWordsFollowTheLearnerAcrossIdsButNotParaphrases() {
		Path file = temp.resolve("learning.json");
		var prefs = new LearningSettings(file);
		var line = examples.getFirst();
		var other = examples.get(1);
		var same = new Sentence("different_id", line.chinese(), line.pinyin(), line.english(), line.action());
		assertTrue(prefs.mark(line));
		assertTrue(prefs.mark(same));
		assertTrue(prefs.understood(same));
		assertFalse(prefs.understood(other));
		assertTrue(prefs.toggleEnglish());
		assertTrue(prefs.mark(other));
		var loaded = new LearningSettings(file);
		assertFalse(loaded.english());
		assertEquals(List.of(other.chinese(), line.chinese()), loaded.sentences());
		assertTrue(loaded.restore(same.chinese()));
		assertFalse(new LearningSettings(file).understood(line));
		assertTrue(new LearningSettings(file).understood(other));
	}

	@Test void restoringOneOfManySentencesKeepsTheRest() {
		var file = temp.resolve("learning.json");
		var prefs = new LearningSettings(file);
		var lines = SentenceLibrary.load().actions().values().stream().flatMap(List::stream).limit(26).toList();
		lines.forEach(line -> assertTrue(prefs.mark(line)));
		assertEquals(26, new LearningSettings(file).sentences().size());
		assertTrue(prefs.restore(lines.getFirst().chinese()));
		assertEquals(25, new LearningSettings(file).sentences().size());
		assertTrue(prefs.understood(lines.getLast()));
	}

	@Test void badFilesAreNotReplacedOrPartiallyApplied() throws Exception {
		var file = temp.resolve("learning.json");
		for (String invalid : List.of("not-json", "null", "{}", "{\"pinyin\":false,\"english\":false,\"understood\":[null]}")) {
			Files.writeString(file, invalid);
			var prefs = new LearningSettings(file);
			assertTrue(prefs.unreadable());
			assertTrue(prefs.pinyin() && prefs.english());
			assertFalse(prefs.toggleEnglish());
			assertFalse(prefs.mark(examples.getFirst()));
			assertEquals(invalid, Files.readString(file));
		}
	}

	@Test void failedWriteDoesNotChangeTheActivePreferences() throws Exception {
		var file = temp.resolve("config/learning.json");
		var prefs = new LearningSettings(file);
		Files.writeString(file.getParent(), "blocked");
		assertFalse(prefs.togglePinyin());
		assertFalse(prefs.mark(examples.getFirst()));
		assertFalse(prefs.select(LearningLevel.INTERMEDIATE));
		assertFalse(prefs.setPace(NarrationPace.PRACTICE));
		assertEquals(NarrationPace.DEFAULT, prefs.pace());
		assertEquals(LearningLevel.BEGINNER, prefs.level());
		assertTrue(prefs.pinyin());
		assertTrue(prefs.sentences().isEmpty());
	}
}
