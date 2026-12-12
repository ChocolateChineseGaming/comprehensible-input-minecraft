package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.PackagedSpeech;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.SystemVoices;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;

record Voice(String name, String bundledSuffix) {
	private static final Logger LOGGER = LoggerFactory.getLogger(Voice.class);
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("comprehensible-input-voice.txt");
	static final List<Voice> FALLBACK = List.of(new Voice("Yun (Premium)", ""),
			new Voice("Binbin (Enhanced)", "_binbin"), new Voice("Tingting", "_tingting"));

	static CompletableFuture<List<Voice>> discover() {
		return CompletableFuture.supplyAsync(() -> {
			try {
				// Reuse existing recordings for matching voices instead of spawning a process per sentence.
				return SystemVoices.installed().stream().map(name -> FALLBACK.stream()
						.filter(v -> v.name.equals(name)).findFirst().orElseGet(() -> new Voice(name, null))).toList();
			} catch (Exception e) {
				LOGGER.warn("Could not list system voices", e);
				return List.<Voice>of();
			}
		});
	}

	Voice forLine(Sentence line) {
		String asset = PackagedSpeech.recording(name, line.chinese());
		if (asset != null) return new Voice(name, asset);
		return line.action().generated ? new Voice(name, null) : this;
	}

	static Voice load(List<Voice> voices) {
		if (Files.exists(FILE)) {
			try {
				String value = Files.readString(FILE).strip();
				String saved = switch (value) {
					case "yun" -> "Yun (Premium)";
					case "binbin" -> "Binbin (Enhanced)";
					case "tingting" -> "Tingting";
					default -> value;
				};
				for (Voice voice : voices) {
					if (voice.name.equals(saved)) return voice;
				}
			} catch (IOException e) {
				LOGGER.warn("Could not read voice preference", e);
			}
		}
		return voices.getFirst();
	}

	boolean save() {
		try {
			Files.writeString(FILE, name);
			return true;
		} catch (IOException e) {
			LOGGER.warn("Could not save voice preference", e);
			return false;
		}
	}
}
