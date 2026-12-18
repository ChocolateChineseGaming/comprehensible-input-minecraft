package com.plortinus.comprehensibleinput;

import com.google.gson.reflect.TypeToken;
import com.plortinus.comprehensibleinput.CorePhrases.Rule;
import com.plortinus.comprehensibleinput.LearnerNarration.Observation;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import com.plortinus.comprehensibleinput.VoicePack.Reading;
import java.util.HashSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.LearningLevel.*;
import static org.junit.jupiter.api.Assertions.*;

class CorePhrasesTest {
	private static final SentenceLibrary LIBRARY = SentenceLibrary.load();
	private static final Vocabulary WORDS = new Vocabulary();
	private static final LearnerNarration LINES = new LearnerNarration(LIBRARY, WORDS);

	private static Event item(Action action, String name, int count) {
		return new Event(action, "item/minecraft:" + name, count);
	}

	private static Observation observation(Rule row, String name) {
		var action = row.action();
		Event source = name != null
				? new Event(action, row.registry() + "/minecraft:" + name, Math.max(1, row.count()))
				: switch (action) {
					case PRESS_BUTTON -> new Event(action, "block/minecraft:stone_button", 1);
					case STRIP_LOG -> item(action, "iron_axe", 1);
					case SHOOT_BOW -> item(action, "bow", 1);
					case SHIELD_BLOCK -> item(action, "shield", 1);
					default -> null;
				};
		Sentence original;
		if (action.fixed() || action.learnerMovement()) original = LearnerNarration.fact(action, ORIGINAL, source);
		else if (action.vehicleChange()) original = LearnerNarration.vehicleChange(action, ORIGINAL);
		else if (action.generated) {
			assertTrue(WORDS.supports(source), row.toString());
			original = WORDS.render(source, 0);
		} else original = LIBRARY.actions().get(action).getFirst();
		return new Observation(original, source);
	}

	@Test void everyRuleReachesHistoryWithMatchingAudioAndPinyin() {
		List<Rule> rules = Vocabulary.read("core-phrases", new TypeToken<>() {});
		var audio = ReleaseReadings.collect(LIBRARY, WORDS);
		SerenaReadings.collect(LIBRARY, WORDS).forEach(audio::putIfAbsent);
		var ids = new HashSet<String>();
		assertFalse(rules.isEmpty());
		for (var rule : rules) {
			assertTrue(rule.beginner() != null || rule.intermediate() != null);
			assertEquals(rule.objects() == null, rule.registry() == null);
			assertTrue(rule.count() >= 0);
			if (rule.objects() != null) {
				assertFalse(rule.objects().isEmpty());
				assertEquals(rule.objects().size(), new HashSet<>(rule.objects()).size());
			} else assertEquals(0, rule.count());
			for (var level : List.of(BEGINNER, INTERMEDIATE)) {
				var text = level == BEGINNER ? rule.beginner() : rule.intermediate();
				if (text == null) continue;
				assertEquals(3, text.size());
				var expected = rule.phrase(level, null);
				assertTrue(ids.add(expected.id()), expected.id());
				assertEquals(expected.pinyin(), audio.get(new Reading(expected.chinese(), level.speechRate)), expected.id());
				var hsk = HskGuide.analyze(expected);
				assertTrue(hsk.available(), expected.id());
				assertNotNull(hsk.focus(), expected.id());
				assertEquals(text.get(1), String.join(" ", hsk.words().stream().map(HskGuide.Word::pinyin).toList()));
				for (String name : rule.objects() == null ? List.of("") : rule.objects()) {
					var observed = observation(rule, name.isEmpty() ? null : name);
					var actual = LINES.describe(observed, level);
					assertEquals(expected.id(), actual.id(), observed.toString());
					assertEquals(text.getFirst(), actual.chinese());
					assertEquals(text.get(2), actual.english());
					assertEquals(observed.original(), LINES.describe(observed, ORIGINAL));
					assertEquals(1, rules.stream().filter(r -> r.action() == rule.action() && r.matches(observed.source())
							&& r.phrase(level, null) != null).count(), expected.id());
				}
			}
		}
	}

	@Test void aQuantityOrMaterialNeedsExplicitEvidence() {
		for (int n : List.of(1, 2, 4, 8, 16, 64)) {
			for (String output : List.of("oak_planks", "bowl")) {
				var craft = item(CRAFT, output, n);
				var message = LINES.event(craft, BEGINNER, WORDS.render(craft, 0));
				assertEquals(n == 4, message.chinese().contains("四"), message.chinese());
			}
			for (var level : List.of(BEGINNER, INTERMEDIATE)) {
				assertTrue(LearnerNarration.fact(ADD_FUEL, level, item(ADD_FUEL, "coal", n)).chinese().contains("煤"));
				for (String other : List.of("charcoal", "oak_planks", "stick"))
					assertFalse(LearnerNarration.fact(ADD_FUEL, level, item(ADD_FUEL, other, n)).chinese().contains("煤"));
				var pick = item(PICKUP, "book", n);
				assertEquals(n == 1, LINES.event(pick, level, WORDS.render(pick, 0)).chinese().contains("一本书"));
			}
		}
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			assertFalse(LearnerNarration.fact(ADD_FUEL, level).chinese().contains("煤"));
			assertFalse(LearnerNarration.fact(ADD_FUEL, level, item(PICKUP, "coal", 1)).chinese().contains("煤"));
			assertNull(CorePhrases.find(CRAFT, level, item(CRAFT, "bamboo_planks", 4), WORDS));
			assertNull(CorePhrases.find(REMOVE_HELMET, level, item(REMOVE_HELMET, "iron_helmet", 1), WORDS));
			assertFalse(LearnerNarration.fact(REMOVE_BOOTS, level, item(REMOVE_BOOTS, "leather_boots", 1))
					.chinese().contains("铁"));
		}
	}
}
