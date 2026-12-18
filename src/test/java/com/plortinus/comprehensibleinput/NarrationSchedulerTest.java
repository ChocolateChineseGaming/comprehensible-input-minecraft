package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.LearningLevel.*;
import static com.plortinus.comprehensibleinput.NarrationScheduler.Decision.*;
import static org.junit.jupiter.api.Assertions.*;

class NarrationSchedulerTest {
	private static final SentenceLibrary LIBRARY = SentenceLibrary.load();
	private static final Vocabulary WORDS = new Vocabulary();
	private static final NarrationPace IMMERSIVE = NarrationPace.DEFAULT.withGap(BEGINNER, 12).withGap(INTERMEDIATE, 12);
	private static final NarrationPace PRACTICE = NarrationPace.PRACTICE;
	private final NarrationScheduler scheduler = new NarrationScheduler();

	@Test void rowingCanFollowBoardingButPassengerMotionDoesNotInterrupt() {
		var narrator = new LearnerNarration(LIBRARY, WORDS);
		var board = LearnerNarration.vehicleChange(BOARD_BOAT, BEGINNER);
		var rowing = narrator.movement(ROW_BOAT, BEGINNER);
		assertEquals(SHOW, scheduler.decide(1, BEGINNER, NarrationPace.DEFAULT, board, null, false, false, false));
		assertEquals(REPLACE, scheduler.decide(10, BEGINNER, NarrationPace.DEFAULT, rowing, null, false, true, false));
		assertEquals(HISTORY, scheduler.decide(10, BEGINNER, NarrationPace.DEFAULT, core(RIDE_BOAT), null, false, true, false));
		assertEquals(HISTORY, scheduler.decide(10, BEGINNER, NarrationPace.DEFAULT, rowing, null, true, true, false));
		for (var action : Action.values()) if (action.vehicleChange()) {
			scheduler.reset();
			var change = LearnerNarration.vehicleChange(action, INTERMEDIATE);
			assertEquals(HISTORY, scheduler.decide(1, INTERMEDIATE, IMMERSIVE.withMode(NarrationPace.Mode.ON_DEMAND),
					change, null, false, false, false));
			assertEquals(SHOW, scheduler.decide(2, INTERMEDIATE, IMMERSIVE, change, null, false, false, false));
			assertEquals(SKIP, scheduler.decide(3, INTERMEDIATE, IMMERSIVE, change, null, false, false, false));
		}
	}

