package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.Objects;

/** Observe the selected slot, never the number of items or the durability of a tool. */
public final class HotbarSelection {
	// Six observations span five tick intervals (about a quarter of a second).
	private static final int STABLE = 6;
	private static final int LIMIT = 50;
	public record Selection(Event item, boolean quiet) {}

	private int slot = -1;
	private Event seen, settled;
	private int age;
	private boolean suppressed;

	public void reset() {
		slot = -1;
		seen = settled = null;
		age = 0;
		suppressed = false;
	}

	public Selection tick(int nextSlot, Event item, boolean busy, boolean waitForSpeech) {
		// Joining a world or replacing a stack in place is not a selection.
		if (slot == -1 || (slot == nextSlot && !Objects.equals(seen, item))) settled = item;
		if (slot != nextSlot) {
			age = 0;
			suppressed = false;
		}
		slot = nextSlot;
		seen = item;
		// A quick excursion and return to the same item should be silent.
		if (Objects.equals(settled, item)) return null;
		suppressed |= busy;
		if (++age < STABLE || (item != null && !suppressed && waitForSpeech && age < LIMIT)) return null;
		settled = item;
		return item == null ? null : new Selection(item, suppressed || waitForSpeech);
	}
}
