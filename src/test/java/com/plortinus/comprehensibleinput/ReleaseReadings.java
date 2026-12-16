package com.plortinus.comprehensibleinput;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.plortinus.comprehensibleinput.VoicePack.Reading;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;

/** Export curated text and pinyin only. Never read a player's cache, history or recordings. */
public final class ReleaseReadings {
	private record Clip(String text, int rate, List<String> pinyin) {}

	static LinkedHashMap<Reading, List<String>> collect(SentenceLibrary library, Vocabulary vocabulary) {
		var readings = new LinkedHashMap<Reading, List<String>>();
		var pack = new VoicePack(library, vocabulary, LearningLevel.BEGINNER, readings);
		new VoicePack(library, vocabulary, LearningLevel.INTERMEDIATE, readings);
		for (var line : pack.lines(false)) {
			readings.put(new Reading(line.chinese(), SystemVoices.NORMAL_RATE), line.pinyin());
		}
		// Older sentences are available for replay only and predate the graded pinyin.
		for (var reading : pack.readings(false)) readings.putIfAbsent(reading, List.of());
		// Old History and Anki records reference the precise wording and speed they heard.
		// These clips are never offered to the live sentence selector.
		for (var clip : Vocabulary.read("replay", new TypeToken<List<Clip>>() {})) {
			var reading = new Reading(clip.text(), clip.rate());
			var existing = readings.putIfAbsent(reading, clip.pinyin());
			if (existing != null && !existing.equals(clip.pinyin()))
				throw new IllegalStateException("Conflicting replay pronunciation for " + reading);
		}
		return readings;
	}

	public static void main(String[] args) throws Exception {
		var library = SentenceLibrary.load();
		var vocabulary = new Vocabulary();
		var readings = collect(library, vocabulary);
		var clips = readings.entrySet().stream().map(e ->
				new Clip(e.getKey().chinese(), e.getKey().rate(), e.getValue())).toList();
		Files.writeString(Path.of("build/release-readings.json"), new Gson().toJson(clips));
		System.out.println("Exported " + clips.size() + " public readings");
		SerenaReadings.export(library, vocabulary);
	}
}
