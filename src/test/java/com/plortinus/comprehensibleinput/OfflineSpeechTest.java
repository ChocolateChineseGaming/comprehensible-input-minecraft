package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.VoicePack.Reading;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.LearningLevel.BEGINNER;
import static org.junit.jupiter.api.Assertions.*;

class OfflineSpeechTest {
	@TempDir Path temp;
	private static final byte[] PCM = new byte[22050];
	private static final SentenceLibrary LIBRARY = SentenceLibrary.load();
	private static final Vocabulary VOCABULARY = new Vocabulary();
	private static final VoicePack PACK = new VoicePack(LIBRARY, VOCABULARY);

	@Test void slowReadingsUseTheSameWordsAsLiveBeginnerObservations() {
		var learner = new LearnerNarration(LIBRARY, VOCABULARY);
		var recordings = Set.copyOf(PACK.readings(true));
		assertEquals(List.of("我把东西扔出去了。"), PACK.lines(false).stream()
				.filter(line -> line.action() == DROP).map(line -> line.chinese()).toList());
		assertEquals(PACK.size(), new HashSet<>(PACK.readings(false)).size());
		assertEquals(PACK.size() - 122, recordings.size());
		assertTrue(recordings.contains(new Reading("我在挖沙子。", BEGINNER.speechRate)));
		for (String old : List.of("我在挖沙。", "我收了小麦。", "我摘了朵花。", "我做了床。", "我捡到了线。"))
			assertTrue(recordings.contains(new Reading(old, BEGINNER.speechRate)), "Keep old history playable " + old);
		for (Sentence example : learner.examples(BEGINNER))
			assertTrue(recordings.contains(new Reading(example.chinese(), BEGINNER.speechRate)));
		// The same 16 observations as the offline audit, plus real movement,
		// agriculture, multiple drops, gear, drinking and fast door changes.
		var events = new ArrayList<>(List.of(
				new Event(OPEN_DOOR, "block/minecraft:oak_door", 1),
				new Event(CLOSE_DOOR, "block/minecraft:oak_door", 1),
				new Event(OPEN, "block/minecraft:chest", 1),
				new Event(PICKUP, "item/minecraft:oak_log", 1),
				new Event(PICKUP, "item/minecraft:apple", 1),
				new Event(FINISH_EATING, "item/minecraft:apple", 1),
				new Event(PICKUP, "item/minecraft:cobblestone", 1),
				new Event(PICKUP, "item/minecraft:stone_pickaxe", 1),
				new Event(CRAFT, "item/minecraft:oak_planks", 4),
				new Event(CRAFT, "item/minecraft:torch", 4),
				new Event(PLACE, "block/minecraft:torch", 1),
				new Event(PICKUP, "item/minecraft:white_wool", 1),
				new Event(BREAK_BLOCK, "block/minecraft:cobweb", 1),
				new Event(PICKUP, "item/minecraft:string", 1),
				new Event(PICKUP, "item/minecraft:string", 12),
				new Event(DROP, "item/minecraft:book", 3),
				new Event(CRAFT, "item/minecraft:white_bed", 1),
				new Event(CRAFT, "item/minecraft:paper", 3),
				new Event(PLACE, "block/minecraft:stone", 1),
				new Event(PICKUP, "item/minecraft:wheat", 1),
				new Event(PICKUP, "item/minecraft:carrot", 1),
				new Event(PICKUP, "item/minecraft:potato", 2),
				new Event(PICKUP, "item/minecraft:beetroot", 1),
				new Event(HARVEST, "block/minecraft:carrots", 1),
				new Event(HARVEST, "block/minecraft:potatoes", 1),
				new Event(HARVEST, "block/minecraft:beetroots", 1),
				new Event(PICKUP, "item/minecraft:chicken", 1),
				new Event(PICKUP, "item/minecraft:cooked_chicken", 1),
				new Event(PICKUP, "item/minecraft:birch_log", 12),
				new Event(PICKUP, "item/minecraft:blue_wool", 2),
				new Event(FINISH_EATING, "item/minecraft:golden_apple", 1),
				new Event(FINISH_EATING, "item/minecraft:beetroot_soup", 1),
				new Event(ATTACK, "entity/minecraft:cow", 1, false, "item/minecraft:iron_sword"),
				new Event(OPEN_DOOR, "block/minecraft:birch_fence_gate", 1),
				new Event(CLOSE_DOOR, "block/minecraft:oak_trapdoor", 1),
				new Event(OPEN, "block/minecraft:copper_chest", 1),
				new Event(CLEAR_GRASS, "block/minecraft:short_grass", 1),
				new Event(PICK_FLOWER, "block/minecraft:poppy", 1),
				new Event(HARVEST, "block/minecraft:wheat", 1)));
		events.addAll(VOCABULARY.gearEvents());
		for (var event : events) {
			for (int i = 0; i < VOCABULARY.variantCount(event); i++) {
				var observation = new LearnerNarration.Observation(VOCABULARY.render(event, i), event);
				var graded = learner.describe(observation, BEGINNER);
				assertTrue(recordings.contains(new Reading(graded.chinese(), BEGINNER.speechRate)), graded::chinese);
			}
		}
		for (var action : List.of(WALK, JUMP, CROUCH))
			assertTrue(recordings.contains(new Reading(learner.movement(action, BEGINNER).chinese(), BEGINNER.speechRate)));
		for (var action : List.of(CHOPPING, DRINK_MILK, CLIMB_LADDER, SWIM, SPRINT)) {
			var line = learner.core(LIBRARY.actions().get(action).getFirst(), null, BEGINNER);
			assertTrue(recordings.contains(new Reading(line.chinese(), BEGINNER.speechRate)), line::chinese);
		}
	}

