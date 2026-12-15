package com.plortinus.comprehensibleinput;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActionSessionTest {
	private final ActionSession session = new ActionSession();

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
