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
	private static final int SETTINGS_VERSION = 2;
	private record Saved(Boolean pinyin, Boolean english, List<String> understood, LearningLevel level,
			NarrationPace pace, Integer voiceVolume, int version) {}
	private final Path file;
	private boolean pinyin = true, english = true;
	private LearningLevel level = LearningLevel.BEGINNER;
	private NarrationPace pace = NarrationPace.DEFAULT;
	private int voiceVolume = 100;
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
			// Old saves didn't distinguish untouched defaults from an explicit 12 s choice.
			// Only upgrade the exact former default. Never reinterpret a new explicit 12 s.
			if (saved.version() < SETTINGS_VERSION
					&& pace.equals(NarrationPace.DEFAULT.withGap(LearningLevel.INTERMEDIATE, 12)))
				pace = NarrationPace.DEFAULT;
			pinyin = saved.pinyin();
			english = saved.english();
			if (saved.level() != null) level = saved.level();
			if (saved.voiceVolume() != null) voiceVolume = Math.clamp(saved.voiceVolume(), 0, 100);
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
	public int voiceVolume() { return voiceVolume; }
	public boolean setVoiceVolume(int percent) {
		if (percent < 0 || percent > 100) throw new IllegalArgumentException("Invalid voice volume");
		return percent == voiceVolume || save(pinyin, english, understood, level, pace, percent);
	}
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
		return save(py, en, lines, next, nextPace, voiceVolume);
	}

	private boolean save(boolean py, boolean en, Set<String> lines, LearningLevel next, NarrationPace nextPace,
			int volume) {
		if (unreadable) return false;
		try {
			Files.createDirectories(file.getParent());
			Path temp = Files.createTempFile(file.getParent(), "learning-", ".tmp");
			try {
			Files.writeString(temp, JSON.toJson(new Saved(py, en, List.copyOf(lines), next, nextPace, volume, SETTINGS_VERSION)));
				Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} finally {
				Files.deleteIfExists(temp);
			}
			pinyin = py;
			english = en;
			level = next;
			pace = nextPace;
			voiceVolume = volume;
			understood = Collections.unmodifiableSet(lines);
			return true;
		} catch (IOException e) {
			LoggerFactory.getLogger(LearningSettings.class).warn("Cannot save learning settings at {}", file, e);
			return false;
		}
	}
}
