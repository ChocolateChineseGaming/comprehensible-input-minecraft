package com.plortinus.comprehensibleinput;

import com.google.gson.JsonParser;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.HskGuide.*;
import static com.plortinus.comprehensibleinput.LearningLevel.BEGINNER;
import static org.junit.jupiter.api.Assertions.*;

class HskGuideTest {
	private static final Vocabulary VOCAB = new Vocabulary();
	private static final SentenceLibrary LIBRARY = SentenceLibrary.load();
	private static final LearnerNarration NARRATOR = new LearnerNarration(LIBRARY, VOCAB);

	private Sentence item(Action action, String name) {
		return study(new Event(action, "item/minecraft:" + name, 1));
	}

	private Sentence study(Event event) {
		return NARRATOR.event(event, BEGINNER, VOCAB.render(event, 0));
	}

	private static List<String> levels(Lesson lesson) {
		return lesson.words().stream().map(w -> w.chinese() + "/" +
				(w.rank().level() == null ? w.rank().track() : w.rank().level())).toList();
	}

	@Test void anEasyGrammarPointCanContainDifficultWords() {
		var sand = NARRATOR.core(LIBRARY.actions().get(DIG_SAND).getFirst(), null, BEGINNER);
		assertEquals("我在挖沙子。", sand.chinese());
		var lesson = analyze(sand);
		assertEquals("1.64", lesson.focus());
		assertEquals("Action in progress · 在", lesson.cue());
		assertEquals(List.of("我/1", "在/1", "挖/6", "沙子/5"), levels(lesson));
		assertEquals("shā zi", lesson.words().getLast().pinyin());
		assertEquals("1", analyze(item(EAT, "apple")).grammarLevel());
		var finished = analyze(item(FINISH_EATING, "apple"));
		assertEquals("2", finished.grammarLevel());
		assertEquals("Result after a verb · 完", finished.cue());
	}

	@Test void onlyTheSpokenNounIsRatedAndNamesStayWhole() {
		var wood = item(PICKUP, "oak_log");
		assertEquals("我拿到了木头。", wood.chinese());
		assertTrue(wood.detail().contains("橡木原木"));
		var lesson = analyze(wood);
		assertEquals("3.57", lesson.focus());
		assertEquals("Result after a verb · 到", lesson.cue());
		assertEquals(List.of("我/1", "拿/2", "到/1", "了/1", "木头/5"), levels(lesson));
		assertEquals("羊毛/everyday", levels(analyze(item(PICKUP, "white_wool"))).getLast());
		var pickaxe = analyze(item(HOTBAR, "iron_pickaxe"));
		assertNull(pickaxe.grammarLevel());
		assertEquals(List.of("铁镐/game"), levels(pickaxe));
		var apple = analyze(VOCAB.lookup(new Event(LOOK, "item/minecraft:golden_apple", 1)));
		assertNull(apple.grammarLevel());
		assertEquals(List.of("金苹果/game"), levels(apple));
	}

	@Test void useTheSenseAndPronunciationInThisSentence() {
		var feed = analyze(study(new Event(FEED, "entity/minecraft:cow", 1)));
		assertEquals(List.of("我/1", "喂/5", "了/1", "牛/3"), levels(feed));
		var bark = analyze(item(STRIP_LOG, "iron_axe"));
		assertEquals(new Word("去掉", "qù diào", new Rank("everyday", null)), bark.words().get(1));
		var earlier = new Sentence("earlier", "我剥掉了树皮。", List.of("Wǒ", "bō", "diào", "le", "shù", "pí"),
				"I stripped the bark off.", STRIP_LOG);
		assertEquals(new Word("剥", "bō", new Rank("unlisted", null)), analyze(earlier).words().get(1));
		var cow = analyze(study(new Event(ATTACK, "entity/minecraft:cow", 1)));
		assertEquals(List.of("我/1", "在/1", "打/2", "这/1", "头/3", "牛/3"), levels(cow));
		var sheep = analyze(study(new Event(ATTACK, "entity/minecraft:sheep", 1)));
		assertEquals(new Word("只", "zhī", new Rank("hsk", "1")), sheep.words().get(4));
		var made = analyze(item(CRAFT, "stone_pickaxe"));
		assertEquals(List.of("我/1", "做/1", "了/1", "一/1", "把/3", "石镐/game"), levels(made));
	}