	@Test void lifeChangesCanFollowDamageWithoutRepeatingEveryHit() {
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			scheduler.reset();
			var hurt = LearnerNarration.playerState(HURT);
			assertEquals(SHOW, scheduler.decide(0, level, IMMERSIVE, core(CHOPPING), null, false, false, false));
			assertEquals(SHOW, scheduler.decide(1, level, IMMERSIVE, hurt, null, false, true, false));
			assertEquals(SKIP, scheduler.decide(15, level, IMMERSIVE, hurt, null, false, true, false));
			assertEquals(SHOW, scheduler.decide(401, level, IMMERSIVE, hurt, null, false, false, false));
			for (var action : List.of(DEATH, RESPAWN, WAKE_UP)) {
				assertEquals(SHOW, scheduler.decide(402, level, IMMERSIVE,
						LearnerNarration.playerState(action), null, false, true, false));
			}
		}
	}

	@Test void classicIgnoresSavedLearningModeButProtectsManualReadingAndTheHurtTimer() {
		for (var mode : NarrationPace.Mode.values()) {
			scheduler.reset();
			var pace = NarrationPace.DEFAULT.withMode(mode);
			for (var action : List.of(HURT, DEATH, RESPAWN, WAKE_UP)) {
				var line = LearnerNarration.playerState(action);
				assertEquals(HISTORY, scheduler.decide(1, ORIGINAL, pace, line, null, true, true, false));
				assertEquals(SHOW, scheduler.decide(2, ORIGINAL, pace, line, null, false, true, false));
			}
			assertEquals(SKIP, scheduler.decide(3, ORIGINAL, pace,
					LearnerNarration.playerState(HURT), null, false, false, false));
		}
	}

	@Test void playerEventsRespectOnDemandAndManualReading() {
		var quiet = IMMERSIVE.withMode(NarrationPace.Mode.ON_DEMAND);
		for (var action : List.of(HURT, DEATH, RESPAWN, WAKE_UP)) {
			var line = LearnerNarration.playerState(action);
			assertEquals(HISTORY, scheduler.decide(1, BEGINNER, quiet, line, null, false, false, false));
			assertEquals(HISTORY, scheduler.decide(2, BEGINNER, PRACTICE, line, null, true, false, false));
		}
	}

	private Sentence core(Action action) { return LIBRARY.actions().get(action).getFirst(); }

	private NarrationScheduler.Decision at(long tick, Action action) {
		return scheduler.decide(tick, BEGINNER, IMMERSIVE, core(action), null, false, false, false);
	}

	private NarrationScheduler.Decision event(long tick, Action action, String id) {
		var e = new Event(action, id, 1);
		return scheduler.decide(tick, BEGINNER, IMMERSIVE, WORDS.render(e, 0), e, false, false, false);
	}

	private NarrationScheduler.Decision follow(long tick, Action action, String id) {
		return follow(tick, action, id, false);
	}

	private NarrationScheduler.Decision follow(long tick, Action action, String id, boolean reading) {
		var e = new Event(action, id, 1);
		var line = new LearnerNarration(LIBRARY, WORDS).event(e, BEGINNER, WORDS.render(e, 0));
		return scheduler.decide(tick, BEGINNER, NarrationPace.DEFAULT, line, e, false, reading, false);
	}

	@Test void everydayMovementOnlyGoesToHistoryInBeginnerImmersion() {
		var learner = new LearnerNarration(LIBRARY, WORDS);
		for (Action action : List.of(WALK, SPRINT, CROUCH, JUMP)) {
			var line = action == SPRINT ? learner.core(core(action), null, BEGINNER) : learner.movement(action, BEGINNER);
			for (var pace : List.of(NarrationPace.DEFAULT, NarrationPace.DEFAULT.withReading(7),
					IMMERSIVE, IMMERSIVE.withGap(BEGINNER, 8), IMMERSIVE.withGap(BEGINNER, 20))) {
				scheduler.reset();
				assertEquals(SKIP, scheduler.decide(0, BEGINNER, pace, line, null, false, false, false));
				assertEquals(SKIP, scheduler.decide(1, BEGINNER, pace, line, null, false, true, false));
				assertEquals(SHOW, scheduler.decide(2, BEGINNER, pace, core(SWIM), null, false, false, false));
				assertEquals(SHOW, scheduler.decide(3, BEGINNER, PRACTICE, line, null, false, false, false));
			}
		}
	}

	@Test void aNewPickupDoesNotWaitForMovementAndRealCardsRemainProtected() {
		var learner = new LearnerNarration(LIBRARY, WORDS);
		var jump = learner.movement(JUMP, BEGINNER);
		assertEquals(SKIP, scheduler.decide(0, BEGINNER, NarrationPace.DEFAULT, jump, null, false, false, false));
		assertEquals(SHOW, follow(1, PICKUP, "item/minecraft:stick"));
		assertEquals(HISTORY, follow(83, PICKUP, "item/minecraft:apple", true));
		assertEquals(SKIP, follow(90, PICKUP, "item/minecraft:stick"));
		assertEquals(SHOW, follow(101, PICKUP, "item/minecraft:apple"));
	}

	@Test void immersiveMovementPolicyKeepsOtherTravelAndLevels() {
		for (var action : List.of(SWIM, CLIMB_LADDER, RIDE_BOAT, RIDE_MINECART, RIDE_CAMEL, RIDE_HORSE)) {
			scheduler.reset();
			assertEquals(SHOW, scheduler.decide(1, BEGINNER, NarrationPace.DEFAULT, core(action), null, false, false, false));
		}
		for (var level : List.of(INTERMEDIATE, ORIGINAL)) {
			scheduler.reset();
			assertEquals(SHOW, scheduler.decide(0, level, NarrationPace.DEFAULT, core(SPRINT), null, false, false, false));
		}
	}

	@Test void followLetsNewObjectsThroughAndOnlyTimesTheWordsActuallyHeard() {
		assertEquals(SHOW, follow(0, PICKUP, "item/minecraft:wheat_seeds"));
		assertEquals(HISTORY, follow(99, PICKUP, "item/minecraft:apple", true));
		assertEquals(SHOW, follow(100, PICKUP, "item/minecraft:apple"));
		assertEquals(SHOW, follow(200, PICKUP, "item/minecraft:oak_log"));
		assertEquals(SKIP, follow(250, PICKUP, "item/minecraft:birch_log"));
		assertEquals(SHOW, follow(300, PICKUP, "item/minecraft:white_wool"));
		assertEquals(HISTORY, follow(400, PICKUP, "item/minecraft:spruce_log"));
		assertEquals(SHOW, follow(401, OPEN_DOOR, "block/minecraft:oak_door"));
		assertEquals(SHOW, follow(510, CLOSE_DOOR, "block/minecraft:oak_door"));
		assertEquals(SHOW, follow(620, PICKUP, "item/minecraft:spruce_log"));
	}

	@Test void followProtectsManualRequestsLongAudioAndConfirmedResults() {
		var pace = NarrationPace.DEFAULT.withReading(7);
		assertTrue(pace.followsActions(BEGINNER));
		assertTrue(pace.followsActions(INTERMEDIATE));
		assertFalse(PRACTICE.followsActions(BEGINNER));
		assertEquals(HISTORY, follow(0, EAT, "item/minecraft:apple"));
		assertEquals(SHOW, follow(10, FINISH_EATING, "item/minecraft:apple"));
		assertEquals(HISTORY, scheduler.decide(149, BEGINNER, pace, core(SWIM), null, false, true, false));
		assertEquals(HISTORY, scheduler.decide(150, BEGINNER, pace, core(SWIM), null, false, true, true));
		assertEquals(HISTORY, scheduler.decide(160, BEGINNER, pace, core(SWIM), null, true, false, false));
		assertEquals(SHOW, scheduler.decide(170, BEGINNER, pace, core(SWIM), null, false, false, false));
		assertEquals(HISTORY, scheduler.decide(1070 - 1, BEGINNER, pace, core(SWIM), null, false, false, false));
		assertEquals(SHOW, scheduler.decide(1070, BEGINNER, pace, core(SWIM), null, false, false, false));
	}

	@Test void anExpiredCardDoesNotLeaveASecondCountdownAfterCrafting() {
		assertEquals(SHOW, follow(10, PICKUP, "item/minecraft:oak_log"));
		assertEquals(REPLACE, follow(20, CRAFT, "item/minecraft:oak_planks", true));
		// Inventory time can expire the visible card while the gameplay clock is stopped.
		assertEquals(SHOW, follow(21, CRAFT, "item/minecraft:oak_planks"));
	}

	@Test void adaptiveFollowCanInterruptOnceWithoutSpendingCooldownOnUnplayedWords() {
		var line = core(CHOPPING);
		var auto = NarrationPace.DEFAULT;
		assertEquals(REPLACE, scheduler.decide(1, BEGINNER, auto, line, null, false, true, false));
		assertEquals(REPLACE, scheduler.decide(5, BEGINNER, auto, line, null, false, true, false));
		assertEquals(20, NarrationScheduler.switchDelay(0, false));
		assertEquals(0, NarrationScheduler.switchDelay(20, false));
		assertEquals(4, NarrationScheduler.switchDelay(40, true));
		scheduler.replaced(21, line);
		assertEquals(SKIP, scheduler.decide(22, BEGINNER, auto, line, null, false, true, false));
		assertEquals(HISTORY, scheduler.decide(420, BEGINNER, auto, line, null, false, true, false));
		assertEquals(REPLACE, scheduler.decide(421, BEGINNER, auto, line, null, false, true, false));
	}

	@Test void switchingFromAWordProtectsOnlyAnAudibleShortTailAndStillChecksHeldInput() {
		assertEquals(0, NarrationScheduler.wordDelay(1, 21));
		assertEquals(0, NarrationScheduler.wordDelay(4, SpeechTiming.UNKNOWN));
		assertEquals(0, NarrationScheduler.wordDelay(4, 25));
		assertEquals(20, NarrationScheduler.wordDelay(3, 18));
		assertEquals(7, NarrationScheduler.wordDelay(16, 18));
		assertEquals(0, NarrationScheduler.wordDelay(23, 18));
		assertEquals(2, NarrationScheduler.switchDelay(15, false, 2));
		assertEquals(4, NarrationScheduler.switchDelay(15, true, 2));
	}

	@Test void shortReadingsLeaveABreathBeforeTheNextSentenceWithinTheExistingBudget() {
		for (int end : List.of(SpeechTiming.UNKNOWN, 0, 15, 51, 80, 100))
			assertEquals(20, NarrationScheduler.finishAt(20, end));
		assertEquals(23, NarrationScheduler.finishAt(20, 18));
		assertEquals(25, NarrationScheduler.finishAt(20, 20));
		assertEquals(32, NarrationScheduler.finishAt(20, 27));
		assertEquals(36, NarrationScheduler.finishAt(20, 31));
		assertEquals(43, NarrationScheduler.finishAt(20, 38));
		assertEquals(43, NarrationScheduler.finishAt(31, 38));
		assertEquals(49, NarrationScheduler.finishAt(20, 44));
		assertEquals(50, NarrationScheduler.finishAt(30, 45));
		assertEquals(50, NarrationScheduler.finishAt(20, 50));
		assertEquals(41, NarrationScheduler.finishAt(36, 36));
	}

	@Test void longReadingsKeepAFinalWordAllowanceOnlyWhenAlreadyClose() {
		assertEquals(38, NarrationScheduler.finishAt(38, 51));
		assertEquals(41, NarrationScheduler.finishAt(41, 52));
		assertEquals(52, NarrationScheduler.finishAt(42, 52));
		assertEquals(53, NarrationScheduler.finishAt(43, 52));
		assertEquals(51, NarrationScheduler.finishAt(51, 62));
		assertEquals(82, NarrationScheduler.finishAt(82, SpeechTiming.UNKNOWN));
		for (int age = 20; age < 100; age++) for (int end = -1; end < 200; end++) {
			int next = NarrationScheduler.finishAt(age, end);
			assertTrue(next >= age && next <= Math.max(50, age + 10));
			if (next > age) assertTrue(next >= end && next <= end + 5);
		}
	}

	@Test void onlyAnObservedMissedLineCanReturnOnceInAFreeSlotAfterTenSeconds() {
		var line = core(CHOPPING);
		var auto = NarrationPace.DEFAULT;
		scheduler.replaced(1, line);
		scheduler.missed(1, line);
		assertEquals(SKIP, scheduler.decide(200, BEGINNER, auto, line, null, false, false, false));
		assertEquals(HISTORY, scheduler.decide(201, BEGINNER, auto, line, null, true, false, false));
		assertEquals(HISTORY, scheduler.decide(202, BEGINNER, auto, line, null, false, true, false));
		assertEquals(HISTORY, scheduler.decide(203, BEGINNER, auto.withReading(5), line, null, false, false, false));
		assertEquals(SHOW, scheduler.decide(204, BEGINNER, auto, line, null, false, false, false));
		scheduler.missed(204, line);
		assertEquals(HISTORY, scheduler.decide(404, BEGINNER, auto, line, null, false, false, false));
		assertEquals(HISTORY, scheduler.decide(603, BEGINNER, auto, line, null, false, false, false));
		assertEquals(SHOW, scheduler.decide(604, BEGINNER, auto, line, null, false, false, false));
		scheduler.missed(604, line);
		assertEquals(SHOW, scheduler.decide(804, BEGINNER, auto, line, null, false, false, false));
	}

	@Test void staleMissesMovementAndQuietPickupsCannotRelaxRepetition() {
		var auto = NarrationPace.DEFAULT;
		var line = core(CHOPPING);
		scheduler.replaced(20, line);
		scheduler.missed(19, line);
		assertEquals(HISTORY, scheduler.decide(220, BEGINNER, auto, line, null, false, false, false));
		for (var passive : List.of(core(SWIM), WORDS.render(new Event(PICKUP, "item/minecraft:apple", 1), 0))) {
			scheduler.replaced(220, passive);
			scheduler.missed(220, passive);
			assertEquals(HISTORY, scheduler.decide(420, BEGINNER, auto, passive, null, false, false, false));
		}
		scheduler.replaced(440, line);
		scheduler.missed(440, line);
		scheduler.forget(line.chinese());
		assertEquals(SHOW, scheduler.decide(441, BEGINNER, auto, line, null, false, false, false));
		assertEquals(HISTORY, scheduler.decide(641, BEGINNER, auto, line, null, false, false, false));
	}

	@Test void manualReadingFixedDurationsTravelAndPickupsStayProtected() {
		var auto = NarrationPace.DEFAULT;
		var door = new Event(OPEN_DOOR, "block/minecraft:oak_door", 1);
		var line = WORDS.render(door, 0);
		assertEquals(HISTORY, scheduler.decide(1, BEGINNER, auto, line, door, true, true, false));
		for (int seconds : List.of(4, 5, 7, 10)) {
			assertEquals(HISTORY, scheduler.decide(20, BEGINNER, auto.withReading(seconds), line, door, false, true, false));
		}
		assertEquals(HISTORY, follow(21, PICKUP, "item/minecraft:apple", true));
		assertEquals(HISTORY, scheduler.decide(25, BEGINNER, auto, core(SWIM), null, false, true, false));
		assertEquals(HISTORY, scheduler.decide(26, BEGINNER, auto, core(TIME_NIGHT), null, false, true, false));
		assertEquals(REPLACE, scheduler.decide(30, BEGINNER, auto, line, door, false, true, false));
		assertEquals(REPLACE, scheduler.decide(30, INTERMEDIATE, auto, line, door, false, true, false));
	}

	@Test void bothLevelsFollowNewTargetsButUseTheirOwnRepeatWindow() {
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			scheduler.reset();
			var pace = NarrationPace.DEFAULT;
			assertEquals(SHOW, scheduler.decide(0, level, pace, core(MINE_COAL), null, false, false, false));
			assertEquals(REPLACE, scheduler.decide(30, level, pace, core(MINE_IRON), null, false, true, false));
			assertEquals(HISTORY, scheduler.decide(40, level, pace, core(MINE_IRON), null, true, true, false));
			assertEquals(level == BEGINNER ? SKIP : HISTORY,
					scheduler.decide(150, level, pace, core(MINE_COAL), null, false, false, false));
		}
	}

	@Test void customGapStillLimitsStartsButDoesNotGroupAllMineralsTogether() {
		var coal = new Event(PICKAXE_MINING, "block/minecraft:coal_ore", 1);
		var iron = new Event(PICKAXE_MINING, "block/minecraft:iron_ore", 1);
		assertEquals(SHOW, scheduler.decide(0, INTERMEDIATE, IMMERSIVE, core(MINE_COAL), coal, false, false, false));
		assertEquals(HISTORY, scheduler.decide(85, INTERMEDIATE, IMMERSIVE, core(MINE_IRON), iron, false, false, false));
		assertEquals(SHOW, scheduler.decide(280, INTERMEDIATE, IMMERSIVE, core(MINE_IRON), iron, false, false, false));
		assertEquals(HISTORY, scheduler.decide(560, INTERMEDIATE, IMMERSIVE, core(MINE_IRON), iron, false, false, false));
	}

	@Test void rollingMinuteAndGapAreBothStrictAcrossTheMinuteBoundary() {
		assertEquals(SHOW, at(21, CHOPPING));
		assertEquals(HISTORY, at(260, SWIM));
		assertEquals(SHOW, at(261, SWIM));
		assertEquals(SHOW, at(501, RIDE_MINECART));
		assertEquals(SHOW, at(741, RIDE_BOAT));
		assertEquals(HISTORY, at(981, RIDE_HORSE));
		assertEquals(HISTORY, at(1200, RIDE_HORSE));
		assertEquals(HISTORY, at(1220, RIDE_HORSE));
		assertEquals(SHOW, at(1221, RIDE_HORSE));
		assertEquals(SHOW, at(5000, CLIMB_LADDER));
	}

	@Test void frequentChangesHaveAMeasurableLimitAtBothLevels() {
		var actions = List.of(RIDE_MINECART, MINE_IRON, SWIM, RIDE_BOAT, CLIMB_LADDER, CHOPPING, DIG_SAND, RIDE_HORSE, DRINK_WATER, RIDE_CAMEL);
		for (var level : List.of(BEGINNER, INTERMEDIATE)) for (int gap : NarrationPace.GAPS) {
			scheduler.reset();
			var times = new ArrayList<Integer>();
			for (int tick = 0; tick < 1200; tick += 120) {
				var decision = scheduler.decide(tick, level, IMMERSIVE.withGap(level, gap), core(actions.get(tick / 120)),
						null, false, false, false);
				if (decision == SHOW) times.add(tick / 20);
			}
			assertEquals(gap == 20 ? List.of(0, 24, 48) : List.of(0, 12, 24, 36), times);
		}
	}

	@Test void woodAndWoolGroupProcessAndPickupWithoutClaimingTheResult() {
		assertEquals(SHOW, at(0, CHOPPING));
		assertEquals(HISTORY, event(800, PICKUP, "item/minecraft:oak_log"));
		assertEquals(HISTORY, at(1600, CHOPPING));
		assertEquals(HISTORY, event(2499, PICKUP, "item/minecraft:birch_log"));
		assertEquals(SHOW, event(3399, PICKUP, "item/minecraft:birch_log"));
		assertEquals(SHOW, event(3800, SHEAR_SHEEP, "item/minecraft:shears"));
		assertEquals(HISTORY, event(4100, PICKUP, "item/minecraft:blue_wool"));
		assertEquals(SHOW, event(4150, PICKUP, "item/minecraft:apple"));
	}

	@Test void waitForConfirmedEatingAndNeverInferAnOutcomeFromTime() {
		assertEquals(HISTORY, at(0, EAT_APPLE));
		assertEquals(HISTORY, event(1400, EAT, "item/minecraft:cookie"));
		assertEquals(SHOW, event(1430, FINISH_EATING, "item/minecraft:cookie"));
		assertEquals(HISTORY, event(1820, FINISH_EATING, "item/minecraft:carrot"));
		assertEquals(SHOW, at(1900, DRINK_WATER));
	}

	@Test void earlyDoorChangesStayInHistoryAndDontPostponeAnUnrelatedCard() {
		var door = "block/minecraft:oak_door";
		assertEquals(SHOW, event(0, OPEN_DOOR, door));
		assertEquals(HISTORY, event(360, CLOSE_DOOR, door));
		assertEquals(SHOW, event(361, OPEN, "block/minecraft:chest"));
		assertEquals(HISTORY, event(1000, OPEN_DOOR, door));
		assertEquals(SHOW, event(1900, CLOSE_DOOR, door));
	}

	@Test void practiceMayInterruptForCombatButNeverInterruptsAManualRequest() {
		var attack = WORDS.render(new Event(ATTACK, "entity/minecraft:cow", 1), 1);
		for (var pace : List.of(IMMERSIVE, PRACTICE)) {
			assertEquals(HISTORY, scheduler.decide(0, BEGINNER, pace, attack, null, true, true, true));
			assertEquals(HISTORY, scheduler.decide(0, BEGINNER, pace, attack, null, false, true, false));
			assertEquals(pace == IMMERSIVE ? HISTORY : SHOW,
					scheduler.decide(0, BEGINNER, pace, attack, null, false, true, true));
		}
	}

	@Test void onDemandNeverStartsAnAutomaticVoiceOrCaption() {
		var pace = IMMERSIVE.withMode(NarrationPace.Mode.ON_DEMAND);
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			for (var lines : LIBRARY.actions().values())
				assertEquals(HISTORY, scheduler.decide(0, level, pace, lines.getFirst(), null, false, false, false));
		}
		assertEquals(SHOW, at(0, SWIM));
		assertEquals(SHOW, scheduler.decide(1, ORIGINAL, pace, core(SWIM), null, false, true, false));
	}

	@Test void sameWordsKeepTheirOwnPracticeIntervalAndResetsAreImmediate() {
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			scheduler.reset();
			var line = core(SWIM);
			assertEquals(SHOW, scheduler.decide(0, level, PRACTICE, line, null, false, false, false));
			assertEquals(SKIP, scheduler.decide(level.repeatTicks - 1, level, PRACTICE, line, null, false, false, false));
			assertEquals(SHOW, scheduler.decide(level.repeatTicks, level, PRACTICE, line, null, false, false, false));
			scheduler.forget(line.chinese());
			assertEquals(SHOW, scheduler.decide(level.repeatTicks + 1, level, PRACTICE, line, null, false, false, false));
		}
	}
}
