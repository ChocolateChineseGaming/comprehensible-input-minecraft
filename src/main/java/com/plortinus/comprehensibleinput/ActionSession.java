package com.plortinus.comprehensibleinput;

import java.util.HashMap;
import java.util.Objects;

public final class ActionSession {
	private record Activity(Action action, String object) {}
	private final HashMap<Activity, Integer> lastSeen = new HashMap<>();
	private Activity candidate;
	private int consecutive;
	private int clock;
	private int quietUntil;

	// Each action has its own gap so a momentary target change cannot retrigger it.
	public boolean tick(Action action) { return tick(action, null); }

	public boolean tick(Action action, String object) {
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
		if (consecutive < action.ticks || (travel && clock < quietUntil)) return false;
		lastSeen.put(activity, clock);
		quietUntil = clock + 60;
		return true;
	}

	public boolean instant(Vocabulary.Event event) {
		Integer last = lastSeen.put(new Activity(event.action(), event.object()), clock);
		if (last != null && clock - last < 30) return false;
		quietUntil = clock + 60;
		return true;
	}

	public void reset() {
		candidate = null;
		consecutive = clock = quietUntil = 0;
		lastSeen.clear();
	}
}