	@Test void noInventedGradesForAnUnreviewedFrameOrAnUnknownObject() {
		for (String text : List.of("我在挖了。", "我喜欢苹果。", "我捡到了陌生物品。")) {
			var lesson = analyze(fixture(text));
			assertFalse(lesson.available());
			assertNull(lesson.focus());
			assertTrue(lesson.words().isEmpty());
		}
		var word = analyze(fixture("陌生物品"));
		assertFalse(word.available());
		assertNull(word.focus());
		assertEquals(List.of("陌生物品/unknown"), levels(word));
	}

	private static Sentence fixture(String text) {
		boolean phrase = text.endsWith("。");
		return new Sentence("test", text, Collections.nCopies(text.codePointCount(0, text.length()) - (phrase ? 1 : 0), "x"),
				"test", phrase ? PICKUP : HOTBAR);
	}

	private static void verify(Sentence line) {
		var lesson = analyze(line);
		String text = line.chinese();
		assertTrue(lesson.available(), text);
		if (line.punctuation().isEmpty()) {
			assertNull(lesson.grammarLevel(), text);
			assertEquals(1, lesson.words().size(), text);
		} else {
			assertNotNull(lesson.grammarLevel(), text);
			assertNotNull(lesson.cue(), text);
		}
		assertEquals(text, lesson.words().stream().map(Word::chinese).collect(Collectors.joining()) + line.punctuation());
		assertEquals(String.join(" ", line.pinyin()), lesson.words().stream().map(Word::pinyin).collect(Collectors.joining(" ")), text);
		for (var word : lesson.words()) {
			assertNotEquals("unknown", word.rank().track(), text);
			assertEquals("hsk".equals(word.rank().track()), word.rank().level() != null, text);
		}
	}

	@Test void fixedReadingsAndAllClockMinutesHaveAReviewedFocus() {
		LIBRARY.actions().values().forEach(group -> group.forEach(line -> {
			verify(line);
			verify(NARRATOR.core(line, null, BEGINNER));
		}));
		for (var action : Action.values()) {
			if (action.fixed() || action.learnerMovement()) verify(LearnerNarration.fact(action, BEGINNER));
			if (action.playerState()) verify(LearnerNarration.playerState(action));
			if (action.vehicleChange()) verify(LearnerNarration.vehicleChange(action, BEGINNER));
		}
		for (int minute = 0; minute < 1440; minute++) verify(new Environment(minute, null, null, null).clock());
	}

	@Test void liveDescriptionsAndPreciseManualQueriesPreserveAllWordsAndSyllables() {
		var tools = VOCAB.keys().stream().map(key -> new Event(STRIKE, key, 1)).filter(VOCAB::supports).toList();
		for (var key : VOCAB.keys()) for (var action : Action.values()) {
			var event = new Event(action, key, 1);
			if (!VOCAB.supports(event)) continue;
			verify(study(event));
			if (action == LOOK) verify(VOCAB.lookup(event));
			if (action == ATTACK) {
				for (var tool : tools) verify(study(VOCAB.attack(tool, event)));
				verify(LearnerNarration.fact(SPEAR_HIT, BEGINNER, new Event(SPEAR_HIT, key, 1)));
			}
			if (action == CRAFT && key.endsWith("_pickaxe")) verify(study(event.withCraftMaterial()));
			for (int count : List.of(1, 2, 64, 100)) {
				var counted = new Event(action, key, count);
				if (!VOCAB.supports(counted)) continue;
				if (action == LOOK || action == HOLD || action == HAVE) {
					for (int i = 0; i < VOCAB.variantCount(counted); i++) verify(VOCAB.render(counted, i));
				} else if (count > 1) verify(study(counted));
				var water = new Event(action, key, count, true);
				if (key.endsWith("potion") && VOCAB.supports(water)) verify(study(water));
			}
		}
	}

	@Test void beginnerRecordingsAreReviewableWhenBuildingSerena() throws Exception {
		if (!Boolean.getBoolean("comprehensibleInput.testSerena")) return;
		try (var stream = getClass().getResourceAsStream("/assets/comprehensible-input/offline-15.json")) {
			assertNotNull(stream);
			var voices = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
			var readings = voices.getAsJsonObject("Mandarin (Offline)");
			assertTrue(readings.size() > 0);
			for (var text : readings.keySet()) verify(fixture(text));
		}
	}
}
