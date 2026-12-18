package com.plortinus.comprehensibleinput;

import com.google.gson.reflect.TypeToken;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Reviewed readings shared with the study decks. Only use evidence available to live narration. */
final class CorePhrases {
	record Rule(Action action, String name, String registry, List<String> objects, int count,
			List<String> beginner, List<String> intermediate) {
		boolean matches(Event source) {
			if (objects == null) return true;
			if (source == null || source.action() != action || source.water() || source.count() < 1
					|| count != 0 && count != source.count()) return false;
			String prefix = registry + "/minecraft:";
			return source.object().startsWith(prefix) && objects.contains(source.object().substring(prefix.length()));
		}

		Sentence phrase(LearningLevel level, String detail) {
			var text = level == LearningLevel.BEGINNER ? beginner : intermediate;
			if (text == null) return null;
			var key = "study_core_" + action.key() + "_" + name + "_" + level.speechRate;
			return new Sentence(key, text.getFirst(), List.of(text.get(1).split(" ")), text.get(2), action, detail);
		}
	}

	private static final Map<Action, List<Rule>> RULES = new EnumMap<>(Action.class);
	static {
		var rows = Vocabulary.read("core-phrases", new TypeToken<List<Rule>>() {});
		for (var rule : rows) RULES.computeIfAbsent(rule.action, a -> new ArrayList<>()).add(rule);
	}

	private CorePhrases() {}

	static Sentence find(Action action, LearningLevel level, Event source, Vocabulary vocabulary) {
		if (level == LearningLevel.ORIGINAL) return null;
		var rules = RULES.get(action);
		if (rules == null) return null;
		for (var rule : rules) {
			if (!rule.matches(source)) continue;
			String detail = vocabulary == null || source == null ? null : vocabulary.name(source);
			var phrase = rule.phrase(level, detail);
			if (phrase != null) return phrase;
		}
		return null;
	}
}
