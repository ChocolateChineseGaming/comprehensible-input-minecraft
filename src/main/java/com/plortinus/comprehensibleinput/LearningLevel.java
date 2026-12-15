package com.plortinus.comprehensibleinput;

/** Automatic narration only. Inventory counts and explicit lookups stay precise. */
public enum LearningLevel {
	BEGINNER(6, 100, 200, 15),
	INTERMEDIATE(9, 80, 140, 50),
	ORIGINAL(Integer.MAX_VALUE, 40, 0, SystemVoices.NORMAL_RATE);

	public final int syllables;
	public final int readingTicks;
	public final int repeatTicks;
	// macOS say parameters, calibrated on short Mandarin lines. These are not syllables per minute.
	public final int speechRate;

	LearningLevel(int syllables, int readingTicks, int repeatTicks, int speechRate) {
		this.syllables = syllables;
		this.readingTicks = readingTicks;
		this.repeatTicks = repeatTicks;
		this.speechRate = speechRate;
	}
}
