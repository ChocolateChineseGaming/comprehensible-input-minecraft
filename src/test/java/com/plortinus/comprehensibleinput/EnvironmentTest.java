package com.plortinus.comprehensibleinput;

import java.util.HashSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.plortinus.comprehensibleinput.Action.*;

class EnvironmentTest {
	private Environment reading(int minute) {
		return new Environment(minute, WEATHER_DRY, HEALTH_FULL, FOOD_FULL);
	}

	@Test void overworldClockWrapsAtMidnight() {
		assertEquals(360, Environment.minuteOfDay(0));
		assertEquals(720, Environment.minuteOfDay(6000));
		assertEquals(0, Environment.minuteOfDay(18000));
		assertEquals(359, Environment.minuteOfDay(-1));
		assertEquals(359, Environment.minuteOfDay(23999));
		assertEquals(360, Environment.minuteOfDay(24000));
		assertEquals("现在是凌晨零点整。", reading(0).clock().chinese());
		assertEquals("现在是凌晨两点零二分。", reading(122).clock().chinese());
		assertEquals("现在是下午两点零五分。", reading(845).clock().chinese());
		assertEquals("现在是晚上十一点五十九分。", reading(1439).clock().chinese());
		assertThrows(IllegalStateException.class, () -> reading(-1).clock());
	}

	@Test void periodsChangeAtEachTeachingBoundaryAndNeverInventATime() {
		int[] boundaries = {0, 300, 540, 720, 780, 1080, 1140, 1440};
		Action[] parts = {TIME_EARLY, TIME_MORNING, TIME_FORENOON, TIME_NOON,
				TIME_AFTERNOON, TIME_EVENING, TIME_NIGHT};
		assertNull(reading(-1).period());
		assertNull(reading(1440).period());
		for (int i = 0; i < parts.length; i++) {
			assertEquals(parts[i], reading(boundaries[i]).period());
			assertEquals(parts[i], reading(boundaries[i + 1] - 1).period());
		}
	}

	@Test void legacyClockCardsHaveAlignedPinyinAndDistinctKeys() {
		var keys = new HashSet<String>();
		for (int i = 0; i < 1440; i++) {
			var clock = reading(i).clock();
			assertEquals(clock.characters().size(), clock.pinyin().size());
			assertTrue(keys.add(clock.id()));
			assertTrue(clock.english().contains(reading(i).clockText()));
			assertTrue(reading(i).period().environment());
		}
	}

	@Test void healthUsesCurrentMaximumAndFoodUsesItsOwnScale() {
		assertNull(Environment.health(0, 20));
		assertEquals(HEALTH_LOW, Environment.health(12, 40));
		assertEquals(HEALTH_PARTIAL, Environment.health(12, 20));
		assertEquals(HEALTH_FULL, Environment.health(20, 20));
		assertEquals(FOOD_EMPTY, Environment.food(0));
		assertEquals(FOOD_LOW, Environment.food(6));
		assertEquals(FOOD_PARTIAL, Environment.food(7));
		assertEquals(FOOD_FULL, Environment.food(20));
	}

	@Test void suppressesInitialAndStaleReports() {
		var tracker = new Environment.Tracker();
		var rain = new Environment(600, WEATHER_RAIN, HEALTH_FULL, FOOD_FULL);
		assertNull(tracker.observe(reading(600), true));
		assertNull(tracker.observe(rain, true));
		assertNull(tracker.observe(rain, false));
		assertNull(tracker.observe(reading(600), true));
		assertNull(tracker.observe(reading(600), true));
		assertNull(tracker.observe(rain, true));
		assertEquals(WEATHER_RAIN, tracker.observe(rain, true));
		for (int i = 0; i < 20; i++) assertNull(tracker.observe(rain, true));
		tracker.reset();
		assertNull(tracker.observe(new Environment(-1, null, null, null), true));
		assertNull(tracker.observe(reading(700), true));
		assertNull(tracker.observe(reading(700), true));
	}

	@Test void stableChangesRespectPriorityAndCooldown() {
		var tracker = new Environment.Tracker();
		tracker.observe(reading(600), true);
		var changed = new Environment(780, WEATHER_SNOW, HEALTH_LOW, FOOD_EMPTY);
		assertNull(tracker.observe(changed, true));
		assertEquals(HEALTH_LOW, tracker.observe(changed, true));
		for (Action expected : new Action[]{FOOD_EMPTY, WEATHER_SNOW, TIME_AFTERNOON}) {
			for (int i = 1; i < 10; i++) assertNull(tracker.observe(changed, true));
			assertEquals(expected, tracker.observe(changed, true));
		}
	}
}
