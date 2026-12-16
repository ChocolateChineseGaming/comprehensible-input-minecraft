package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.NarrationScheduler;
import com.plortinus.comprehensibleinput.PackagedSpeech;
import com.plortinus.comprehensibleinput.SpeechTiming;
import net.fabricmc.fabric.api.client.sound.v1.FabricSoundInstance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

import javax.sound.sampled.AudioFormat;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.CompletableFuture;

final class SpeechSound extends SimpleSoundInstance implements FabricSoundInstance {
	private final byte[] pcm;
	private volatile int speechTicks = SpeechTiming.UNKNOWN;
	private int finishAt;

	SpeechSound(Voice voice, String sentenceId, byte[] pcm, int volumePercent) {
		super(Identifier.fromNamespaceAndPath("comprehensible-input",
						voice.bundledSuffix() == null ? "system_voice" : PackagedSpeech.soundId(sentenceId, voice.bundledSuffix())),
				SoundSource.VOICE, volumePercent / 100f, 1, SoundInstance.createUnseededRandom(), false, 0,
				Attenuation.NONE, 0, 0, 0, true);
		this.pcm = pcm;
	}

	int speechTicks() { return speechTicks; }

	boolean finishing(int age) {
		// Bind the limit to this playing sound. A newer candidate cannot restart the wait.
		if (finishAt == 0) finishAt = NarrationScheduler.finishAt(age, speechTicks);
		return age < finishAt;
	}

	// Playback never waits for analysis. The result belongs to this sound alone, so a late
	// decode cannot extend a newer line or start a discarded recording.
	void measureSpeech(Minecraft client) {
		if (pcm.length != 0) {
			CompletableFuture.runAsync(() -> speechTicks = SpeechTiming.endTicks(
					ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN), 22050, 1));
			return;
		}
		if (getSound() == null || getPitch() != 1) return;
		var path = getSound().getPath();
		var resources = client.getResourceManager();
		CompletableFuture.runAsync(() -> {
			try (var input = resources.open(path); var audio = new JOrbisAudioStream(input)) {
				var format = audio.getFormat();
				int rate = (int) format.getSampleRate();
				int channels = format.getChannels();
				if (format.getSampleSizeInBits() != 16 || channels < 1 || channels > 2 || rate < 100 || rate > 192000) return;
				// Bound work even if a resource pack replaces a short prompt with a long recording.
				int limit = 10 * rate * channels * 2;
				var clip = audio.read(limit);
				if (clip.remaining() >= limit) return;
				clip.order(format.isBigEndian() ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN);
				speechTicks = SpeechTiming.endTicks(clip, rate, channels);
			} catch (IOException | RuntimeException ignored) {
				// Missing or changed resource. Keep the normal first-second protection.
			}
		});
	}

	@Override
	public CompletableFuture<AudioStream> getAudioStream(SoundBufferLibrary library, Identifier file, boolean looping) {
		return CompletableFuture.completedFuture(new AudioStream() {
			private int offset;

			public AudioFormat getFormat() {
				return new AudioFormat(22050, 16, 1, true, false);
			}

			public ByteBuffer read(int size) {
				if (offset == pcm.length) return null;
				int length = Math.min(size, pcm.length - offset);
				var buffer = ByteBuffer.allocateDirect(length).put(pcm, offset, length);
				offset += length;
				return buffer.flip();
			}

			public void close() {}
		});
	}
}
