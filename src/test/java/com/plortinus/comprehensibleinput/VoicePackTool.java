package com.plortinus.comprehensibleinput;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

// Development helper. Only the curated pack can enter a personal build, never arbitrary cached audio.
public final class VoicePackTool {
	private record Manifest(int normalRate, int beginnerRate, int intermediateRate, Map<String, Map<Integer, Map<String, String>>> voices) {}

	// A single service timeout should not abort a long offline batch. Never retry
	// an interruption or a failed cache write. Live playback has its own timing.
	static boolean prepareClip(SpeechCache cache, String voice, VoicePack.Reading line, OfflineSpeech.Renderer renderer)
			throws Exception {
		if (cache.read(voice, line.chinese(), line.rate()) != null) return false;
		byte[] audio;
		try {
			audio = renderer.render(voice, line.chinese(), line.rate());
		} catch (IOException first) {
			System.err.println("Retrying offline speech once after " + first.getMessage());
			audio = renderer.render(voice, line.chinese(), line.rate());
		}
		cache.write(voice, line.chinese(), audio, line.rate());
		return true;
	}

	public static void main(String[] args) throws Exception {
		var cache = new SpeechCache(Path.of("run/config/comprehensible-input/speech"));
		var pack = new VoicePack(SentenceLibrary.load(), new Vocabulary());
		boolean prepare = args.length > 0 && args[0].equals("prepare");
		String voice = SystemVoices.DEFAULT_VOICE;
		if (prepare && !SystemVoices.installed().contains(voice)) throw new IllegalStateException("Install " + voice + " first");
		var paths = new LinkedHashMap<Integer, Map<String, String>>();
		var manifest = new Manifest(SystemVoices.NORMAL_RATE, LearningLevel.BEGINNER.speechRate,
				LearningLevel.INTERMEDIATE.speechRate, Map.of(voice, paths));
		int created = 0;
		// The default voice already ships with the core sentences at normal speed.
		for (var line : pack.readings(true)) {
			String text = line.chinese();
			if (prepare && prepareClip(cache, voice, line, SystemVoices::render)) {
				if (++created % 100 == 0) System.out.println(voice + " • prepared " + created);
			}
			paths.computeIfAbsent(line.rate(), rate -> new LinkedHashMap<>())
					.put(text, cache.file(voice, text, line.rate()).toString());
		}
		paths.forEach((rate, files) -> System.out.println(voice + " • rate " + rate + " • " + files.size() + " local recordings"));
		Files.writeString(Path.of("build/voice-manifest.json"), new Gson().toJson(manifest));
	}
}
