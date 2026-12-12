package com.plortinus.comprehensibleinput;

import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Development helper. Only the curated pack can enter a personal build, never arbitrary cached audio.
public final class VoicePackTool {
	public static void main(String[] args) throws Exception {
		var cache = new SpeechCache(Path.of("run/config/comprehensible-input/speech"));
		var pack = new VoicePack(SentenceLibrary.load(), new Vocabulary());
		boolean prepare = args.length > 0 && args[0].equals("prepare");
		var voices = List.of("Han (Premium)", "Yun (Premium)");
		if (prepare && !SystemVoices.installed().containsAll(voices)) throw new IllegalStateException("Install both voices first");
		var manifest = new LinkedHashMap<String, Map<String, String>>();
		for (String voice : voices) {
			var paths = new LinkedHashMap<String, String>();
			for (var line : pack.lines(voice.equals("Yun (Premium)"))) {
				String text = line.chinese();
				if (prepare && cache.read(voice, text) == null) {
					cache.write(voice, text, SystemVoices.render(voice, text));
				}
				paths.put(text, cache.file(voice, text).toString());
			}
			manifest.put(voice, paths);
			System.out.println(voice + " • " + paths.size() + " local recordings");
		}
		Files.writeString(Path.of("build/voice-manifest.json"), new Gson().toJson(manifest));
	}
}
