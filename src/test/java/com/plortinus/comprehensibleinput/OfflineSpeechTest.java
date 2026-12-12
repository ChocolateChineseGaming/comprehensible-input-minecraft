package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class OfflineSpeechTest {
	@TempDir Path temp;
	private static final byte[] PCM = new byte[22050];
	private static final SentenceLibrary LIBRARY = SentenceLibrary.load();
	private static final Vocabulary VOCABULARY = new Vocabulary();
	private static final VoicePack PACK = new VoicePack(LIBRARY, VOCABULARY);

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
				new Event(Action.FINISH_EATING, "item/minecraft:golden_apple", 1),
				new Event(Action.LOOK, "entity/minecraft:cow", 1))) {
			for (int i = 0; i < VOCABULARY.variantCount(event); i++) {
				assertTrue(spoken.contains(VOCABULARY.render(event, i).chinese()), event.toString());
			}
		}
	}

	@Test void newSessionPlaysFromDiskWithoutCallingSynthesizer() throws Exception {
		var calls = new AtomicInteger();
		var cache = new SpeechCache(temp);
		var first = new OfflineSpeech(cache, (voice, text) -> {
			calls.incrementAndGet();
			return PCM;
		});
		String text = "我在挖石头。";
		assertArrayEquals(PCM, first.prepare("Han", text).get(5, TimeUnit.SECONDS));
		var second = new OfflineSpeech(new SpeechCache(temp), (voice, line) -> {
			throw new AssertionError("Unexpected synthesis on second launch");
		});
		assertArrayEquals(PCM, second.prepare("Han", text).get(5, TimeUnit.SECONDS));
		assertNull(second.lookup("Yun", text).join());
		assertNull(second.lookup("Han", "我在开采铁矿。").join());
		assertEquals(1, calls.get());
		assertTrue(cache.file("../../bad", text).normalize().startsWith(temp));
	}

	@Test void truncatedClipRegeneratesAndTransientFailureCanRetry() throws Exception {
		var cache = new SpeechCache(temp);
		cache.write("Han", "苹果", PCM);
		Files.write(cache.file("Han", "苹果"), new byte[64]);
		assertNull(cache.read("Han", "苹果"));
		var calls = new AtomicInteger();
		var speech = new OfflineSpeech(cache, (voice, text) -> {
			if (calls.getAndIncrement() == 0) throw new java.io.IOException("Test interruption");
			return PCM;
		});
		assertNull(speech.prepare("Han", "苹果").join());
		assertArrayEquals(PCM, speech.prepare("Han", "苹果").join());
		assertArrayEquals(PCM, cache.read("Han", "苹果"));
	}

	@Test void offlineWorkDoesNotBlockLiveAudioOrDuplicateSynthesis() throws Exception {
		var line = PACK.lines(true).getFirst();
		var entered = new CountDownLatch(1);
		var release = new CountDownLatch(1);
		var calls = new AtomicInteger();
		var speech = new OfflineSpeech(new SpeechCache(temp), (voice, text) -> {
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
			var same = speech.prepare("Han", line.chinese());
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
		var speech = new OfflineSpeech(cache, (voice, text) -> { calls.incrementAndGet(); return PCM; });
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
