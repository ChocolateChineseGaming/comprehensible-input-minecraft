package com.plortinus.comprehensibleinput;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

// Optional, personal offline JAR. Identical Mandarin text shares one sound event per voice.
public final class PackagedSpeech {
	private static final Map<String, Map<String, String>> PACKS = load();

	private static Map<String, Map<String, String>> load() {
		var stream = PackagedSpeech.class.getResourceAsStream("/assets/comprehensible-input/offline.json");
		if (stream == null) return Map.of();
		try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
			return new Gson().fromJson(reader, new TypeToken<Map<String, Map<String, String>>>() {});
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	public static Set<String> voices() { return PACKS.keySet(); }

	public static String recording(String voice, String text) {
		return PACKS.getOrDefault(voice, Map.of()).get(text);
	}

	public static String soundId(String sentenceId, String suffix) {
		return suffix.startsWith("pack_") ? suffix : sentenceId + suffix;
	}
}
