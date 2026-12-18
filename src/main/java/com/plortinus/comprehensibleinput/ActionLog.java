package com.plortinus.comprehensibleinput;

import com.google.gson.Gson;
import com.plortinus.comprehensibleinput.LearnerNarration.Observation;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import org.slf4j.LoggerFactory;

/** Local, chronological occurrences. A later update to an occurrence never reorders it. */
public final class ActionLog implements AutoCloseable {
	public enum Status { SHOWN, INTERRUPTED, REPLACED, QUIET, MANUAL }
	public enum Filter { ALL, INTERRUPTED, QUIET }

	public record Entry(long id, long time, AnkiCard card, Observation observation, Status status, LearningLevel level) {
		public Entry {
			Objects.requireNonNull(status);
			Objects.requireNonNull(card.sentence());
			Objects.requireNonNull(card.voice());
			if (observation != null) {
				Objects.requireNonNull(observation.original());
				var source = observation.source();
				if (source != null) {
					Objects.requireNonNull(source.action());
					Objects.requireNonNull(source.object());
				}
			}
			// Keep the wording, voice and rate. Audio belongs in the speech cache.
			if (card.audio() != null || id < 1) throw new IllegalArgumentException("Invalid action log entry");
		}

		// Old entries only have the saved voice rate. New ones also keep the actual
		// lesson level, even when a missing recording required a different voice.
		public boolean beginner() {
			return level == null ? card.rate() == LearningLevel.BEGINNER.speechRate : level == LearningLevel.BEGINNER;
		}

		private boolean matches(Filter filter, String query) {
			boolean include = switch (filter) {
				case ALL -> true;
				case INTERRUPTED -> status == Status.INTERRUPTED || status == Status.REPLACED;
				case QUIET -> status == Status.QUIET;
			};
			if (!include || query.isEmpty()) return include;
			var line = card.sentence();
			return line.chinese().contains(query) || normalize(line.english()).contains(query)
					|| normalize(String.join("", line.pinyin())).contains(query)
					|| (line.detail() != null && normalize(line.detail()).contains(query));
		}
	}

	static final int LIMIT = 500;
	private static final Gson JSON = new Gson();
	private static final Pattern SPACES_AND_TONES = Pattern.compile("[\\s\\p{M}]+");
	private final LinkedHashMap<Long, Entry> entries = new LinkedHashMap<>();
	private final ExecutorService writer = Executors.newSingleThreadExecutor(
			Thread.ofPlatform().daemon().name("Mandarin history").factory());
	private final Path file;
	private boolean loaded;
	private int lines;
	private long serial;
	private volatile boolean failed;

	public ActionLog(Path file) {
		this.file = file.toAbsolutePath();
		if (Files.notExists(file)) return;
		try (var reader = Files.newBufferedReader(file)) {
			String row;
			while ((row = reader.readLine()) != null) {
				if (row.isBlank()) continue;
				try {
					insert(Objects.requireNonNull(JSON.fromJson(row, Entry.class)));
				} catch (RuntimeException e) {
					// Keep valid rows accessible and never overwrite a damaged or newer file.
					fail(e);
				}
			}
			// Start the next session with one complete line per retained occurrence.
			// This also repairs a missing final newline before subsequent appends.
			loaded = !entries.isEmpty();
		} catch (IOException e) {
			fail(e);
		}
	}

	private static String normalize(String text) {
		return SPACES_AND_TONES.matcher(Normalizer.normalize(text, Normalizer.Form.NFD))
				.replaceAll("").toLowerCase(Locale.ROOT);
	}

	public List<Entry> find(Filter filter, String text) {
		String query = normalize(text);
		return entries.reversed().values().stream().filter(e -> e.matches(filter, query)).toList();
	}

	public boolean failed() { return failed; }

	public Entry entry(long id) { return entries.get(id); }

	public long add(AnkiCard card, Observation observation, Status status) {
		return add(card, observation, status, null);
	}

	public long add(AnkiCard card, Observation observation, Status status, LearningLevel level) {
		var entry = new Entry(++serial, System.currentTimeMillis(), card, observation, status, level);
		put(entry);
		return entry.id();
	}

	public void status(long id, Status status) {
		var old = entries.get(id);
		if (old != null && old.status() != status) put(new Entry(id, old.time(), old.card(), old.observation(), status, old.level()));
	}

	public void updateVoice(long id, AnkiCard card) {
		var old = entries.get(id);
		if (old != null && old.card().sentence().equals(card.sentence()))
			put(new Entry(id, old.time(), card, old.observation(), old.status(), old.level()));
	}

	private void insert(Entry entry) {
		serial = Math.max(serial, entry.id());
		entries.put(entry.id(), entry);
		if (entries.size() > LIMIT) entries.pollFirstEntry();
	}

	// All mutations are on the client thread. Only immutable entries cross to the writer.
	private void put(Entry entry) {
		insert(entry);
		if (failed) return;
		boolean compact = loaded || ++lines >= 2 * LIMIT;
		loaded = false;
		var snapshot = compact ? List.copyOf(entries.values()) : null;
		if (compact) lines = snapshot.size();
		writer.execute(() -> {
			if (failed) return;
			try {
				Files.createDirectories(file.getParent());
				if (snapshot != null) compact(snapshot);
				else Files.writeString(file, JSON.toJson(entry) + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
			} catch (IOException e) {
				fail(e);
			}
		});
	}

	private void compact(List<Entry> snapshot) throws IOException {
		var temp = Files.createTempFile(file.getParent(), "history-", ".tmp");
		try {
			try (var out = Files.newBufferedWriter(temp)) {
				for (Entry entry : snapshot) {
					out.write(JSON.toJson(entry));
					out.newLine();
				}
			}
			try {
				Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	private void fail(Exception e) {
		if (!failed) LoggerFactory.getLogger(ActionLog.class).warn("Cannot persist Mandarin action history at {}", file, e);
		failed = true;
	}

	@Override
	public void close() { writer.close(); }
}
