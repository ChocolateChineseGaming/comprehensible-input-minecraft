package com.plortinus.comprehensibleinput;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import java.io.InputStreamReader;
import java.util.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SentenceLibraryTest {
	private final SentenceLibrary library = SentenceLibrary.load();
	private final Sentence line = library.actions().get(Action.CHOPPING).getFirst();

	@Test
	void everyLineIsReachableWithoutConsecutiveRepeats() {
		var random = new Random(42);
		for (var action : Action.values()) {
			if (action.generated) continue;
			var seen = new HashSet<Sentence>();
			Sentence previous = null;
			for (int i = 0; i < 100; i++) {
				var next = library.next(action, previous, random);
				assertEquals(action, next.action());
				assertNotEquals(previous, next);
				seen.add(next);
				previous = next;
			}
			assertEquals(new HashSet<>(library.actions().get(action)), seen);
		}
	}

	@Test
	void singleLineStillPlays() {
		var single = new SentenceLibrary(Map.of(Action.CHOPPING, List.of(line)));
		assertEquals(line, single.next(Action.CHOPPING, line, new Random()));
	}

	@Test
	void rejectsMissingSyllablesAndDuplicateLines() {
		assertThrows(IllegalArgumentException.class,
				() -> new Sentence("test", "伐木。", List.of("fá"), "Logging.", Action.CHOPPING));
		assertThrows(IllegalArgumentException.class, () -> new SentenceLibrary(Map.of(Action.CHOPPING, List.of(line, line))));
	}

	@Test
	void oldPendingCardsStillHaveTheirOriginalKeyAndAction() {
		var gson = new Gson();
		var json = gson.toJsonTree(line).getAsJsonObject();
		json.remove("action");
		json.addProperty("id", "chopping");
		var fields = new AnkiCard(gson.fromJson(json, Sentence.class), "Yun", "", null).fields();
		assertEquals("chopping", fields.get("Action"));
		assertEquals("minecraft:zh:chopping", fields.get("SentenceKey"));
	}

	@Test
	void eachLineHasAlignedCharactersAnActionAndAllBundledClips() throws Exception {
		String root = "/assets/comprehensible-input/";
		try (var reader = new InputStreamReader(getClass().getResourceAsStream(root + "sounds.json"))) {
			var sounds = JsonParser.parseReader(reader).getAsJsonObject();
			boolean personal = Boolean.getBoolean("comprehensibleInput.testPersonal");
			if (!personal && !PackagedSpeech.portable()) assertEquals(Set.of("system_voice"), sounds.keySet());
			for (var lines : library.actions().values()) {
				for (var sentence : lines) {
					assertEquals(sentence.chinese(), String.join("", sentence.characters()) + "。");
					assertEquals(sentence.action().key(), new AnkiCard(sentence, "Yun", "", null).fields().get("Action"));
					if (!personal && !PackagedSpeech.portable()) {
						assertNull(getClass().getResource(root + "sounds/" + sentence.id() + ".ogg"));
						continue;
					}
					var keys = PackagedSpeech.portable()
							? List.of(PackagedSpeech.recording(PackagedSpeech.PUBLIC_NARRATOR, sentence.chinese()))
							: List.of(sentence.id(), sentence.id() + "_binbin", sentence.id() + "_tingting");
					for (String key : keys) {
						assertNotNull(getClass().getResource(root + "sounds/" + key + ".ogg"), key);
						assertEquals("comprehensible-input:" + key, sounds.getAsJsonObject(key)
								.getAsJsonArray("sounds").get(0).getAsJsonObject().get("name").getAsString());
					}
				}
			}
		}
	}
}
