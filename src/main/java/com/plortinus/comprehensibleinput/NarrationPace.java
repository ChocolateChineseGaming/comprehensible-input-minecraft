package com.plortinus.comprehensibleinput;

import java.util.List;
import java.util.Objects;

/** Reading time excludes the fade. Each learning level has its own prompt interval. */
public record NarrationPace(Mode mode, int gapSeconds, int readingSeconds, Integer beginnerGapSeconds) {
	public enum Mode { IMMERSIVE, PRACTICE, ON_DEMAND }
	public static final List<Integer> GAPS = List.of(8, 12, 20);
	public static final List<Integer> LEARNER_GAPS = List.of(0, 8, 12, 20);
	public static final List<Integer> DURATIONS = List.of(0, 4, 5, 7, 10);
	public static final NarrationPace DEFAULT = new NarrationPace(Mode.IMMERSIVE, 0, 0, 0);
	public static final NarrationPace PRACTICE = DEFAULT.withMode(Mode.PRACTICE);

	public NarrationPace {
		Objects.requireNonNull(mode);
		// Old profiles only stored the shared timer. Keep custom 8/20 s choices and the intermediate timer.
		if (beginnerGapSeconds == null) beginnerGapSeconds = gapSeconds == 12 ? 0 : gapSeconds;
		if (!LEARNER_GAPS.contains(gapSeconds) || !DURATIONS.contains(readingSeconds) || !LEARNER_GAPS.contains(beginnerGapSeconds))
			throw new IllegalArgumentException("Invalid narration timing");
	}

	public NarrationPace withMode(Mode next) { return new NarrationPace(next, gapSeconds, readingSeconds, beginnerGapSeconds); }
	public NarrationPace withReading(int seconds) { return new NarrationPace(mode, gapSeconds, seconds, beginnerGapSeconds); }
	public NarrationPace withGap(LearningLevel level, int seconds) {
		return level == LearningLevel.BEGINNER ? new NarrationPace(mode, gapSeconds, readingSeconds, seconds)
				: new NarrationPace(mode, seconds, readingSeconds, beginnerGapSeconds);
	}

	public int gapFor(LearningLevel level) {
		return level == LearningLevel.BEGINNER ? beginnerGapSeconds : gapSeconds;
	}

	public boolean followsActions(LearningLevel level) {
		return level != LearningLevel.ORIGINAL && mode == Mode.IMMERSIVE && gapFor(level) == 0;
	}

	// Everyday movement stays available in History. Swimming, climbing and riding
	// are distinct travel activities, and Practice still teaches all four basics.
	public boolean quietMovement(LearningLevel level, Action action) {
		return level == LearningLevel.BEGINNER && mode == Mode.IMMERSIVE && action != null
				&& switch (action) {
					case WALK, SPRINT, CROUCH, JUMP -> true;
					default -> false;
				};
	}

	// Choosing a specific reading duration is an explicit request to protect that time.
	public boolean adaptsToActions(LearningLevel level) {
		return followsActions(level) && readingSeconds == 0;
	}

	public int readingTicks(LearningLevel level) {
		return readingSeconds == 0 || level == LearningLevel.ORIGINAL ? level.readingTicks : readingSeconds * 20;
	}
}
