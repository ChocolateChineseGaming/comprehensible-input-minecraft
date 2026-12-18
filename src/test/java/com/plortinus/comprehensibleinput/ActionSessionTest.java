package com.plortinus.comprehensibleinput;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActionSessionTest {
	private final ActionSession session = new ActionSession();

	@Test void dropsUseASlidingPauseIndependentOfTheHeldActionClock() {
		assertTrue(session.firstDrop(0));
		// World and inventory share one clock. Even a long burst outlasts
		// the ordinary repeat timer without queuing a second prompt.
		for (int tick = 0; tick <= 900; tick += 30) {
			session.reading(tick % 60 == 0);
			assertFalse(session.firstDrop(tick));
		}
		assertFalse(session.firstDrop(959));
		assertTrue(session.firstDrop(1019));
		session.reset();
		assertTrue(session.firstDrop(1020));
	}

	private void expectSilence(boolean chopping, int ticks) {
		for (int tick = 0; tick < ticks; tick++) {
			assertFalse(session.tick(chopping ? Action.CHOPPING : null), "Unexpected caption at tick " + tick);
		}
	}

	private void startChopping() {
		assertFalse(session.tick(Action.CHOPPING));
		assertTrue(session.tick(Action.CHOPPING));
	}

	@Test
	void briefTapsNeverProduceALateCaption() {
		expectSilence(false, 20);
		assertFalse(session.tick(Action.CHOPPING));
		expectSilence(false, 1);
		assertFalse(session.tick(Action.CHOPPING));
		expectSilence(false, 40);
	}

	@Test
	void continuousChoppingAndShortGapsProduceOnlyOneCaption() {
		startChopping();
		expectSilence(true, 200);
		expectSilence(false, 6);
		expectSilence(true, 20);
		expectSilence(false, 14);
		expectSilence(true, 40);
	}

	@Test
	void sustainedPauseAllowsAnotherCaption() {
		startChopping();
		expectSilence(false, 15);
		startChopping();
	}

	@Test
	void resetClearsBothPendingAndActiveChops() {
		assertFalse(session.tick(Action.CHOPPING));
		session.reset();
		startChopping();
		session.reset();
		startChopping();
	}

	@Test
	void switchingObjectsRequiresTwoTicksOnTheNewObject() {
		startChopping();
		assertFalse(session.tick(Action.MINE_STONE));
		assertFalse(session.tick(Action.MINE_IRON));
		assertTrue(session.tick(Action.MINE_IRON));
		assertFalse(session.tick(Action.CHOPPING));
		assertFalse(session.tick(Action.CHOPPING));
	}

	@Test
	void travelDoesNotInterruptAnObjectCaption() {
		startChopping();
		for (int i = 0; i < 59; i++) assertFalse(session.tick(Action.SPRINT));
		assertTrue(session.tick(Action.SPRINT));
		for (int i = 0; i < 80; i++) assertFalse(session.tick(Action.SPRINT));
		assertFalse(session.tick(Action.EAT_APPLE));
		assertTrue(session.tick(Action.EAT_APPLE));
	}

	@Test
	void quietMovementKeepsItsOwnThresholdWithoutReservingTimeForSpeech() {
		session.reading(true);
		for (int i = 0; i < 29; i++) assertFalse(session.tick(Action.WALK, null, true));
		assertTrue(session.tick(Action.WALK, null, true));
		session.reading(false);
		for (int i = 0; i < 120; i++) assertFalse(session.tick(Action.WALK, null, true));
		assertTrue(session.tick(Action.JUMP, null, true));
		for (int i = 0; i < 4; i++) assertFalse(session.tick(Action.CLIMB_LADDER));
		assertTrue(session.tick(Action.CLIMB_LADDER));
	}

	@Test
	void quietMovementDuringAPromptDoesNotImmediatelyRepeatItself() {
		startChopping();
		session.reading(true);
		assertTrue(session.tick(Action.JUMP, null, true));
		assertTrue(session.instant(new Vocabulary.Event(Action.PICKUP, "item/minecraft:stick", 1), true));
		session.reading(false);
		assertFalse(session.tick(Action.JUMP, null, true));
		assertTrue(session.instant(new Vocabulary.Event(Action.PICKUP, "item/minecraft:stick", 1), true));
	}

	@Test
	void aContinuousSwimKeepsItsLogEntryWhenThePreviousSentenceEnds() {
		session.reading(true);
		for (int i = 1; i < Action.SWIM.ticks; i++) assertFalse(session.tick(Action.SWIM));
		assertTrue(session.tick(Action.SWIM));
		session.notedWhileReading(Action.SWIM, 48);
		session.reading(false);
		assertTrue(session.tick(Action.SWIM));
		assertEquals(48, session.heldEntry());
		assertFalse(session.tick(Action.SWIM));
		session.tick(null);
		assertEquals(0, session.heldEntry());
	}

	@Test
	void aSwimmerBobbingAtTheSurfaceReusesOnlyThePendingLogEntry() {
		session.reading(true);
		for (int tick = 1; tick < Action.SWIM.ticks; tick++) assertFalse(session.tick(Action.SWIM));
		assertTrue(session.tick(Action.SWIM));
		session.notedWhileReading(Action.SWIM, 72);
		for (int gap : new int[]{4, 5, 4}) {
			for (int tick = 0; tick < gap; tick++) {
				assertFalse(session.tick(null));
				assertEquals(0, session.heldEntry());
			}
			for (int tick = 0; tick < 7; tick++) assertFalse(session.tick(Action.SWIM));
		}
		session.reading(false);
		for (int tick = 8; tick < Action.SWIM.ticks; tick++) assertFalse(session.tick(Action.SWIM));
		assertTrue(session.tick(Action.SWIM));
		assertEquals(72, session.heldEntry());
	}

	@Test
	void stoppingDivingOrLeavingTheWorldEndsThePendingSwim() {
		for (int trial = 0; trial < 3; trial++) {
			session.reset();
			session.reading(true);
			for (int tick = 0; tick < Action.SWIM.ticks; tick++) session.tick(Action.SWIM);
			session.notedWhileReading(Action.SWIM, 52);
			assertEquals(52, session.heldEntry());
			session.tick(null);
			if (trial == 0) for (int i = 0; i < 6; i++) session.tick(null);
			else if (trial == 1) session.tick(Action.DIVE);
			else session.reset();
			session.reading(false);
			assertFalse(session.tick(Action.SWIM));
			assertEquals(0, session.heldEntry());
		}
	}

	@Test
	void targetChangeAndRestartNeverReuseAQuietOccurrence() {
		session.reading(true);
		assertFalse(session.tick(Action.BREAK_BLOCK, "oak_log"));
		assertTrue(session.tick(Action.BREAK_BLOCK, "oak_log"));
		session.notedWhileReading(Action.BREAK_BLOCK, 41);
		assertEquals(41, session.heldEntry());
		assertFalse(session.tick(Action.BREAK_BLOCK, "stone"));
		assertEquals(0, session.heldEntry());
		assertTrue(session.tick(Action.BREAK_BLOCK, "stone"));
		session.notedWhileReading(Action.BREAK_BLOCK, 42);
		assertEquals(42, session.heldEntry());
		session.reset();
		assertEquals(0, session.heldEntry());
	}

	@Test
	void onlyAStillObservedTargetCanSpeakAsReadingEnds() {
		session.reading(true);
		assertFalse(session.tick(Action.BREAK_BLOCK, "oak_log"));
		assertTrue(session.tick(Action.BREAK_BLOCK, "oak_log"));
		for (int i = 0; i < 20; i++) assertFalse(session.tick(Action.BREAK_BLOCK, "oak_log"));
		session.reading(false);
		assertTrue(session.tick(Action.BREAK_BLOCK, "oak_log"));
		assertFalse(session.tick(Action.BREAK_BLOCK, "oak_log"));
		session.reading(true);
		assertFalse(session.tick(Action.BREAK_BLOCK, "stone"));
		assertTrue(session.tick(Action.BREAK_BLOCK, "stone"));
		assertFalse(session.tick(null));
		session.reading(false);
		assertFalse(session.tick(null));
		assertFalse(session.tick(Action.BREAK_BLOCK, "stone"));
		assertTrue(session.tick(Action.BREAK_BLOCK, "stone"));
		session.reading(true);
		assertFalse(session.tick(Action.BREAK_BLOCK, "chest"));
		assertTrue(session.tick(Action.BREAK_BLOCK, "chest"));
		session.reading(false);
		assertFalse(session.tick(Action.BREAK_BLOCK, "barrel"));
		assertTrue(session.tick(Action.BREAK_BLOCK, "barrel"));
	}

	@Test
	void aHeldActionThatTookOverDoesNotCreateAnotherOccurrenceAtTheEndOfReading() {
		session.reading(true);
		startChopping();
		session.presented(Action.CHOPPING, new Vocabulary.Event(Action.BREAK_BLOCK, "block/minecraft:oak_log", 1));
		expectSilence(true, 100);
		session.reading(false);
		expectSilence(true, 20);
		session.reading(true);
		String key = "block/minecraft:glass";
		assertFalse(session.tick(Action.BREAK_BLOCK, key));
		assertTrue(session.tick(Action.BREAK_BLOCK, key));
		session.presented(Action.BREAK_BLOCK, new Vocabulary.Event(Action.BREAK_BLOCK, key, 1));
		session.reading(false);
		assertFalse(session.tick(Action.BREAK_BLOCK, key));
	}

	@Test
	void aQuietBurstCannotMuteARealEventJustAfterReading() {
		var event = new Vocabulary.Event(Action.PICKUP, "item/minecraft:wheat_seeds", 1);
		session.reading(true);
		assertTrue(session.instant(event, true));
		session.tick(null);
		assertFalse(session.instant(event, true));
		session.reading(false);
		assertTrue(session.instant(event, true));
		assertFalse(session.instant(event, true));
	}

	@Test
	void rapidInstantActionsCanBeRecognizedAgainWithoutAStop() {
		var block = new Vocabulary.Event(Action.PLACE, "block/minecraft:dirt", 1);
		assertTrue(session.instant(block, true));
		for (int i = 1; i < 30; i++) {
			session.tick(null);
			assertFalse(session.instant(block, true));
		}
		session.tick(null);
		assertTrue(session.instant(block, true));
	}

	@Test
	void aFewStepsAreSilent() {
		for (int i = 0; i < 19; i++) assertFalse(session.tick(Action.SPRINT));
		assertFalse(session.tick(null));
		for (int i = 0; i < 29; i++) assertFalse(session.tick(Action.WALK));
		assertFalse(session.tick(null));
		for (int i = 0; i < 5; i++) assertFalse(session.tick(Action.CROUCH));
		assertFalse(session.tick(null));
		assertTrue(session.tick(Action.JUMP));
	}
}
