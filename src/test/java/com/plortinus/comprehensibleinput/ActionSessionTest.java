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
	void aFewStepsAreSilent() {
		for (int i = 0; i < 19; i++) assertFalse(session.tick(Action.SPRINT));
		assertFalse(session.tick(null));
	}
}
