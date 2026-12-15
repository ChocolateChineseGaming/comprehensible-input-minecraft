package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.VoicePack.Reading;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import org.slf4j.LoggerFactory;

/** Local recordings shared by gameplay, voice preview, offline preparation and Anki. */
public final class OfflineSpeech {
	@FunctionalInterface
	interface Renderer {
		byte[] render(String voice, String text, int rate) throws Exception;
	}

	private record Key(String voice, String text, int rate) {}
	private final SpeechCache cache;
	private final Renderer renderer;
	private final Executor io = Executors.newFixedThreadPool(2, Thread.ofPlatform().daemon().name("Mandarin files-", 0).factory());
	private final Executor live = Executors.newFixedThreadPool(2, Thread.ofPlatform().daemon().name("Mandarin speech-", 0).factory());
	private final Executor background = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("Mandarin offline").factory());
	private final Map<Key, byte[]> memory = new LinkedHashMap<>(192, 0.75f, true);
	private final Map<Key, CompletableFuture<byte[]>> active = new HashMap<>();

	public OfflineSpeech(SpeechCache cache) {
		this(cache, SystemVoices::render);
	}

	OfflineSpeech(SpeechCache cache, Renderer renderer) {
		this.cache = cache;
		this.renderer = renderer;
	}

	private synchronized void remember(Key key, byte[] pcm) {
		memory.put(key, pcm);
		if (memory.size() > 192) memory.remove(memory.keySet().iterator().next());
	}

	public CompletableFuture<byte[]> lookup(String voice, String text) {
		return lookup(voice, text, SystemVoices.NORMAL_RATE);
	}

	public synchronized CompletableFuture<byte[]> lookup(String voice, String text, int rate) {
		var key = new Key(voice, text, rate);
		var pcm = memory.get(key);
		if (pcm != null) return CompletableFuture.completedFuture(pcm);
		return CompletableFuture.supplyAsync(() -> {
			byte[] saved = cache.read(voice, text, rate);
			if (saved != null) remember(key, saved);
			return saved;
		}, io);
	}

	public CompletableFuture<byte[]> prepare(String voice, String text) {
		return prepare(voice, text, SystemVoices.NORMAL_RATE);
	}

	public CompletableFuture<byte[]> prepare(String voice, String text, int rate) {
		return lookup(voice, text, rate).thenCompose(pcm -> pcm == null
				? synthesize(new Key(voice, text, rate), false) : CompletableFuture.completedFuture(pcm));
	}

	CompletableFuture<List<Reading>> missing(String voice, List<Reading> lines) {
		return CompletableFuture.supplyAsync(() -> lines.stream()
				.filter(line -> PackagedSpeech.recording(voice, line.chinese(), line.rate()) == null
						&& cache.read(voice, line.chinese(), line.rate()) == null).toList(), io);
	}

	// Explicit preparation runs one synthesis at a time, independently of live requests.
	public CompletableFuture<byte[]> prepareOffline(String voice, Reading line) {
		var key = new Key(voice, line.chinese(), line.rate());
		return CompletableFuture.supplyAsync(() -> cache.read(voice, line.chinese(), line.rate()), io)
				.thenCompose(pcm -> pcm == null ? synthesize(key, true) : CompletableFuture.completedFuture(pcm));
	}

	private synchronized CompletableFuture<byte[]> synthesize(Key key, boolean offline) {
		var current = active.get(key);
		if (current != null) return current;
		var future = CompletableFuture.supplyAsync(() -> {
			try {
				// Another request could have written the file while this job was waiting.
				byte[] saved = cache.read(key.voice, key.text, key.rate);
				if (saved != null) return saved;
				byte[] pcm = renderer.render(key.voice, key.text, key.rate);
				try {
					cache.write(key.voice, key.text, pcm, key.rate);
				} catch (IOException e) {
					if (offline) throw e;
					LoggerFactory.getLogger(OfflineSpeech.class).warn("Cannot persist speech, using memory", e);
				}
				return pcm;
			} catch (Exception e) {
				if (e instanceof InterruptedException) Thread.currentThread().interrupt();
				LoggerFactory.getLogger(OfflineSpeech.class).warn("Cannot prepare speech for {}", key.voice, e);
				return null;
			}
		}, offline ? background : live);
		active.put(key, future);
		return future.whenComplete((pcm, error) -> {
			synchronized (this) {
				if (pcm != null && !offline) remember(key, pcm);
				active.remove(key, future);
			}
		});
	}
}
