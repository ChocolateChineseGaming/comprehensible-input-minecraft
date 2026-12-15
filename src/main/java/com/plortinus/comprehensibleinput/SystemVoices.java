package com.plortinus.comprehensibleinput;

import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

public final class SystemVoices {
	public static final String DEFAULT_VOICE = "Yun (Premium)";
	public static final int NORMAL_RATE = 150;
	private static final Pattern ENTRY = Pattern.compile("^(.+?)\\s+(zh[_-](?:CN|TW|SG)|cmn[_-]\\w+)\\s+#");
	private static final String SAY = "/usr/bin/say";

	public static List<String> installed() throws IOException, InterruptedException {
		if (!System.getProperty("os.name").startsWith("Mac")) return List.of();
		var file = Files.createTempFile("mandarin-voices-", ".txt");
		try {
			run(new ProcessBuilder(SAY, "-v", "?").redirectOutput(file.toFile()));
			return parse(Files.readString(file));
		} finally {
			Files.deleteIfExists(file);
		}
	}

	static List<String> parse(String output) {
		return output.lines().map(ENTRY::matcher).filter(m -> m.find())
				.map(m -> m.group(1).strip()).distinct()
				.sorted(Comparator.comparingInt(SystemVoices::priority).thenComparing(String::compareTo))
				.toList();
	}

	private static int priority(String name) {
		if (name.equals(DEFAULT_VOICE)) return 0;
		if (name.endsWith("(Premium)")) return 1;
		return name.endsWith("(Enhanced)") ? 2 : 3;
	}

	public static byte[] render(String voice, String text) throws IOException, InterruptedException, UnsupportedAudioFileException {
		return render(voice, text, NORMAL_RATE);
	}

	public static byte[] render(String voice, String text, int rate) throws IOException, InterruptedException, UnsupportedAudioFileException {
		var file = Files.createTempFile("mandarin-line-", ".wav");
		try {
			run(new ProcessBuilder(SAY, "-v", voice, "-r", Integer.toString(rate), "-o", file.toString(),
					"--data-format=LEI16@22050", text));
			try (var audio = AudioSystem.getAudioInputStream(file.toFile())) {
				byte[] pcm = audio.readAllBytes();
				if (pcm.length < 4410) throw new IOException("Incomplete speech recording");
				return pcm;
			}
		} finally {
			Files.deleteIfExists(file);
		}
	}

	private static void run(ProcessBuilder builder) throws IOException, InterruptedException {
		Process process = builder.redirectError(ProcessBuilder.Redirect.INHERIT).start();
		try {
			if (!process.waitFor(20, TimeUnit.SECONDS) || process.exitValue() != 0) {
				throw new IOException("macOS speech service failed or timed out");
			}
		} finally {
			if (process.isAlive()) process.destroyForcibly();
		}
	}
}
