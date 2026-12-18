package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import static com.plortinus.comprehensibleinput.Action.*;

// One observation. A missing reading is never treated as clear weather or full health.
public record Environment(int minute, Action weather, Action health, Action food) {
	public static int minuteOfDay(long ticks) {
		return (Math.floorMod(ticks, 24000) * 60 / 1000 + 360) % 1440;
	}

	public Action period() {
		if (minute < 0 || minute >= 1440) return null;
		int hour = minute / 60;
		if (hour < 5) return TIME_EARLY;
		if (hour < 9) return TIME_MORNING;
		if (hour < 12) return TIME_FORENOON;
		if (hour == 12) return TIME_NOON;
		if (hour < 18) return TIME_AFTERNOON;
		if (hour == 18) return TIME_EVENING;
		return TIME_NIGHT;
	}

	public static Action health(float current, float max) {
		if (current <= 0 || max <= 0) return null;
		return current >= max ? HEALTH_FULL : current <= max * 0.3f ? HEALTH_LOW : HEALTH_PARTIAL;
	}

	public static Action food(int level) {
		if (level < 0) return null;
		if (level == 0) return FOOD_EMPTY;
		return level >= 20 ? FOOD_FULL : level <= 6 ? FOOD_LOW : FOOD_PARTIAL;
	}

	// Legacy card format for saved data and compatibility tests. Live queries use period().
	public String clockText() {
		return String.format(Locale.ROOT, "%02d:%02d", minute / 60, minute % 60);
	}

	// The spoken period disambiguates the hour. Use 二 for minutes and 两 for two o’clock.
	public Sentence clock() {
		if (minute < 0 || minute >= 1440) throw new IllegalStateException("Clock unavailable");
		int hour = minute / 60, minutes = minute % 60;
		var py = new ArrayList<>(List.of("Xiàn", "zài", "shì"));
		String periodName = switch (period()) {
			case TIME_EARLY -> { py.addAll(List.of("líng", "chén")); yield "凌晨"; }
			case TIME_MORNING -> { py.addAll(List.of("zǎo", "shang")); yield "早上"; }
			case TIME_FORENOON -> { py.addAll(List.of("shàng", "wǔ")); yield "上午"; }
			case TIME_NOON -> { py.addAll(List.of("zhōng", "wǔ")); yield "中午"; }
			case TIME_AFTERNOON -> { py.addAll(List.of("xià", "wǔ")); yield "下午"; }
			case TIME_EVENING -> { py.addAll(List.of("bàng", "wǎn")); yield "傍晚"; }
			case TIME_NIGHT -> { py.addAll(List.of("wǎn", "shang")); yield "晚上"; }
			default -> throw new IllegalStateException("Unknown time period");
		};
		String zh = "现在是" + periodName + Vocabulary.number(hour > 12 ? hour - 12 : hour, py, true) + "点";
		py.add("diǎn");
		if (minutes == 0) {
			zh += "整";
			py.add("zhěng");
		} else {
			if (minutes < 10) {
				zh += "零";
				py.add("líng");
			}
			zh += Vocabulary.number(minutes, py, false) + "分";
			py.add("fēn");
		}
		return new Sentence("clock_" + minute, zh + "。", py, "It's " + clockText() + ".", CLOCK);
	}

	// Sample once per second. Require two matching observations, and recheck before speaking.
	public static final class Tracker {
		private Environment baseline;
		private Environment previous;
		private int cooldown;

		public void reset() {
			baseline = previous = null;
			cooldown = 0;
		}

		public Action observe(Environment now, boolean available) {
			if (baseline == null) {
				baseline = previous = now;
				return null;
			}
			Action change = null;
			if (cooldown > 0) cooldown--;
			if (available && cooldown == 0) {
				if (changed(baseline.health, previous.health, now.health) && now.health != HEALTH_PARTIAL) change = now.health;
				else if (changed(baseline.food, previous.food, now.food) && now.food != FOOD_PARTIAL) change = now.food;
				else if (changed(baseline.weather, previous.weather, now.weather)) change = now.weather;
				else if (changed(baseline.period(), previous.period(), now.period())) change = now.period();
			}
			if (change != null) cooldown = 10;
			baseline = new Environment(change == now.period() || baseline.period() == null || now.period() == null
					? now.minute : baseline.minute,
					update(baseline.weather, now.weather, change),
					update(baseline.health, now.health, change),
					update(baseline.food, now.food, change));
			previous = now;
			return change;
		}

		private static Action update(Action before, Action current, Action spoken) {
			if (before == null || current == null || current == spoken || current == HEALTH_PARTIAL || current == FOOD_PARTIAL) return current;
			return before;
		}

		private static boolean changed(Action before, Action last, Action current) {
			return before != null && current != null && before != current && current == last;
		}
	}
}
