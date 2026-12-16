package com.plortinus.comprehensibleinput;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Objects;

public final class ActionSession {
	private record Activity(Action action, String object) {}
	private final HashMap<Activity, Integer> lastSeen = new HashMap<>();
	private Activity candidate;
	private final HashSet<Activity> quiet = new HashSet<>();
	private boolean reading;
	private int consecutive;
	private int clock;
	private int quietUntil;

	// Forget only the debounce timers earned during another card. Nothing is replayed here.
	// Held input must still be observed and a restarted action must pass its usual tick threshold.
	public void reading(boolean now) {
		if (reading && !now) {
			quiet.forEach(lastSeen::remove);
			quiet.clear();
		}
		reading = now;
	}

	// A handoff already narrated this occurrence. Keep its debounce when reading ends.
	public void presented(Action action, Vocabulary.Event source) {
		// Core actions such as CHOPPING may carry a BREAK_BLOCK observation solely for the noun.
		String object = source != null && source.action() == action ? source.object() : null;
		quiet.remove(new Activity(action, object));
	}

	// Each action has its own gap so a momentary target change cannot retrigger it.
	public boolean tick(Action action) { return tick(action, null); }

	public boolean tick(Action action, String object) {
		return tick(action, object, false);
	}

	public boolean tick(Action action, String object, boolean historyOnly) {
		clock++;
		Activity activity = action == null ? null : new Activity(action, object);
		consecutive = Objects.equals(activity, candidate) ? consecutive + 1 : 1;
		candidate = activity;
		if (action == null) return false;
		boolean travel = action.travel;
		Integer last = lastSeen.get(activity);
		if (last != null && clock - last <= (travel ? 80 : 15)) {
			lastSeen.put(activity, clock);
			return false;
		}
		if (consecutive < action.ticks || (travel && action != Action.DIVE && !historyOnly && clock < quietUntil)) return false;
		lastSeen.put(activity, clock);
		// Keep the normal movement threshold and debounce. A quiet walk must not
		// delay climbing or create a second occurrence when another card expires.
		if (historyOnly) return true;
		if (reading) quiet.add(activity);
		if (!reading || !travel) quietUntil = clock + 60;
		return true;
	}

	public boolean instant(Vocabulary.Event event) {
		return instant(event, false);
	}

	public boolean instant(Vocabulary.Event event, boolean follow) {
		var activity = new Activity(event.action(), event.object());
		Integer last = lastSeen.get(activity);
		// In follow mode a series of rapid placements should not permanently suppress later placements.
		if (!follow || last == null || clock - last >= 30) lastSeen.put(activity, clock);
		if (last != null && clock - last < 30) return false;
		if (reading) quiet.add(activity);
		quietUntil = clock + 60;
		return true;
	}

	public void reset() {
		candidate = null;
		quiet.clear();
		reading = false;
		consecutive = clock = quietUntil = 0;
		lastSeen.clear();
	}
}
