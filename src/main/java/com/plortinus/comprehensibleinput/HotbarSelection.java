package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.Objects;

/** Observe the selected slot, never the number of items or the durability of a tool. */
public final class HotbarSelection {
	// Log a settled choice after 250 ms. Give players 750 ms to use the item
	// before starting a standalone noun that the action would cut in half.
	private static final int STABLE = 6;
	private static final int READ_NAME = 16;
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

	public Selection tick(int nextSlot, Event item, boolean busy, boolean waitForSpeech, boolean automatic) {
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
		int settle = automatic && !suppressed && item != null ? READ_NAME : STABLE;
		if (++age < settle || (item != null && !suppressed && waitForSpeech && age < LIMIT)) return null;
		settled = item;
		return item == null ? null : new Selection(item, suppressed || waitForSpeech);
	}
}
