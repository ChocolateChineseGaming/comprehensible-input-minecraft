package com.plortinus.comprehensibleinput;

import java.nio.ByteBuffer;

/** End of audible speech in gameplay ticks, measured on the actual 16-bit recording. */
public final class SpeechTiming {
	public static final int UNKNOWN = -1;
	private static final int WINDOWS_PER_SECOND = 100;
	private static final int WINDOWS_PER_TICK = WINDOWS_PER_SECOND / 20;
	// Mean square power at -35 dB relative to the loudest 10 ms of this voice.
	private static final double RELATIVE_FLOOR = Math.pow(10, -3.5);

	private SpeechTiming() {}

	/** Reads interleaved samples in the supplied byte order. Leaves playback and replay buffers intact. */
	public static int endTicks(ByteBuffer pcm, int sampleRate, int channels) {
		if (sampleRate < 100 || sampleRate > 192000 || channels < 1 || channels > 2
				|| !pcm.hasRemaining() || pcm.remaining() % (channels * 2) != 0) return UNKNOWN;
		var samples = pcm.asShortBuffer();
		int frames = samples.remaining() / channels;
		// Align every fifth window with a game tick, including at 22,050 Hz (220.5 frames/window).
		var power = new double[(int) ((frames - 1L) * WINDOWS_PER_SECOND / sampleRate) + 1];
		double peak = 0;
		for (int i = 0; i < power.length; i++) {
			int end = (int) Math.min(Math.ceilDiv((long) (i + 1) * sampleRate, WINDOWS_PER_SECOND), frames);
			int count = end * channels - samples.position();
			long sum = 0;
			for (int j = 0; j < count; j++) {
				int value = samples.get();
				sum += value * value;
			}
			power[i] = (double) sum / count;
			peak = Math.max(peak, power[i]);
		}
		for (int i = power.length - 1; i >= 0; i--) {
			if (power[i] <= peak * RELATIVE_FLOOR) continue;
			return Math.ceilDiv(i + 1, WINDOWS_PER_TICK);
		}
		return 0;
	}
}
