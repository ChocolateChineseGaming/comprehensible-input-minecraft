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
	private long heldEntry;
	private long surfaceEntry;
	private int clock;
	private int quietUntil;
	private static final int DROP_PAUSE = 3 * 20;
	private long lastDropTick = -DROP_PAUSE;

	// Use a clock that advances both in the world and in inventory. Each confirmed
	// discard extends the same burst, even when the player switches stacks.
	public boolean firstDrop(long playingTick) {
		boolean first = playingTick - lastDropTick >= DROP_PAUSE;
		lastDropTick = playingTick;
		return first;
	}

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
		quiet.remove(source != null && source.action() == action ? activity(source) : new Activity(action, null));
	}

	// A continuous action first noticed under another card can be reconsidered
	// when that card finishes. Only the uninterrupted input owns the log entry.
	public void notedWhileReading(Action action, long id) {
		if (candidate != null && candidate.action == action && quiet.contains(candidate)) heldEntry = id;
	}

	public long heldEntry() { return heldEntry; }

	private static Activity activity(Vocabulary.Event event) {
		// Planting a base and immediately adding a section are different actions.
		return new Activity(event.action(), event.placement() == null ? event.object() : event.key());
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
		if (consecutive == 1) {
			// A swimmer can bob clear of the surface for 4–5 ticks. Keep only the
			// pending log ID across that gap. Do not speak while dry or shorten
			// the normal threshold when swimming is detected again.
			long resume = action == Action.SWIM ? surfaceEntry : 0;
			surfaceEntry = action == null && candidate != null && candidate.action == Action.SWIM ? heldEntry : 0;
			heldEntry = resume;
		} else if (action == null && consecutive > 6) surfaceEntry = 0;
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
		var activity = activity(event);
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
		heldEntry = surfaceEntry = 0;
		quiet.clear();
		reading = false;
		consecutive = clock = quietUntil = 0;
		lastDropTick = -DROP_PAUSE;
		lastSeen.clear();
	}
}