	@Test void personalPreparationCoversBothLearningLevelsIncludingIntermediateParaphrases() {
		var learner = new LearnerNarration(LIBRARY, VOCABULARY);
		var readings = Set.copyOf(PACK.readings(true));
		for (var level : List.of(BEGINNER, LearningLevel.INTERMEDIATE)) {
			for (var line : learner.examples(level))
				assertTrue(readings.contains(new Reading(line.chinese(), level.speechRate)), line::chinese);
			for (var group : LIBRARY.actions().values()) for (var original : group) {
				var line = learner.core(original, null, level);
				assertTrue(readings.contains(new Reading(line.chinese(), level.speechRate)), line::chinese);
			}
			for (var event : List.of(new Event(PICKUP, "item/minecraft:oak_log", 1),
					new Event(CRAFT, "item/minecraft:oak_planks", 4), new Event(OPEN, "block/minecraft:chest", 1))) {
				var line = learner.event(event, level, VOCABULARY.render(event, 0));
				assertTrue(readings.contains(new Reading(line.chinese(), level.speechRate)), line::chinese);
			}
		}
	}

	@Test void aNormalRecordingNeverSatisfiesSlowPreparationOrViceVersa() throws Exception {
		var normal = new Reading("我捡到了苹果。", SystemVoices.NORMAL_RATE);
		var slow = new Reading(normal.chinese(), BEGINNER.speechRate);
		var readings = List.of(slow, normal);
		assertTrue(PACK.readings(true).containsAll(readings));
		var cache = new SpeechCache(temp);
		var distinct = new byte[PCM.length + 2];
		var speech = new OfflineSpeech(cache, (voice, text, rate) -> {
			assertEquals(slow.rate(), rate);
			return distinct;
		});
		cache.write("Yun", normal.chinese(), PCM);
		assertEquals(List.of(slow), speech.missing("Yun", readings).join());
		assertArrayEquals(distinct, speech.prepareOffline("Yun", slow).join());
		assertTrue(speech.missing("Yun", readings).join().isEmpty());
		assertArrayEquals(PCM, cache.read("Yun", normal.chinese()));
		assertArrayEquals(distinct, cache.read("Yun", slow.chinese(), slow.rate()));
		assertEquals(readings, speech.missing("Han", readings).join());
	}

