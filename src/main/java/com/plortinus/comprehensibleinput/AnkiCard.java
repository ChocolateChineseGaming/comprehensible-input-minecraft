package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import javax.sound.sampled.*;
import java.io.*;
import java.security.*;
import java.util.*;

public record AnkiCard(Sentence sentence, String voice, String suffix, Audio audio, int rate) {
	public AnkiCard {
		// Old pending cards have no rate field.
		if (rate == 0) rate = SystemVoices.NORMAL_RATE;
	}

	public AnkiCard(Sentence sentence, String voice, String suffix, Audio audio) {
		this(sentence, voice, suffix, audio, SystemVoices.NORMAL_RATE);
	}
	public record Audio(String filename, String base64) {}

	public AnkiCard withAudio(byte[] cached) throws Exception {
		byte[] data;
		String extension;
		if (suffix != null) {
			String path = "/assets/comprehensible-input/sounds/" + PackagedSpeech.soundId(sentence.id(), suffix) + ".ogg";
			try (var stream = AnkiCard.class.getResourceAsStream(path)) {
				if (stream == null) throw new IOException("Missing clip");
				data = stream.readAllBytes();
			}
			extension = ".ogg";
		} else {
			byte[] pcm = cached;
			if (pcm == null) {
				if (!SystemVoices.installed().contains(voice)) throw new IOException("Voice unavailable");
				pcm = SystemVoices.render(voice, sentence.chinese(), rate);
			}
			var bytes = new ByteArrayOutputStream();
			var format = new AudioFormat(22050, 16, 1, true, false);
			try (var stream = new AudioInputStream(new ByteArrayInputStream(pcm), format, pcm.length / 2)) {
				AudioSystem.write(stream, AudioFileFormat.Type.WAVE, bytes);
			}
			data = bytes.toByteArray();
			extension = ".wav";
		}
		String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
		return new AnkiCard(sentence, voice, suffix, new Audio("ci_" + hash + extension, Base64.getEncoder().encodeToString(data)), rate);
	}

	private static String escape(String text) {
		return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("[", "&#91;");
	}

	Map<String, String> fields() {
		var fields = new LinkedHashMap<String, String>();
		fields.put("SentenceKey", "minecraft:zh:" + sentence.id());
		fields.put("Chinese", escape(sentence.chinese()));
		fields.put("Pinyin", escape(String.join(" ", sentence.pinyin())));
		var ruby = new StringBuilder();
		var chars = sentence.characters();
		for (int i = 0; i < chars.size(); i++) {
			ruby.append("<ruby>").append(escape(chars.get(i))).append("<rt>")
					.append(escape(sentence.pinyin().get(i))).append("</rt></ruby>");
		}
		fields.put("Annotated", ruby.append(sentence.punctuation()).toString());
		fields.put("English", escape(sentence.english()) + (sentence.detail() == null ? ""
				: "<br><small>" + escape(sentence.detail()) + "</small>"));
		fields.put("Audio", "");
		fields.put("Action", sentence.action().key());
		return fields;
	}
}
