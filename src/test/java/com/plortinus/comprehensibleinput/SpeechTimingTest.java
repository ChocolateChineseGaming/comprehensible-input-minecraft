package com.plortinus.comprehensibleinput;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SpeechTimingTest {
	private static ByteBuffer recording(int rate, int channels, int lengthMs, int endMs, int volume) {
		var pcm = ByteBuffer.allocateDirect(rate * lengthMs / 1000 * channels * 2).order(ByteOrder.LITTLE_ENDIAN);
		for (int i = 0; i < rate * lengthMs / 1000; i++) {
			int ms = i * 1000 / rate;
			int sample = ms < 300 ? volume : ms >= 900 && ms < endMs ? volume / 20 : volume / 100;
			// A quiet final sound after an internal pause. Only one channel carries the voice.
			if (channels == 2) pcm.putShort((short) 0);
			pcm.putShort((short) (i % 2 == 0 ? sample : -sample));
		}
		return pcm.flip();
	}

	@Test void keepsQuietFinalSoundButIgnoresLongTrailingNoiseAndDoesNotMutateTheClip() {
		for (int level : new int[]{2000, 30000}) {
			for (int rate : new int[]{22050, 44100, 48000}) for (int channels : new int[]{1, 2}) {
				var pcm = recording(rate, channels, 1800, 1337, level);
				var before = ByteBuffer.allocate(pcm.remaining()).put(pcm.duplicate()).flip();
				assertEquals(27, SpeechTiming.endTicks(pcm, rate, channels));
				assertEquals(before, pcm);
			}
		}
	}

	@Test void endIsIndependentOfTrailingSilenceIncludingExactHalfSecondBoundaries() {
		assertEquals(27, SpeechTiming.endTicks(recording(22050, 1, 1337, 1337, 12000), 22050, 1));
		assertEquals(27, SpeechTiming.endTicks(recording(22050, 1, 4000, 1337, 12000), 22050, 1));
		assertEquals(29, SpeechTiming.endTicks(recording(22050, 1, 1916, 1427, 12000), 22050, 1));
		assertEquals(30, SpeechTiming.endTicks(recording(22050, 1, 2000, 1500, 12000), 22050, 1));
		assertEquals(31, SpeechTiming.endTicks(recording(22050, 1, 2000, 1501, 12000), 22050, 1));
		assertEquals(32, SpeechTiming.endTicks(recording(22050, 1, 2032, 1596, 12000), 22050, 1));
	}

	@Test void silenceAndUnknownFormatsNeverExtendAReading() {
		assertEquals(0, SpeechTiming.endTicks(ByteBuffer.allocate(88200), 22050, 1));
		assertEquals(0, SpeechTiming.endTicks(ByteBuffer.allocate(442), 22050, 1));
		for (int length : new int[]{0, 1, 15})
			assertEquals(SpeechTiming.UNKNOWN, SpeechTiming.endTicks(ByteBuffer.allocate(length), 22050, 1));
		assertEquals(SpeechTiming.UNKNOWN, SpeechTiming.endTicks(ByteBuffer.allocate(8), 0, 1));
		assertEquals(SpeechTiming.UNKNOWN, SpeechTiming.endTicks(ByteBuffer.allocate(8), 22050, 0));
		assertEquals(SpeechTiming.UNKNOWN, SpeechTiming.endTicks(ByteBuffer.allocate(6), 22050, 2));
	}
}