	@Test void changingLevelDoesNotReuseTheOtherTempoEvenAfterRestart() {
		var normal = new byte[10000];
		var gentle = new byte[12500];
		var speech = new OfflineSpeech(new SpeechCache(temp), (v, s, rate) -> rate == LearningLevel.BEGINNER.speechRate ? gentle : normal);
		var fast = speech.prepare("Yun", "我在游泳。", LearningLevel.INTERMEDIATE.speechRate);
		var slow = speech.prepare("Yun", "我在游泳。", LearningLevel.BEGINNER.speechRate);
		assertArrayEquals(gentle, slow.join());
		assertArrayEquals(normal, fast.join());
		var saved = new OfflineSpeech(new SpeechCache(temp), (v, s, rate) -> { throw new AssertionError("Cache miss"); });
		assertArrayEquals(normal, saved.prepare("Yun", "我在游泳。", LearningLevel.INTERMEDIATE.speechRate).join());
		assertArrayEquals(gentle, saved.prepare("Yun", "我在游泳。", LearningLevel.BEGINNER.speechRate).join());
	}

	@Test void survivalPackCoversRealGameSentencesAndBothParaphrases() {
		var lines = PACK.lines(false);
		var spoken = new HashSet<String>();
		for (Sentence line : lines) assertTrue(spoken.add(line.chinese()));
		assertEquals(122, lines.size() - PACK.lines(true).size());
		assertTrue(PACK.lines(true).stream().allMatch(line -> line.action().generated));
		for (var event : List.of(new Event(Action.BREAK_BLOCK, "block/minecraft:oak_log", 1),
				new Event(Action.PICKUP, "item/minecraft:diamond", 1),
				new Event(Action.PICKUP, "item/minecraft:oak_log", 3),
				new Event(Action.PLACE, "block/minecraft:chest", 1),
				new Event(Action.OPEN, "block/minecraft:chest", 1),
				new Event(Action.FINISH_EATING, "item/minecraft:golden_apple", 1))) {
			for (int i = 0; i < VOCABULARY.variantCount(event); i++) {
				assertTrue(spoken.contains(VOCABULARY.render(event, i).chinese()), event.toString());
			}
		}
		assertTrue(lines.stream().noneMatch(line -> line.action().onDemandSpeech()));
	}

	@Test void newSessionPlaysFromDiskWithoutCallingSynthesizer() throws Exception {
		var calls = new AtomicInteger();
		var cache = new SpeechCache(temp);
		var first = new OfflineSpeech(cache, (voice, text, rate) -> {
			calls.incrementAndGet();
			return PCM;
		});
		String text = "我在挖石头。";
		assertArrayEquals(PCM, first.prepare("Han", text).get(5, TimeUnit.SECONDS));
		var second = new OfflineSpeech(new SpeechCache(temp), (voice, line, rate) -> {
			throw new AssertionError("Unexpected synthesis on second launch");
		});
		assertArrayEquals(PCM, second.prepare("Han", text).get(5, TimeUnit.SECONDS));
		assertNull(second.lookup("Yun", text).join());
		assertNull(second.lookup("Han", "我在开采铁矿。").join());
		assertEquals(1, calls.get());
		assertTrue(cache.file("../../bad", text).normalize().startsWith(temp));
	}

	@Test void personalBatchRetriesOneTimeoutAndResumesFromTheExactRate() throws Exception {
		var line = new Reading("我在挖沙子。", LearningLevel.INTERMEDIATE.speechRate);
		var cache = new SpeechCache(temp);
		var calls = new AtomicInteger();
		OfflineSpeech.Renderer renderer = (voice, text, rate) -> {
			assertEquals("Han", voice);
			assertEquals(line.chinese(), text);
			assertEquals(line.rate(), rate);
			if (calls.getAndIncrement() == 0) throw new java.io.IOException("Test timeout");
			return PCM;
		};
		assertTrue(VoicePackTool.prepareClip(cache, "Han", line, renderer));
		assertFalse(VoicePackTool.prepareClip(cache, "Han", line, renderer));
		assertEquals(2, calls.get());
		assertArrayEquals(PCM, cache.read("Han", line.chinese(), line.rate()));
		assertNull(cache.read("Han", line.chinese(), BEGINNER.speechRate));
	}

