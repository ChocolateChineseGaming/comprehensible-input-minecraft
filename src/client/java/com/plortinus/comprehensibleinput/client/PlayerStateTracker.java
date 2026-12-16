package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Action;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import static com.plortinus.comprehensibleinput.Action.*;

/** Sample the local player even while the sleeping, death and loading screens own the UI. */
final class PlayerStateTracker {
	private float health;
	private boolean dead, sleeping, slept;
	private long bedTime;
	private Action pending;
	private ResourceKey<Level> dimension;

	void reset() {
		dead = sleeping = slept = false;
		pending = null;
		dimension = null;
		health = Float.NaN;
	}

	boolean died() { return dead; }

	Action tick(LocalPlayer player, boolean changed, boolean deathScreen, boolean ready) {
		if (player == null || player.isSpectator()) {
			reset();
			return null;
		}

		float current = player.getHealth();
		var destination = player.level().dimension();
		if (changed) {
			// Dimension travel also constructs a new LocalPlayer. Only death arms respawn.
			pending = dead ? RESPAWN : null;
			dead = sleeping = slept = false;
			health = current;
		}
		if (!dead && pending == null && dimension != null && !dimension.equals(destination)) {
			// A dimension change need not involve a portal. Report only the observed arrival.
			if (destination.equals(Level.NETHER)) pending = ENTER_NETHER;
			if (destination.equals(Level.OVERWORLD)) pending = ENTER_OVERWORLD;
			if (destination.equals(Level.END)) pending = ENTER_END;
		}
		dimension = destination;
		if (deathScreen || player.isDeadOrDying()) {
			if (!dead) pending = DEATH;
			dead = true;
			sleeping = slept = false;
		} else if (!dead) {
			if (player.isSleeping()) {
				if (!sleeping) {
					bedTime = player.level().getOverworldClockTime();
					var bed = player.getSleepingPos().map(player.level()::getBlockState).orElse(null);
					if (bed != null && !changed) {
						if (bed.is(net.minecraft.world.level.block.Blocks.STRAW_BED)) pending = SLEEP_STRAW;
						else if (bed.getBlock() instanceof net.minecraft.world.level.block.BedBlock) pending = SLEEP_BED;
					}
				}
				slept |= player.isSleepingLongEnough();
			} else if (sleeping) {
				// The server may finish the night before the local sleep timer reaches 100.
				// Leaving a bed early also resets that timer, so never read it after exit.
				long now = player.level().getOverworldClockTime();
				if (slept || Math.floorDiv(now, 24000) > Math.floorDiv(bedTime, 24000)) pending = WAKE_UP;
				slept = false;
			}
			sleeping = player.isSleeping();
			if (current < health && player.hurtTime > 0 && pending == null) pending = HURT;
		}
		health = current;
		// Record a hit in a menu quietly. Never play stale damage when that menu closes.
		if (!ready && pending != HURT && !(deathScreen && pending == DEATH)
				&& (pending == null || !pending.sleeping())) return null;
		var result = pending;
		pending = null;
		return result;
	}
}
