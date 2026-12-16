package com.plortinus.comprehensibleinput;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.random.RandomGenerator;

public record SentenceLibrary(Map<Action, List<Sentence>> actions) {
	public record Sentence(String id, String chinese, List<String> pinyin, String english, Action action, String detail) {
		public Sentence(String id, String chinese, List<String> pinyin, String english, Action action) {
			this(id, chinese, pinyin, english, action, null);
		}

		public boolean coreAudio() { return !action.generated && !id.startsWith("study_"); }
		private static boolean word(Action action, String id) {
			return action == Action.HOTBAR || action == Action.LOOK && id.startsWith("name_");
		}

		public String punctuation() { return word(action, id) ? "" : "。"; }

		public Sentence {
			// Pending Anki saves made before action groups were introduced were all chopping.
			if (action == null) action = Action.CHOPPING;
			pinyin = List.copyOf(pinyin);
			boolean word = word(action, id);
			if (!id.matches("[a-z0-9_]+") || english.isBlank()
					|| (word ? !chinese.matches("[\\p{IsHan}A-Za-z]+") : !chinese.endsWith("。"))
					|| pinyin.isEmpty() || pinyin.stream().anyMatch(String::isBlank)
					|| chinese.codePointCount(0, chinese.length()) != pinyin.size() + (word ? 0 : 1)) {
				throw new IllegalArgumentException("Invalid sentence or pinyin alignment: " + id);
			}
		}

		public List<String> characters() {
			return chinese.codePoints().limit(pinyin.size()).mapToObj(Character::toString).toList();
		}
	}

	public SentenceLibrary {
		var copy = new EnumMap<Action, List<Sentence>>(Action.class);
		var ids = new HashSet<String>();
		var texts = new HashSet<String>();
		actions.forEach((action, lines) -> {
			if (lines.isEmpty()) throw new IllegalArgumentException("Empty action: " + action);
			for (var line : lines) {
				if (line.action != action || !ids.add(line.id) || !texts.add(line.chinese)) {
					throw new IllegalArgumentException("Duplicate or misplaced sentence: " + line.id);
				}
			}
			copy.put(action, List.copyOf(lines));
		});
		actions = Collections.unmodifiableMap(copy);
	}

	public static SentenceLibrary load() {
		var stream = SentenceLibrary.class.getResourceAsStream("/assets/comprehensible-input/sentences.json");
		if (stream == null) throw new IllegalStateException("Missing sentences.json");
		try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
			var gson = new Gson();
			var groups = JsonParser.parseReader(reader).getAsJsonObject();
			var actions = new EnumMap<Action, List<Sentence>>(Action.class);
			for (Action action : Action.values()) {
				if (action.generated) continue;
				var group = groups.remove(action.key());
				if (group == null) throw new IllegalArgumentException("Missing sentences for " + action);
				var lines = new ArrayList<Sentence>();
				for (var entry : group.getAsJsonArray()) {
					entry.getAsJsonObject().addProperty("action", action.name());
					lines.add(gson.fromJson(entry, Sentence.class));
				}
				actions.put(action, lines);
			}
			if (!groups.isEmpty()) throw new IllegalArgumentException("Unknown actions: " + groups.keySet());
			return new SentenceLibrary(actions);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	public Sentence next(Action action, Sentence previous, RandomGenerator random) {
		var lines = actions.get(action);
		if (lines.size() == 1) return lines.getFirst();
		int skip = previous == null ? -1 : lines.indexOf(previous);
		int index = random.nextInt(skip < 0 ? lines.size() : lines.size() - 1);
		return lines.get(skip >= 0 && index >= skip ? index + 1 : index);
	}
}
