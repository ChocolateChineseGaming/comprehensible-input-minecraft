package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import java.util.List;
import java.util.concurrent.CompletableFuture;

// Driven by client ticks, including while a menu is open. One background synthesis at a time.
public final class PackPreparation {
	private final OfflineSpeech speech;
	private final VoicePack pack;
	private String voice;
	private List<Sentence> missing = List.of();
	private CompletableFuture<List<Sentence>> scan;
	private CompletableFuture<byte[]> pending;
	private int next, failed;
	private boolean running;

	public PackPreparation(OfflineSpeech speech, VoicePack pack) {
		this.speech = speech;
		this.pack = pack;
	}

	public int total() { return pack.size(); }
	public int ready() { return checking() || voice == null ? 0 : total() - missing.size() + next - failed; }
	public int failed() { return failed; }
	public boolean checking() { return scan != null; }
	public boolean running() { return running; }
	public boolean complete() { return ready() == total(); }
	public String voice() { return voice; }

	public void pause() { running = false; }

	public void select(String name, boolean bundledCore) {
		if (name.equals(voice) && (running || checking())) return;
		voice = name;
		running = false;
		next = failed = 0;
		pending = null;
		scan = speech.missing(name, pack.lines(bundledCore));
	}

	public void start(boolean bundledCore) {
		if (failed > 0) select(voice, bundledCore);
		if (!complete()) running = true;
	}

	public void tick() {
		if (scan != null) {
			if (!scan.isDone()) return;
			missing = scan.join();
			scan = null;
			if (missing.isEmpty()) running = false;
		}
		if (pending != null && pending.isDone()) {
			if (pending.isCompletedExceptionally() || pending.getNow(null) == null) failed++;
			pending = null;
			next++;
			if (next == missing.size() || failed >= 3) running = false;
		}
		if (running && pending == null) pending = speech.prepareOffline(voice, missing.get(next));
	}
}
