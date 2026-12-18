package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.AnkiCard;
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

record Voice(String name, String bundledSuffix, int rate) {
	Voice(String name, String bundledSuffix) { this(name, bundledSuffix, SystemVoices.NORMAL_RATE); }

	Voice(AnkiCard card) { this(card.voice(), card.suffix(), card.rate()); }

	private static final Logger LOGGER = LoggerFactory.getLogger(Voice.class);
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("comprehensible-input-voice.txt");
	static final boolean PORTABLE = PackagedSpeech.portable();
	private static final boolean PERSONAL = Voice.class.getResource("/assets/comprehensible-input/sounds/axe_log_0.ogg") != null;
	static final List<Voice> FALLBACK = PORTABLE ? List.of(new Voice(PackagedSpeech.PUBLIC_NARRATOR, null))
			: !PERSONAL ? List.of(new Voice("Captions only", null))
			: List.of(new Voice(SystemVoices.DEFAULT_VOICE, ""),
			new Voice("Binbin (Enhanced)", "_binbin"), new Voice("Tingting", "_tingting"));

	static CompletableFuture<List<Voice>> discover() {
		return CompletableFuture.supplyAsync(() -> {
			try {
				// Only the first installed Mandarin voice is used for missing recordings.
				// Do not expose it in the packaged narrator's menu or change the selection.
				if (PORTABLE) return SystemVoices.installed().stream().limit(1)
						.map(name -> new Voice(name, null)).toList();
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
		if (rate != SystemVoices.NORMAL_RATE) return this;
		String asset = PackagedSpeech.recording(name, line.chinese());
		if (asset != null) return new Voice(name, asset);
		return line.coreAudio() ? this : new Voice(name, null);
	}

	Voice atRate(Sentence line, int requestedRate) {
		return new Voice(name, PackagedSpeech.recording(name, line.chinese(), requestedRate), requestedRate);
	}

	static Voice load(List<Voice> voices) {
		if (Files.exists(FILE)) {
			try {
				String value = Files.readString(FILE).strip();
				String saved = switch (value) {
					case "yun" -> SystemVoices.DEFAULT_VOICE;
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
		// On a Mac without the Yun system voice, the complete offline narrator
		// can appear after the installed voices. Prefer it on a fresh profile.
		return voices.stream().filter(v -> v.name.equals(SystemVoices.DEFAULT_VOICE))
				.findFirst().orElseGet(voices::getFirst);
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
