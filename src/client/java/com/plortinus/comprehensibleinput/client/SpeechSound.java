package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.PackagedSpeech;
import net.fabricmc.fabric.api.client.sound.v1.FabricSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

import javax.sound.sampled.AudioFormat;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;

final class SpeechSound extends SimpleSoundInstance implements FabricSoundInstance {
	private final byte[] pcm;

	SpeechSound(Voice voice, String sentenceId, byte[] pcm) {
		super(Identifier.fromNamespaceAndPath("comprehensible-input",
						voice.bundledSuffix() == null ? "system_voice" : PackagedSpeech.soundId(sentenceId, voice.bundledSuffix())),
				SoundSource.VOICE, 1, 1, SoundInstance.createUnseededRandom(), false, 0,
				Attenuation.NONE, 0, 0, 0, true);
		this.pcm = pcm;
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
