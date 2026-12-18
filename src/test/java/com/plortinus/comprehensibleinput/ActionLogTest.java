package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.LearnerNarration.Observation;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.plortinus.comprehensibleinput.ActionLog.Filter.*;
import static com.plortinus.comprehensibleinput.ActionLog.Status;
import static org.junit.jupiter.api.Assertions.*;

class ActionLogTest {
	@TempDir Path temp;
	private final Sentence line = new Sentence("open", "我打开了门。", List.of("Wǒ","dǎ","kāi","le","mén"),
			"I opened the door.", Action.OPEN_DOOR, "橡木门 · Oak Door");
	private final AnkiCard card = new AnkiCard(line, "Yun", null, null, LearningLevel.BEGINNER.speechRate);
	private final Observation oak = new Observation(line, new Event(Action.OPEN_DOOR, "block/minecraft:oak_door", 1));

	@Test void preserveLearningLevelThroughVoiceFallbackInterruptionsAndReload() {
		var file = temp.resolve("levels.jsonl");
		var normal = new AnkiCard(line, "Other", null, null);
		try (var log = new ActionLog(file)) {
			log.add(card, oak, Status.MANUAL);
			log.add(card, oak, Status.QUIET, LearningLevel.INTERMEDIATE);
			long id = log.add(card, oak, Status.SHOWN, LearningLevel.BEGINNER);
			log.updateVoice(id, normal);
			log.status(id, Status.INTERRUPTED);
		}
		try (var log = new ActionLog(file)) {
			var items = log.find(ALL, "");
			assertEquals(Status.INTERRUPTED, items.getFirst().status());
			assertTrue(items.getFirst().beginner());
			assertFalse(items.get(1).beginner());
			assertNull(items.getLast().level());
			assertTrue(items.getLast().beginner());
			assertFalse(log.failed());
		}
	}

	@Test void compareOnlyDescribesCraftingMaterialsRecordedAtTheTime() throws Exception {
		var file = temp.resolve("log.jsonl");
		var words = new Vocabulary();
		var narrator = new LearnerNarration(SentenceLibrary.load(), words);
		var item = new Event(Action.CRAFT, "item/minecraft:stone_pickaxe", 1);
		var original = words.render(item, 0);
		var reading = new AnkiCard(narrator.event(item, LearningLevel.BEGINNER, original), "", null, null);
		try (var log = new ActionLog(file)) {
			log.add(reading, new Observation(original, item), Status.QUIET);
			log.add(reading, new Observation(original, item.withCraftMaterial()), Status.SHOWN);
		}
		// Earlier versions logged the result but had no field for the ingredients.
		String saved = Files.readString(file);
		String legacy = saved.replace(",\"materialConfirmed\":false", "");
		assertNotEquals(saved, legacy);
		Files.writeString(file, legacy);
		try (var log = new ActionLog(file)) {
			var entries = log.find(ALL, "");
			assertEquals(2, entries.size());
			assertEquals("我用石头做了一把镐。", narrator.describe(entries.getFirst().observation(), LearningLevel.INTERMEDIATE).chinese());
			assertEquals("我做了一把石镐。", narrator.describe(entries.getLast().observation(), LearningLevel.INTERMEDIATE).chinese());
		}
	}

	@Test void keepsInterruptedOccurrenceSeparateAcrossSessionsAndVoiceChanges() throws Exception {
		var file = temp.resolve("log.jsonl");
		var fallback = new AnkiCard(line, "Binbin", "_binbin", null);
		var birch = new Observation(line, new Event(Action.OPEN_DOOR, "block/minecraft:birch_door", 1));
		try (var log = new ActionLog(file)) {
			long first = log.add(card, oak, Status.SHOWN);
			long second = log.add(card, birch, Status.QUIET);
			long occurred = log.entry(second).time();
			log.status(first, Status.INTERRUPTED);
			log.updateVoice(first, fallback);
			log.status(second, Status.SHOWN);
			assertEquals(occurred, log.entry(second).time());
			assertEquals(birch, log.entry(second).observation());
			assertEquals(Status.SHOWN, log.entry(second).status());
			log.add(card, oak, Status.QUIET);
			assertEquals(List.of(3L, 2L, 1L), log.find(ALL, "").stream().map(ActionLog.Entry::id).toList());
		}
		assertFalse(Files.readString(file).contains("base64"));
		try (var log = new ActionLog(file)) {
			var cut = log.find(INTERRUPTED, "da kai").getFirst();
			assertEquals(fallback, cut.card());
			assertEquals(oak, cut.observation());
			assertEquals(1, log.find(INTERRUPTED, "DǍKĀI").size());
			assertEquals(1, log.find(QUIET, "打开").size());
			assertEquals(birch, log.find(ALL, "OPENED").get(1).observation());
			assertEquals(3, log.find(ALL, "oak door").size());
			assertTrue(log.find(ALL, "关上").isEmpty());
			assertEquals(4, log.add(card, null, Status.MANUAL));
			assertFalse(log.failed());
		}
	}

	@Test void compactsAndPreservesOnlyRecentOccurrences() throws Exception {
		var file = temp.resolve("log.jsonl");
		try (var log = new ActionLog(file)) {
			for (int i = 1; i <= 2 * ActionLog.LIMIT; i++) log.add(card, oak, Status.SHOWN);
			assertNull(log.entry(1));
			log.status(1, Status.INTERRUPTED);
			log.status(2 * ActionLog.LIMIT - 1, Status.REPLACED);
		}
		try (var rows = Files.lines(file)) { assertEquals(ActionLog.LIMIT + 1, rows.count()); }
		try (var log = new ActionLog(file)) {
			assertEquals(ActionLog.LIMIT, log.find(ALL, "").size());
			assertEquals(2 * ActionLog.LIMIT, log.find(ALL, "").getFirst().id());
			assertEquals(ActionLog.LIMIT + 1, log.find(ALL, "").getLast().id());
			assertEquals(1, log.find(INTERRUPTED, "").size());
			assertEquals(Status.REPLACED, log.find(INTERRUPTED, "").getFirst().status());
		}
	}

	@Test void restartCanAppendToACompleteRowWithoutAFinalNewline() throws Exception {
		var file = temp.resolve("log.jsonl");
		try (var log = new ActionLog(file)) { log.add(card, oak, Status.INTERRUPTED); }
		Files.writeString(file, Files.readString(file).stripTrailing());
		try (var log = new ActionLog(file)) {
			log.add(card, null, Status.MANUAL);
			log.add(card, oak, Status.QUIET);
		}
		try (var log = new ActionLog(file)) {
			assertFalse(log.failed());
			assertEquals(List.of(Status.QUIET, Status.MANUAL, Status.INTERRUPTED),
					log.find(ALL, "").stream().map(ActionLog.Entry::status).toList());
		}
	}

	@Test void brokenFileStaysIntactAndValidRowsRemainReadable() throws Exception {
		var file = temp.resolve("log.jsonl");
		try (var log = new ActionLog(file)) { log.add(card, oak, Status.INTERRUPTED); }
		String data = Files.readString(file) + "{";
		Files.writeString(file, data);
		try (var log = new ActionLog(file)) {
			assertTrue(log.failed());
			assertEquals(card, log.find(INTERRUPTED, "").getFirst().card());
			log.add(card, oak, Status.QUIET);
			assertEquals(2, log.find(ALL, "").size());
		}
		assertEquals(data, Files.readString(file));
	}
}
