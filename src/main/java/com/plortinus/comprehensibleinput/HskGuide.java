package com.plortinus.comprehensibleinput;

import com.google.gson.reflect.TypeToken;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Offline, on-demand analysis of the exact words saved in History. */
public final class HskGuide {
	public record Rank(String track, String level) {}
	public record Word(String chinese, String pinyin, Rank rank) {}
	public record Lesson(String focus, String cue, List<Word> words) {
		public Lesson {
			words = List.copyOf(words);
		}

		public boolean available() {
			return !words.isEmpty() && words.stream().noneMatch(w -> "unknown".equals(w.rank.track));
		}

		/** A reviewed grammar point, independent of the vocabulary in the object slot. */
		public String grammarLevel() {
			return focus == null ? null : focus.substring(0, focus.indexOf('.'));
		}
	}

	private record Frame(String focus, List<String> tokens, String marker) {}
	private record Rules(Map<String, String> cues, Map<String, Rank> words, Map<String, Rank> measures,
			Set<String> nouns, List<Frame> patterns) {}
	private record Slot(Frame frame, String before, String after) {}
	private static final Rules RULES = Vocabulary.read("hsk-history", new TypeToken<>() {});
	private static final Map<String, Frame> FIXED = new HashMap<>();
	private static final List<Slot> SLOTS = new ArrayList<>();
	private static final Rank UNKNOWN = new Rank("unknown", null);
	private static final Pattern COUNT = Pattern.compile("(这|那|几|[零一二两三四五六七八九十百千]+)(.)(.+)");
	private static final Pattern CLOCK = Pattern.compile("现在是(凌晨|早上|上午|中午|下午|傍晚|晚上)"
			+ "([零一二两三四五六七八九十]+)点(整|[零一二三四五六七八九十]+分)");

	static {
		for (var frame : RULES.patterns) {
			String text = String.join("", frame.tokens);
			int slot = text.indexOf('*');
			if (slot == -1) FIXED.put(text, frame);
			else SLOTS.add(new Slot(frame, text.substring(0, slot), text.substring(slot + 1)));
		}
		// Prefer a more specific frame when several share the same first words.
		SLOTS.sort((a, b) -> Integer.compare(b.before.length() + b.after.length(), a.before.length() + a.after.length()));
	}

	private HskGuide() {}

	public static Lesson analyze(Sentence line) {
		var parts = new Parts(line);
		if (line.punctuation().isEmpty()) {
			parts.add(line.chinese());
			return new Lesson(null, null, parts.words);
		}
		String text = line.chinese().substring(0, line.chinese().length() - 1);
		var fixed = FIXED.get(text);
		if (fixed != null) {
			fixed.tokens.forEach(parts::add);
			return parts.finish(fixed);
		}
		if (line.action() == Action.CLOCK) {
			var clock = CLOCK.matcher(text);
			if (clock.matches()) {
				parts.add("现在");
				parts.add("是");
				parts.add(clock.group(1));
				parts.digits(clock.group(2));
				parts.add("点");
				parts.digits(clock.group(3));
				return new Lesson("1.70", RULES.cues.get("1.70"), parts.words);
			}
		}
		for (var slot : SLOTS) {
			if (!text.startsWith(slot.before) || !text.endsWith(slot.after)
					|| text.length() <= slot.before.length() + slot.after.length()) continue;
			String noun = text.substring(slot.before.length(), text.length() - slot.after.length());
			var object = objectWords(noun);
			if (object == null) continue;
			for (var token : slot.frame.tokens) {
				if ("*".equals(token)) {
					for (var item : object) parts.add(item.text, item.rank);
				} else parts.add(token);
			}
			return parts.finish(slot.frame);
		}
		// Never infer a level from a matching verb alone or split an unknown term into easy characters.
		return new Lesson(null, null, List.of());
	}

	private static Rank rank(String word) {
		var term = LearnerNarration.term(word);
		if (term != null && term.track() != null) return new Rank(term.track(), term.level());
		return RULES.words.getOrDefault(word, UNKNOWN);
	}

	private record Unit(String text, Rank rank) {
		Unit(String text) { this(text, HskGuide.rank(text)); }
	}

	// Preserve the complete name (e.g. 金苹果). A classifier belongs to the
	// phrase only when the rest is a known noun, e.g. 一把石镐 or 这头牛.
	private static List<Unit> objectWords(String noun) {
		if (knownNoun(noun)) return List.of(new Unit(noun));
		if (noun.startsWith("一些") && knownNoun(noun.substring(2)))
			return List.of(new Unit("一些"), new Unit(noun.substring(2)));
		var count = COUNT.matcher(noun);
		if (count.matches() && RULES.measures.containsKey(count.group(2)) && knownNoun(count.group(3))) {
			var parts = new ArrayList<Unit>();
			for (String digit : count.group(1).split("")) parts.add(new Unit(digit));
			parts.add(new Unit(count.group(2), RULES.measures.get(count.group(2))));
			parts.add(new Unit(count.group(3)));
			return parts;
		}
		return null;
	}

	private static boolean knownNoun(String text) {
		return LearnerNarration.term(text) != null || RULES.nouns.contains(text);
	}

	private static final class Parts {
		private final Sentence line;
		private final List<Word> words = new ArrayList<>();
		private int offset;

		Parts(Sentence line) { this.line = line; }

		void digits(String text) {
			for (String digit : text.split("")) add(digit);
		}

		void add(String token) { add(token, rank(token)); }

		void add(String token, Rank rank) {
			int end = offset + token.codePointCount(0, token.length());
			// Keep the pronunciation displayed at the time, including neutral syllables.
			words.add(new Word(token, String.join(" ", line.pinyin().subList(offset, end)), rank));
			offset = end;
		}

		Lesson finish(Frame frame) {
			String cue = RULES.cues.get(frame.focus);
			if (frame.marker != null) cue += " · " + frame.marker;
			return new Lesson(frame.focus, cue, words);
		}
	}
}
