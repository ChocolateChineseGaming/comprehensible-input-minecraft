package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

import static com.plortinus.comprehensibleinput.NarrationPace.Mode.*;

/** Decides which observed actions may take over the current card. */
public final class NarrationScheduler {
	public enum Decision { SHOW, REPLACE, HISTORY, SKIP }
	private static final int FIRST_SECOND = 20;
	// Budget from voice onset. The slow Yun readings for a golden apple and
	// an enchanted golden apple finish at 38 and 50 ticks respectively.
	private static final int SHORT_READING = 50;
	private static final int FINAL_WORD = 10;
	private static final int CONFIRM_HELD = 4;
	private static final int MINUTE = 60 * 20;
	private static final int ACTIVITY_GAP = 45 * 20;
	private static final int MAX_PER_MINUTE = 4;
	private static final int REPEAT_GAP = 20 * 20;
	private final ArrayDeque<Long> starts = new ArrayDeque<>();
	private enum Delivery { NORMAL, MISSED, RETRY }
	private record Prompt(long tick, Delivery delivery) {}
	private final Map<String, Prompt> lastSpoken = new HashMap<>();
	private final Map<String, Long> activities = new HashMap<>();

	public void reset() {
		starts.clear();
		lastSpoken.clear();
		activities.clear();
	}

	public void forget(String chinese) {
		lastSpoken.remove(chinese);
	}

	public Decision decide(long tick, LearningLevel level, NarrationPace pace, Sentence line, Event source,
			boolean manualReading, boolean reading, boolean enteringCombat) {
		// SKIP records a quiet occurrence without changing the card, Y replay or any timer.
		if (pace.quietMovement(level, line.action())) return Decision.SKIP;
		// A deliberate slot change has its own settling time. It does not use a
		// gameplay prompt or prevent the next action from being described.
		if (line.action() == Action.HOTBAR) {
			if (level == LearningLevel.ORIGINAL || manualReading) return Decision.SKIP;
			if (pace.mode() == ON_DEMAND) return Decision.HISTORY;
			return reading && pace.readingSeconds() != 0 ? Decision.SKIP : Decision.SHOW;
		}
		if (level == LearningLevel.ORIGINAL) return manualReading ? Decision.HISTORY : Decision.SHOW;
		if (pace.mode() == ON_DEMAND) return Decision.HISTORY;
		if (pace.followsActions(level)) return follow(tick, line, manualReading, reading, pace.adaptsToActions(level));

		boolean immersive = pace.mode() == IMMERSIVE;
		String activity = immersive ? activity(line.action(), source) : null;
		boolean continuing = false;
		if (immersive) {
			// Only extend a run that already earned a prompt. A quiet first event can't mute a later one.
			Long last = activities.get(activity);
			continuing = last != null && tick - last < ACTIVITY_GAP;
			if (continuing) activities.put(activity, tick);
		}
		var last = lastSpoken.get(line.chinese());
		if (last != null && tick - last.tick() < level.repeatTicks) return Decision.SKIP;
		if (manualReading || (reading && (immersive || !enteringCombat))) return Decision.HISTORY;
		if (immersive) {
			// Food use can be cancelled. FINISH_EATING is a separate, observed result.
			if (continuing || eating(line.action())) return Decision.HISTORY;
			while (!starts.isEmpty() && tick - starts.getFirst() >= MINUTE) starts.removeFirst();
			if (starts.size() >= MAX_PER_MINUTE || !starts.isEmpty() && tick - starts.getLast() < pace.gapFor(level) * 20)
				return Decision.HISTORY;
			starts.addLast(tick);
			activities.put(activity, tick);
		}
		lastSpoken.put(line.chinese(), new Prompt(tick, Delivery.NORMAL));
		return Decision.SHOW;
	}

	// A change of words can be useful even when the game reports the same event type twice.
	// Only a shown sentence starts its timer. Walking past more drops cannot extend it.
	private Decision follow(long tick, Sentence line, boolean manual, boolean reading, boolean adaptive) {
		var level = LearningLevel.BEGINNER;
		var last = lastSpoken.get(line.chinese());
		if (last != null && tick - last.tick() < level.repeatTicks) return Decision.SKIP;
		if (manual || eating(line.action())) return Decision.HISTORY;
		int repeat = line.action().travel ? ACTIVITY_GAP : REPEAT_GAP;
		boolean early = last != null && tick - last.tick() < repeat;
		// A fresh observation can recover a missed line once, and only in a free slot.
		if (early && (!adaptive || reading || last.delivery() != Delivery.MISSED)) return Decision.HISTORY;
		if (reading) return adaptive && direct(line.action()) ? Decision.REPLACE : Decision.HISTORY;
		lastSpoken.put(line.chinese(), new Prompt(tick, early ? Delivery.RETRY : Delivery.NORMAL));
		return Decision.SHOW;
	}

	public void missed(long shownTick, Sentence line) {
		if (!direct(line.action())) return;
		var last = lastSpoken.get(line.chinese());
		if (last != null && last.tick() == shownTick && last.delivery() == Delivery.NORMAL)
			lastSpoken.put(line.chinese(), new Prompt(shownTick, Delivery.MISSED));
	}

	public static boolean direct(Action action) {
		return action != null && !action.travel && !action.environment() && switch (action) {
			case PICKUP, CLOCK, LOOK, HOLD, HAVE, HOTBAR -> false;
			default -> true;
		};
	}

	// Protect the beginning of a sentence during a burst. Sustained actions must still
	// match the observed target after four more ticks. Instant outcomes need no retest.
	public static int switchDelay(int readingAge, boolean held) {
		return Math.max(FIRST_SECOND - readingAge, held ? CONFIRM_HELD : 0);
	}

	// Called once per playing sound after the opening guard and held-action check.
	// Give short lines room to finish. On an unusually long reading, only wait
	// if the new action arrived near the end. Never wait through trailing silence.
	public static int finishAt(int readingAge, int speechTicks) {
		int deadline = Math.max(SHORT_READING, readingAge + FINAL_WORD);
		if (speechTicks <= readingAge || speechTicks > deadline) return readingAge;
		return Math.min(speechTicks + 1, deadline);
	}

	public void replaced(long tick, Sentence line) {
		lastSpoken.put(line.chinese(), new Prompt(tick, Delivery.NORMAL));
	}

	private static boolean eating(Action action) {
		return action == Action.EAT || action.key().startsWith("eat_");
	}

	// Shared groups limit frequency only. The original observation always supplies the sentence.
	private static String activity(Action action, Event source) {
		if (eating(action) || action == Action.FINISH_EATING) return "food";
		if (action == Action.DRINK || action.key().startsWith("drink_")) return "drink";
		if (action == Action.PICKAXE_MINING || action.key().startsWith("mine_")) return "mining";
		if (action == Action.SHOVELING || action.key().startsWith("dig_")) return "digging";
		return switch (action) {
			case CHOPPING -> "wood";
			case SHEAR_SHEEP -> "wool";
			case PICKUP -> {
				if (source != null && source.object().endsWith("_log")) yield "wood";
				if (source != null && source.object().endsWith("_wool")) yield "wool";
				yield "pickup";
			}
			case WEAR_HEAD, WEAR_ARMOR -> "wear";
			case GUARD, SHIELD_BLOCK -> "shield";
			case DRAW_BOW, SHOOT_BOW, LOAD_CROSSBOW, SHOOT_CROSSBOW -> "ranged";
			case ATTACK -> source == null ? "attack" : "attack_" + source.object();
			case OPEN_DOOR, CLOSE_DOOR -> "door";
			default -> action.key();
		};
	}
}
