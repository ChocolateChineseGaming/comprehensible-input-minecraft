package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.Vocabulary.Event;
import org.junit.jupiter.api.Test;

import static com.plortinus.comprehensibleinput.Action.HOTBAR;
import static org.junit.jupiter.api.Assertions.*;

class HotbarSelectionTest {
	private static final Event STICK = new Event(HOTBAR, "item/minecraft:stick", 1);
	private static final Event SAND = new Event(HOTBAR, "item/minecraft:sand", 1);
	private static final Event APPLE = new Event(HOTBAR, "item/minecraft:apple", 1);
	private final HotbarSelection slots = new HotbarSelection();

	private void quiet(int slot, Event item, int ticks) {
		for (int i = 0; i < ticks; i++) assertNull(slots.tick(slot, item, false, false, true));
	}

	@Test void joinInventoryEditsDuplicatesAndEmptySlotsStaySilent() {
		quiet(0, STICK, 80);
		quiet(0, SAND, 12);
		quiet(1, SAND, 12);
		quiet(2, null, 12);
		quiet(2, APPLE, 12);
		slots.reset();
		quiet(8, STICK, 12);
	}

	@Test void onlyTheLastStableSelectionCanSpeak() {
		quiet(0, STICK, 1);
		quiet(1, SAND, 5);
		quiet(2, APPLE, 3);
		quiet(0, STICK, 20);
		quiet(8, null, 2);
		quiet(7, SAND, 4);
		quiet(6, APPLE, 15);
		assertEquals(new HotbarSelection.Selection(APPLE, false), slots.tick(6, APPLE, false, false, true));
		quiet(6, APPLE, 1000);
		quiet(5, null, 10);
		quiet(6, APPLE, 15);
		assertEquals(new HotbarSelection.Selection(APPLE, false), slots.tick(6, APPLE, false, false, true));
	}

	@Test void itemChangedInPlaceBeforeSettlingCannotLeaveAStaleWord() {
		quiet(0, STICK, 1);
		quiet(1, SAND, 5);
		quiet(1, APPLE, 20);
		quiet(2, STICK, 3);
		quiet(2, null, 20);
		quiet(3, SAND, 5);
		slots.reset();
		quiet(3, SAND, 20);
	}

	@Test void waitForSpeechOnlyWhileThatItemIsStillSelected() {
		quiet(0, null, 1);
		for (int i = 0; i < 10; i++) assertNull(slots.tick(1, STICK, false, true, true));
		for (int i = 0; i < 17; i++) assertNull(slots.tick(2, SAND, false, true, true));
		assertEquals(new HotbarSelection.Selection(SAND, false), slots.tick(2, SAND, false, false, true));
		for (int i = 0; i < 49; i++) assertNull(slots.tick(1, STICK, false, true, true));
		assertEquals(new HotbarSelection.Selection(STICK, true), slots.tick(1, STICK, false, true, true));
		quiet(1, STICK, 80);
	}

	@Test void actionOrReplayDuringTheSwitchLeavesOnlyAQuietRecord() {
		quiet(1, STICK, 1);
		quiet(2, SAND, 3);
		assertNull(slots.tick(2, SAND, true, false, true));
		quiet(2, SAND, 1);
		assertEquals(new HotbarSelection.Selection(SAND, true), slots.tick(2, SAND, false, false, true));
		quiet(2, SAND, 60);
	}

	@Test void takingOutAnItemAndUsingItHalfASecondLaterDoesNotStartANoun() {
		quiet(0, STICK, 1);
		quiet(1, SAND, 11);
		assertEquals(new HotbarSelection.Selection(SAND, true), slots.tick(1, SAND, true, false, true));
		quiet(1, SAND, 40);
		quiet(2, APPLE, 13);
		quiet(0, STICK, 15);
		assertEquals(new HotbarSelection.Selection(STICK, false), slots.tick(0, STICK, false, false, true));
	}

	@Test void onDemandDoesNotWaitForAnAutomaticVoice() {
		quiet(0, STICK, 1);
		for (int i = 0; i < 5; i++) assertNull(slots.tick(1, SAND, false, false, false));
		assertEquals(new HotbarSelection.Selection(SAND, false), slots.tick(1, SAND, false, false, false));
	}
}
