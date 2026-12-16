package com.plortinus.comprehensibleinput.client;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

import static com.plortinus.comprehensibleinput.Action.*;

/** Edge-triggered observations. A login, teleport, respawn or mount is a new baseline. */
final class SurvivalTracker {
	private int level, wetTicks, dryTicks, submerged, surfaced;
	private boolean initialized, wet, burning, noAir, below;
	private Vec3 position;

	void reset() { initialized = false; }

	void tick(LocalPlayer player) {
		if (player == null || !player.isAlive() || player.isSpectator() || player.isPassenger()
				|| player.getAbilities().flying || player.isSleeping()) {
			reset();
			return;
		}
		var here = player.position();
		boolean baseline = !initialized || position.distanceToSqr(here) > 16;
		initialized = true;
		position = here;
		boolean underwater = player.isUnderWater();
		boolean water = player.isInWater();
		boolean fire = player.isOnFire();
		boolean empty = underwater && player.getAirSupply() <= 0;
		if (baseline) {
			wet = water;
			below = underwater;
			wetTicks = dryTicks = submerged = surfaced = 0;
		} else {
			if (player.experienceLevel > level) ObjectEvents.fact(GAIN_LEVEL);
			if (fire && !burning) ObjectEvents.fact(ON_FIRE);
			if (empty && !noAir) ObjectEvents.fact(OUT_OF_AIR);
			wetTicks = water ? wetTicks + 1 : 0;
			dryTicks = water ? 0 : dryTicks + 1;
			if (!wet && wetTicks >= 4) {
				// Wait for a shallow step to land. A surface swimmer may be steering
				// without vanilla's sprint-swimming flag, so allow a short settling window.
				boolean settled = player.onGround() || player.input.getMoveVector().lengthSquared() == 0;
				boolean diving = underwater || player.isSwimming();
				if (diving || settled || wetTicks >= 12) {
					wet = true;
					if (settled && !diving) ObjectEvents.fact(ENTER_WATER);
				}
			}
			if (wet && dryTicks >= 4 && (player.onGround() || dryTicks > 20)) {
				wet = false;
				if (player.onGround() && !player.isInLava()) ObjectEvents.fact(LEAVE_WATER);
			}
			if (!water) {
				below = false;
				submerged = surfaced = 0;
			} else if (underwater) {
				surfaced = 0;
				if (++submerged >= 12) below = true;
			} else {
				submerged = 0;
				if (below && ++surfaced >= 6) {
					below = false;
					ObjectEvents.fact(SURFACE);
				}
			}
		}
		level = player.experienceLevel;
		burning = fire;
		noAir = empty;
	}
}
