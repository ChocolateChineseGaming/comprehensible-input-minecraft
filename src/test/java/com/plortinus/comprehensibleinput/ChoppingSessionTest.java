package com.plortinus.comprehensibleinput;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChoppingSessionTest {
	private final ChoppingSession session = new ChoppingSession();

	private void expectSilence(boolean chopping, int ticks) {
		for (int tick = 0; tick < ticks; tick++) {
			assertFalse(session.tick(chopping), "Unexpected caption at tick " + tick);
		}
	}

	private void startChopping() {
		assertFalse(session.tick(true));
		assertTrue(session.tick(true));
	}

	@Test
	void briefTapsNeverProduceALateCaption() {
		expectSilence(false, 20);
		assertFalse(session.tick(true));
		expectSilence(false, 1);
		assertFalse(session.tick(true));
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
		assertFalse(session.tick(true));
		session.reset();
		startChopping();
		session.reset();
		startChopping();
	}
}