	@Test void personalBatchStopsAfterTwoFailuresOrOneInterruption() {
		var line = PACK.readings(true).getFirst();
		var cache = new SpeechCache(temp);
		var calls = new AtomicInteger();
		assertThrows(java.io.IOException.class, () -> VoicePackTool.prepareClip(cache, "Han", line, (v, t, r) -> {
			calls.incrementAndGet();
			throw new java.io.IOException("Persistent failure");
		}));
		assertEquals(2, calls.get());
		assertThrows(InterruptedException.class, () -> VoicePackTool.prepareClip(cache, "Han", line, (v, t, r) -> {
			calls.incrementAndGet();
			throw new InterruptedException();
		}));
		assertEquals(3, calls.get());
		assertNull(cache.read("Han", line.chinese(), line.rate()));
	}

	@Test void truncatedClipRegeneratesAndTransientFailureCanRetry() throws Exception {
		var cache = new SpeechCache(temp);
		cache.write("Han", "苹果", PCM);
		Files.write(cache.file("Han", "苹果"), new byte[64]);
		assertNull(cache.read("Han", "苹果"));
		var calls = new AtomicInteger();
		var speech = new OfflineSpeech(cache, (voice, text, rate) -> {
			if (calls.getAndIncrement() == 0) throw new java.io.IOException("Test interruption");
			return PCM;
		});
		assertNull(speech.prepare("Han", "苹果").join());
		assertArrayEquals(PCM, speech.prepare("Han", "苹果").join());
		assertArrayEquals(PCM, cache.read("Han", "苹果"));
	}

	@Test void offlineWorkDoesNotBlockLiveAudioOrDuplicateSynthesis() throws Exception {
		var line = PACK.readings(true).getFirst();
		var entered = new CountDownLatch(1);
		var release = new CountDownLatch(1);
		var calls = new AtomicInteger();
		var speech = new OfflineSpeech(new SpeechCache(temp), (voice, text, rate) -> {
			if (text.equals(line.chinese())) {
				calls.incrementAndGet();
				entered.countDown();
				release.await(5, TimeUnit.SECONDS);
			}
			return PCM;
		});
		var packClip = speech.prepareOffline("Han", line);
		try {
			assertTrue(entered.await(3, TimeUnit.SECONDS));
			var same = speech.prepare("Han", line.chinese(), line.rate());
			assertArrayEquals(PCM, speech.prepare("Han", "我在游泳。").get(3, TimeUnit.SECONDS));
			release.countDown();
			assertArrayEquals(PCM, same.get(3, TimeUnit.SECONDS));
			assertArrayEquals(PCM, packClip.get(3, TimeUnit.SECONDS));
			assertEquals(1, calls.get());
		} finally {
			release.countDown();
		}
	}

	private void until(PackPreparation pack, BooleanSupplier done) throws Exception {
		for (int i = 0; i < 1000 && !done.getAsBoolean(); i++) {
			pack.tick();
			Thread.sleep(5);
		}
		assertTrue(done.getAsBoolean());
	}

	@Test void pauseAllowsOneInFlightClipAndRestartRecognizesIt() throws Exception {
		var cache = new SpeechCache(temp);
		var calls = new AtomicInteger();
		var speech = new OfflineSpeech(cache, (voice, text, rate) -> { calls.incrementAndGet(); return PCM; });
		var pack = new PackPreparation(speech, PACK);
		pack.select("Han", false);
		until(pack, () -> !pack.checking());
		assertEquals(0, pack.ready());
		pack.start(false);
		pack.tick();
		pack.pause();
		until(pack, () -> pack.ready() == 1);
		assertFalse(pack.running());
		var next = new PackPreparation(speech, PACK);
		next.select("Han", false);
		until(next, () -> !next.checking());
		assertEquals(1, next.ready());
		next.start(false);
		next.tick();
		next.pause();
		until(next, () -> next.ready() == 2);
		assertEquals(2, calls.get());
		next.select("Yun", true);
		until(next, () -> !next.checking());
		assertEquals(122, next.ready());
	}
}
