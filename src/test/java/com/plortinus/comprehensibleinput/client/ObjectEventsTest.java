package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Vocabulary;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static com.plortinus.comprehensibleinput.Action.*;
import static org.junit.jupiter.api.Assertions.*;

class ObjectEventsTest {
	private final Vocabulary words = new Vocabulary();
	private final List<Event> quiet = new ArrayList<>();

	@AfterEach void clear() { ObjectEvents.clear(); }

	@Test void identicalConfirmationsRemainSeparateOccurrences() {
		for (boolean follow : List.of(true, false)) for (var action : List.of(CRAFT, DROP, PICKUP)) {
			quiet.clear();
			var event = new Event(action, "item/minecraft:oak_planks", 4);
			ObjectEvents.submit(event);
			ObjectEvents.submit(event);
			assertEquals(List.of(event), ObjectEvents.poll(words, follow, quiet::add));
			assertTrue(ObjectEvents.poll(words, follow, quiet::add).isEmpty());
			assertEquals(List.of(event), quiet);
		}
	}

	@Test void menuDrainsEachClickAndLeavesNonMenuEventsIntact() {
		var planks = new Event(CRAFT, "item/minecraft:oak_planks", 4);
		var pickup = new Event(PICKUP, "item/minecraft:apple", 2);
		var sticks = new Event(CRAFT, "item/minecraft:stick", 8);
		for (var e : List.of(planks, pickup, sticks)) ObjectEvents.submit(e);
		assertEquals(planks, ObjectEvents.takeMenu());
		assertEquals(sticks, ObjectEvents.takeMenu());
		assertNull(ObjectEvents.takeMenu());
		assertEquals(List.of(pickup), ObjectEvents.poll(words, true, quiet::add));
		assertTrue(quiet.isEmpty());
	}

	@Test void earlierAttacksKeepTheirOwnWeaponsWhenInterruptedByALookup() {
		var sword = new Event(STRIKE, "item/minecraft:iron_sword", 1);
		var axe = new Event(STRIKE, "item/minecraft:iron_axe", 1);
		var target = new Event(ATTACK, "entity/minecraft:cow", 1);
		ObjectEvents.attack(sword, target);
		ObjectEvents.attack(axe, target);
		ObjectEvents.keepLatest(words, quiet::add);
		assertEquals(List.of(words.attack(sword, target)), quiet);
		assertEquals(List.of(words.attack(axe, target)), ObjectEvents.poll(words, true, quiet::add));
		assertNotEquals(words.attack(axe, target), words.attack(sword, target));
	}

	@Test void onlyFirstDropCompetesForSpeechAndUnsupportedItemsCannotHideIt() {
		var first = new Event(DROP, "item/minecraft:apple", 1);
		var stack = new Event(DROP, "item/minecraft:wheat", 5);
		ObjectEvents.submit(first);
		ObjectEvents.submit(stack);
		ObjectEvents.submit(new Event(PICKUP, "item/mod:unknown", 1));
		assertEquals(List.of(first), ObjectEvents.poll(words, true, quiet::add));
		assertEquals(List.of(stack), quiet);
	}

	@Test void latestDirectActionWinsWhileEveryEarlierWeaponAndPickupRemainsReviewable() {
		var sword = new Event(STRIKE, "item/minecraft:iron_sword", 1);
		var target = new Event(ATTACK, "entity/minecraft:cow", 1);
		var harvest = new Event(HARVEST, "block/minecraft:wheat", 1);
		var wheat = new Event(PICKUP, "item/minecraft:wheat", 1);
		var seeds = new Event(PICKUP, "item/minecraft:wheat_seeds", 3);
		ObjectEvents.attack(sword, target);
		for (var e : List.of(harvest, wheat, wheat, seeds)) ObjectEvents.submit(e);
		assertEquals(List.of(harvest, seeds), ObjectEvents.poll(words, true, quiet::add));
		assertEquals(List.of(words.attack(sword, target), wheat, wheat), quiet);
		assertTrue(ObjectEvents.poll(words, true, quiet::add).isEmpty());
	}
}
