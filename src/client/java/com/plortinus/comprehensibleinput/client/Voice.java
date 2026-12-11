package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.SystemVoices;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;

record Voice(String name, String bundledSound) {
	private static final Logger LOGGER = LoggerFactory.getLogger(Voice.class);
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("comprehensible-input-voice.txt");
	static final List<Voice> FALLBACK = List.of(new Voice("Yun (Premium)", "chopping"),
			new Voice("Binbin (Enhanced)", "chopping_binbin"), new Voice("Tingting", "chopping_tingting"));

	static CompletableFuture<List<Voice>> discover() {
		return CompletableFuture.supplyAsync(() -> {
			try {
				return SystemVoices.installed().stream().map(name -> new Voice(name, null)).toList();
			} catch (Exception e) {
				LOGGER.warn("Could not list system voices", e);
				return List.<Voice>of();
			}
		});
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
