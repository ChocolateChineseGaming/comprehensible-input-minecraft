package com.plortinus.comprehensibleinput;

public final class ChoppingSession {
	private static final int IDLE_TICKS_TO_RESET = 15;
	private int remainingTicks;
	private boolean choppingLastTick;

	/** Returns true only on the second consecutive chopping tick of a new session. */
	public boolean tick(boolean chopping) {
		boolean showCaption = chopping && choppingLastTick && remainingTicks == 0;
		choppingLastTick = chopping;
		if (chopping && (showCaption || remainingTicks > 0)) {
			// Bridge the block break delay and a short pause to aim at the next log.
			remainingTicks = IDLE_TICKS_TO_RESET;
		} else if (remainingTicks > 0) {
			remainingTicks--;
		}
		return showCaption;
	}

	public void reset() {
		remainingTicks = 0;
		choppingLastTick = false;
	}
}
