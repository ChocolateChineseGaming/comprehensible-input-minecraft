package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Action;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.entity.vehicle.boat.ChestBoat;

import static com.plortinus.comprehensibleinput.Action.*;

/** Mount changes are discrete observations. Sitting still and riding are different events. */
final class VehicleTracker {
	enum Kind {
		NONE(null, null), OTHER(null, null), BOAT(BOARD_BOAT, LEAVE_BOAT),
		HORSE(MOUNT_HORSE, DISMOUNT_HORSE), CAMEL(MOUNT_CAMEL, DISMOUNT_CAMEL),
		CUSHION(SIT_DOWN, null);

		final Action enter, exit;
		Kind(Action enter, Action exit) { this.enter = enter; this.exit = exit; }
	}

	private Kind previous;
	private boolean changed;

	boolean changed() { return changed; }

	static Kind kind(Entity vehicle) {
		if (vehicle == null) return Kind.NONE;
		if (vehicle instanceof Boat || vehicle instanceof ChestBoat) return Kind.BOAT;
		if (vehicle.getType() == EntityTypes.HORSE) return Kind.HORSE;
		if (vehicle.getType() == EntityTypes.CAMEL) return Kind.CAMEL;
		if (vehicle.getType() == EntityTypes.CUSHION) return Kind.CUSHION;
		return Kind.OTHER;
	}

	Action tick(LocalPlayer player, boolean playing, boolean changedPlayer) {
		changed = false;
		if (player == null || !player.isAlive() || player.isSpectator()) {
			previous = null;
			return null;
		}
		Kind before = previous;
		previous = kind(player.getVehicle());
		// Loading into a world already mounted, a respawn or closing a menu is not boarding.
		changed = !changedPlayer && before != null && before != previous;
		if (!playing || !changed) return null;
		return previous == Kind.NONE ? before.exit : previous.enter;
	}
}
