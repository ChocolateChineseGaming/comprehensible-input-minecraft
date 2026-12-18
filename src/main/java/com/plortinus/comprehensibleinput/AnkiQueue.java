package com.plortinus.comprehensibleinput;

import com.google.gson.Gson;
import com.plortinus.comprehensibleinput.AnkiConnect.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

// All writes run on one worker. The GUI only reads immutable snapshots.
public final class AnkiQueue {
	private static final Gson JSON = new Gson();
	public record State(Target target, boolean enabled, List<AnkiCard> pending) {
		public State {
			pending = List.copyOf(pending);
			if ((enabled || !pending.isEmpty()) && target == null) throw new IllegalArgumentException();
			// A temporary deck choice can lack an ID until Anki creates it. A saved target cannot.
			if (target != null && (blank(target.profile()) || blank(target.modelId()) || target.deck() == null
					|| blank(target.deck().name()) || blank(target.deck().id())))
				throw new IllegalArgumentException("Incomplete Anki destination");
			for (var card : pending) {
				if (card.sentence() == null || card.voice() == null || card.rate() <= 0
						|| (!card.voice().isEmpty() && card.voice().isBlank())
						|| (card.suffix() != null && card.voice().isEmpty()))
					throw new IllegalArgumentException("Incomplete pending card");
			}
		}
		private static boolean blank(String value) { return value == null || value.isBlank(); }
		public boolean contains(String id) {
			return pending.stream().anyMatch(card -> card.sentence().id().equals(id));
		}
	}
	private final Path file;
	private final AnkiConnect api;
	private final OfflineSpeech speech;
	private final Executor worker = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("Mandarin Anki").factory());
	private volatile State state = new State(null, false, List.of());
	private volatile Setup setup;
	private volatile String message = "";
	private volatile boolean busy;
	private boolean unreadable;
	private final Set<String> saved = ConcurrentHashMap.newKeySet();

	public AnkiQueue(Path path, AnkiConnect api) {
		this(path, api, null);
	}

	public AnkiQueue(Path path, AnkiConnect api, OfflineSpeech speech) {
		this.speech = speech;
		this.file = path;
		this.api = api;
		if (Files.exists(file)) {
			try {
				var loaded = Objects.requireNonNull(JSON.fromJson(Files.readString(file), State.class));
				// Decode once when loading, never on every queue update.
				for (var card : loaded.pending) {
					var audio = card.audio();
					if (audio != null && (State.blank(audio.filename()) || State.blank(audio.base64())
							|| Base64.getDecoder().decode(audio.base64()).length == 0))
						throw new IllegalArgumentException("Incomplete pending audio");
				}
				state = loaded;
			} catch (Exception e) {
				state = new State(null, false, List.of());
				unreadable = true;
				message = "disk";
			}
		}
	}

	public State state() { return state; }
	public Setup setup() { return setup; }
	public boolean busy() { return busy; }
	public String message() { return message; }
	public boolean saved(String id) { return saved.contains(id); }

	private void persist(State next) throws Problem {
		try {
			Files.createDirectories(file.getParent());
			Path temp = Files.createTempFile(file.getParent(), "anki-", ".tmp");
			try {
				Files.writeString(temp, JSON.toJson(next));
				Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} finally {
				Files.deleteIfExists(temp);
			}
			state = next;
		} catch (IOException e) {
			throw new Problem("disk");
		}
	}

	private synchronized void submit(Callable<String> action) {
		if (busy || unreadable) return;
		busy = true;
		message = "working";
		worker.execute(() -> {
			try {
				message = action.call();
			} catch (Problem e) {
				message = e.code;
			} catch (IOException e) {
				message = "offline";
			} catch (Exception e) {
				message = "unsupported";
			} finally {
				busy = false;
			}
		});
	}

	public void inspect() {
		submit(() -> {
			setup = null;
			setup = api.inspect();
			return "connected";
		});
	}

	public void configure(Setup selection, Deck deck) {
		submit(() -> {
			if (setup != selection || !selection.decks().contains(deck)) throw new Problem("destination");
			if (!state.pending.isEmpty() && (!state.target.profile().equals(selection.profile())
					|| !state.target.deck().equals(deck))) throw new Problem("bound");
			var target = api.configure(selection.profile(), deck);
			if (!state.pending.isEmpty() && !target.equals(state.target)) throw new Problem("bound");
			persist(new State(target, true, state.pending));
			setup = null;
			saved.clear();
			return "ready";
		});
	}

	public void enable(boolean enabled) {
		submit(() -> {
			persist(new State(state.target, enabled, state.pending));
			setup = null;
			return enabled ? "ready" : "disabled";
		});
	}

	private void replace(AnkiCard card, boolean remove) throws Problem {
		var items = new ArrayList<>(state.pending);
		items.removeIf(c -> c.sentence().id().equals(card.sentence().id()));
		if (!remove) items.add(card);
		persist(new State(state.target, state.enabled, items));
	}

	public void enqueue(AnkiCard card, byte[] cached) {
		submit(() -> {
			if (!state.enabled) return "disabled";
			if (state.contains(card.sentence().id())) return "pending";
			if (state.pending.size() >= 100) return "full";
			replace(card, false);
			return send(card, cached);
		});
	}

	private String send(AnkiCard card, byte[] cached) throws Exception {
		if (card.audio() == null && !card.voice().isEmpty()) {
			try {
				// Retry an older query card only with matching audio. Keep it
				// pending if this device cannot supply the requested Mandarin voice.
				if (PackagedSpeech.retiredClip(card)) {
					String local = SystemVoices.installed().stream().findFirst()
							.orElseThrow(() -> new IOException("Voice unavailable"));
					card = new AnkiCard(card.sentence(), local, null, null, card.rate());
				}
				if (speech != null && cached == null && card.suffix() == null) {
					cached = speech.lookup(card.voice(), card.sentence().chinese(), card.rate()).get();
					if (cached == null) {
						if (!SystemVoices.installed().contains(card.voice())) throw new IOException("Voice unavailable");
						cached = speech.prepare(card.voice(), card.sentence().chinese(), card.rate()).get();
						if (cached == null) throw new IOException("Speech unavailable");
					}
				}
				card = card.withAudio(cached);
			} catch (Exception e) {
				throw new Problem("audio");
			}
			replace(card, false);
		}
		boolean created = api.export(state.target, card);
		replace(card, true);
		saved.add(card.sentence().id());
		return created ? "added" : "exists";
	}

	public void retry(AnkiCard card) {
		submit(() -> {
			if (!state.enabled) return "disabled";
			if (!state.pending.contains(card)) return "missing";
			return send(card, null);
		});
	}

	public void discard(AnkiCard card) {
		submit(() -> {
			if (!state.pending.contains(card)) return "missing";
			replace(card, true);
			return "discarded";
		});
	}
}
