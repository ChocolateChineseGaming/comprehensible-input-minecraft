package com.plortinus.comprehensibleinput;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.HexFormat;
import javax.sound.sampled.*;

public final class SpeechCache {
	private final Path root;
	private static final AudioFormat FORMAT = new AudioFormat(22050, 16, 1, true, false);

	public SpeechCache(Path root) { this.root = root; }

	private static String hash(String value) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException e) {
			throw new AssertionError(e);
		}
	}

	Path file(String voice, String text) {
		return file(voice, text, SystemVoices.NORMAL_RATE);
	}

	Path file(String voice, String text, int rate) {
		return root.resolve(hash(voice)).resolve(hash("say-" + rate + "-22050-v1\n" + text) + ".wav");
	}

	public byte[] read(String voice, String text) {
		return read(voice, text, SystemVoices.NORMAL_RATE);
	}

	byte[] read(String voice, String text, int rate) {
		var path = file(voice, text, rate);
		try {
			if (!Files.isRegularFile(path) || Files.size(path) > 2_000_000) return null;
			try (var audio = AudioSystem.getAudioInputStream(path.toFile())) {
				if (!audio.getFormat().matches(FORMAT) || audio.getFrameLength() < 2205) return null;
				byte[] pcm = audio.readAllBytes();
				return pcm.length == audio.getFrameLength() * 2 ? pcm : null;
			}
		} catch (IOException | UnsupportedAudioFileException | IllegalArgumentException e) {
			return null;
		}
	}

	public void write(String voice, String text, byte[] pcm) throws IOException {
		write(voice, text, pcm, SystemVoices.NORMAL_RATE);
	}

	void write(String voice, String text, byte[] pcm, int rate) throws IOException {
		if (pcm.length < 4410 || pcm.length % 2 != 0) throw new IOException("Incomplete voice recording");
		var path = file(voice, text, rate);
		Files.createDirectories(path.getParent());
		var temp = Files.createTempFile(path.getParent(), "clip-", ".tmp");
		try {
			try (var audio = new AudioInputStream(new ByteArrayInputStream(pcm), FORMAT, pcm.length / 2)) {
				AudioSystem.write(audio, AudioFileFormat.Type.WAVE, temp.toFile());
			}
			try {
				Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(temp);
		}
	}
}
