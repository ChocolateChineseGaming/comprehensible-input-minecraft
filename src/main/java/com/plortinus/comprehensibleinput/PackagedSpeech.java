package com.plortinus.comprehensibleinput;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

// Offline narration. Identical text shares one sound event per voice and rate.
public final class PackagedSpeech {
	public static final String PUBLIC_NARRATOR = "Mandarin (Offline)";
	private static final Map<String, Map<String, String>> PACKS = load(SystemVoices.NORMAL_RATE);
	private static final Map<String, Map<String, String>> BEGINNER = load(LearningLevel.BEGINNER.speechRate);
	private static final Map<String, Map<String, String>> INTERMEDIATE = load(LearningLevel.INTERMEDIATE.speechRate);

	private static Map<String, Map<String, String>> load(int rate) {
		String file = rate == SystemVoices.NORMAL_RATE ? "offline.json" : "offline-" + rate + ".json";
		var stream = PackagedSpeech.class.getResourceAsStream("/assets/comprehensible-input/" + file);
		if (stream == null) return Map.of();
		try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
			return new Gson().fromJson(reader, new TypeToken<Map<String, Map<String, String>>>() {});
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	public static Set<String> voices() { return PACKS.keySet(); }

	public static boolean portable() { return PACKS.containsKey(PUBLIC_NARRATOR); }

	public static String recording(String voice, String text) {
		return recording(voice, text, SystemVoices.NORMAL_RATE);
	}

	public static String recording(String voice, String text, int rate) {
		if (rate == LearningLevel.BEGINNER.speechRate) return BEGINNER.getOrDefault(voice, Map.of()).get(text);
		if (rate == LearningLevel.INTERMEDIATE.speechRate) return INTERMEDIATE.getOrDefault(voice, Map.of()).get(text);
		return rate == SystemVoices.NORMAL_RATE ? PACKS.getOrDefault(voice, Map.of()).get(text) : null;
	}

	/** Keep the text and rate of a saved query if its old clip has been retired. */
	static boolean retiredClip(AnkiCard card) {
		var line = card.sentence();
		return portable() && PUBLIC_NARRATOR.equals(card.voice()) && card.audio() == null
				&& card.suffix() != null && card.suffix().startsWith("pack_")
				&& line.action().onDemandSpeech()
				&& recording(PUBLIC_NARRATOR, line.chinese(), card.rate()) == null;
	}

	/** Pre-rate text-only saves default to normal speed. Use the original level when known. */
	public static int historyRate(AnkiCard card, LearningLevel level) {
		return card.voice().isEmpty() && card.suffix() == null && card.audio() == null
				&& card.rate() == SystemVoices.NORMAL_RATE ? level.speechRate : card.rate();
	}

	/** Resolve audio on demand without overwriting the original History entry. */
	public static AnkiCard forHistory(AnkiCard card, LearningLevel level) {
		if (retiredClip(card)) return new AnkiCard(card.sentence(), "", null, null, card.rate());
		if (!portable() || !card.voice().isEmpty() || card.audio() != null || card.suffix() != null) return card;
		for (int rate : new int[]{historyRate(card, level), level.speechRate, card.rate(),
				LearningLevel.BEGINNER.speechRate, LearningLevel.INTERMEDIATE.speechRate, SystemVoices.NORMAL_RATE}) {
			String asset = recording(PUBLIC_NARRATOR, card.sentence().chinese(), rate);
			if (asset != null) return new AnkiCard(card.sentence(), PUBLIC_NARRATOR, asset, null, rate);
		}
		return card;
	}

	public static String soundId(String sentenceId, String suffix) {
		return suffix.startsWith("pack_") ? suffix : sentenceId + suffix;
	}
}
