package com.plortinus.comprehensibleinput;

import com.google.gson.Gson;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.slf4j.LoggerFactory;

/** Local preferences shared by worlds. Only explicit learner choices write to disk. */
public final class LearningSettings {
	private static final Gson JSON = new Gson();
	private record Saved(Boolean pinyin, Boolean english, List<String> understood, LearningLevel level, NarrationPace pace) {}
	private final Path file;
	private boolean pinyin = true, english = true;
	private LearningLevel level = LearningLevel.BEGINNER;
	private NarrationPace pace = NarrationPace.DEFAULT;
	private Set<String> understood = Set.of();
	private boolean unreadable;

	public LearningSettings(Path file) {
		this.file = file;
		if (Files.notExists(file)) return;
		try {
			var saved = JSON.fromJson(Files.readString(file), Saved.class);
			Objects.requireNonNull(saved.pinyin());
			Objects.requireNonNull(saved.english());
			var lines = new LinkedHashSet<>(saved.understood());
			if (lines.stream().anyMatch(s -> s == null || s.isBlank())) throw new IllegalArgumentException();
			// A profile saved before pacing was introduced keeps its familiar frequency.
			pace = saved.pace() == null ? NarrationPace.PRACTICE : saved.pace();
			pinyin = saved.pinyin();
			english = saved.english();
			if (saved.level() != null) level = saved.level();
			understood = Collections.unmodifiableSet(lines);
		} catch (IOException | RuntimeException e) {
			unreadable = true;
			LoggerFactory.getLogger(LearningSettings.class).warn("Cannot read learning settings at {}", file, e);
		}
	}

	public boolean pinyin() { return pinyin; }
	public boolean english() { return english; }
	public LearningLevel level() { return level; }
	public NarrationPace pace() { return pace; }
	public boolean select(LearningLevel next) {
		return level == next || save(pinyin, english, understood, Objects.requireNonNull(next), pace);
	}
	public boolean setPace(NarrationPace next) {
		return pace.equals(next) || save(pinyin, english, understood, level, Objects.requireNonNull(next));
	}
	public boolean unreadable() { return unreadable; }

	// The same spoken sentence can come from several object IDs or different voices.
	public boolean understood(Sentence line) { return understood.contains(line.chinese()); }
	public List<String> sentences() { return List.copyOf(understood).reversed(); }

	public boolean togglePinyin() { return save(!pinyin, english, understood); }
	public boolean toggleEnglish() { return save(pinyin, !english, understood); }

	public boolean mark(Sentence line) {
		var next = new LinkedHashSet<>(understood);
		return !next.add(line.chinese()) || save(pinyin, english, next);
	}

	public boolean restore(String chinese) {
		var next = new LinkedHashSet<>(understood);
		return !next.remove(chinese) || save(pinyin, english, next);
	}

	private boolean save(boolean py, boolean en, Set<String> lines) {
		return save(py, en, lines, level, pace);
	}

	private boolean save(boolean py, boolean en, Set<String> lines, LearningLevel next, NarrationPace nextPace) {
		if (unreadable) return false;
		try {
			Files.createDirectories(file.getParent());
			Path temp = Files.createTempFile(file.getParent(), "learning-", ".tmp");
			try {
				Files.writeString(temp, JSON.toJson(new Saved(py, en, List.copyOf(lines), next, nextPace)));
				Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} finally {
				Files.deleteIfExists(temp);
			}
			pinyin = py;
			english = en;
			level = next;
			pace = nextPace;
			understood = Collections.unmodifiableSet(lines);
			return true;
		} catch (IOException e) {
			LoggerFactory.getLogger(LearningSettings.class).warn("Cannot save learning settings at {}", file, e);
			return false;
		}
	}
}
