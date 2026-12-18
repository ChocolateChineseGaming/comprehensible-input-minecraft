package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Action;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import com.plortinus.comprehensibleinput.Evidence;
import com.plortinus.comprehensibleinput.client.mixin.DestroyTargetAccessor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.vehicle.boat.ChestRaft;
import net.minecraft.world.entity.vehicle.boat.Raft;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static com.plortinus.comprehensibleinput.Action.*;

final class ActionDetector {
	private Vec3 previous;

	Action detect(Minecraft client) {
		return detect(client, false, false);
	}

	void reset() { previous = null; }

	Action detect(Minecraft client, boolean beginner, boolean jumped) {
		var player = client.player;
		Vec3 position = player.position();
		Vec3 delta = previous == null ? Vec3.ZERO : position.subtract(previous);
		previous = position;
		if (player.isSpectator()) return null;
		if (player.isUsingItem()) return using(player.getUseItem());
		var target = destroyTarget(client);
		if (target != null) return breaking(target, player.getMainHandItem());
		boolean moving = delta.horizontalDistanceSqr() > 0.0004;
		if (player.isPassenger()) {
			var vehicle = player.getVehicle();
			if (vehicle instanceof AbstractBoat raft && (raft instanceof Raft || raft instanceof ChestRaft)) {
				if (raft.getControllingPassenger() == player && (raft.getPaddleState(AbstractBoat.PADDLE_LEFT)
						|| raft.getPaddleState(AbstractBoat.PADDLE_RIGHT))) return ROW_RAFT;
				return moving ? RIDE_RAFT : null;
			}
			if (moving) {
				var type = vehicle.getType();
				if (type == EntityTypes.DONKEY) return RIDE_DONKEY;
				if (type == EntityTypes.MULE) return RIDE_MULE;
				if (type == EntityTypes.PIG) return RIDE_PIG;
				if (type == EntityTypes.HAPPY_GHAST) return RIDE_GHAST;
				if (type == EntityTypes.NAUTILUS) return RIDE_NAUTILUS;
				if (type == EntityTypes.ZOMBIE_NAUTILUS) return RIDE_ZOMBIE_NAUTILUS;
				if (type == EntityTypes.SKELETON_HORSE) return RIDE_SKELETON_HORSE;
				if (type == EntityTypes.ZOMBIE_HORSE) return RIDE_ZOMBIE_HORSE;
				if (type == EntityTypes.STRIDER) return RIDE_STRIDER;
			}
			return switch (VehicleTracker.kind(vehicle)) {
				case BOAT -> {
					var boat = (AbstractBoat) vehicle;
					if (boat.getControllingPassenger() != player) yield moving ? RIDE_BOAT : null;
					// Drifting and a passenger's key presses cannot establish who is rowing.
					yield boat.getPaddleState(AbstractBoat.PADDLE_LEFT) || boat.getPaddleState(AbstractBoat.PADDLE_RIGHT)
							? ROW_BOAT : null;
				}
				case HORSE -> moving ? RIDE_HORSE : null;
				case CAMEL -> moving ? RIDE_CAMEL : null;
				default -> moving && vehicle instanceof AbstractMinecart ? RIDE_MINECART : null;
			};
		}
		if (player.getAbilities().flying) return null;
		if (player.isFallFlying()) return delta.lengthSqr() > .001 ? GLIDE : null;
		if (beginner && jumped) return JUMP;
		if (player.onClimbable()) {
			var state = player.getInBlockState();
			if (state.is(Blocks.LADDER)) {
				if (delta.y > .01) return CLIMB_LADDER;
				if (delta.y < -.01) return DOWN_LADDER;
			}
			if (delta.y > .01) {
				if (state.is(Blocks.SCAFFOLDING)) return CLIMB_SCAFFOLD;
				if (state.is(Blocks.VINE) || state.is(Blocks.TWISTING_VINES) || state.is(Blocks.TWISTING_VINES_PLANT)
						|| state.is(Blocks.WEEPING_VINES) || state.is(Blocks.WEEPING_VINES_PLANT)) return CLIMB_VINE;
			}
		}
		if (player.isInWater()) {
			boolean steering = player.input.getMoveVector().lengthSquared() > 0;
			boolean swimming = moving && steering && (player.isSwimming() || !player.onGround());
			boolean descending = delta.y < -.02 && (player.isShiftKeyDown()
					|| player.isSwimming() && steering && player.getXRot() > 15);
			// Use the water surface above the eyes to avoid alternating on each bob.
			if (player.isUnderWater() && (swimming || descending)) {
				var probe = player.getEyePosition().add(0, .3, 0);
				var pos = net.minecraft.core.BlockPos.containing(probe);
				var fluid = client.level.getFluidState(pos);
				if (fluid.is(net.minecraft.world.level.material.Fluids.WATER)
						&& probe.y < pos.getY() + fluid.getHeight(client.level, pos)) return DIVE;
			}
			if (swimming) return SWIM;
			if (steering && moving && player.onGround() && !player.isUnderWater()) return WADE;
		}
		if (moving && player.isSprinting() && player.onGround() && !player.isInWater()) return SPRINT;
		if (beginner && player.isAlive() && player.onGround() && !player.isInWater() && !player.isInLava()
				&& !player.onClimbable() && !player.isSwimming() && !player.isSleeping()) {
			if (player.isCrouching() && player.isShiftKeyDown()) return CROUCH;
			if (moving && !player.isCrouching() && !player.isSprinting() && player.input.getMoveVector().lengthSquared() > 0) return WALK;
		}
		return null;
	}

	static BlockState destroyTarget(Minecraft client) {
		if (!client.options.keyAttack.isDown() || !client.gameMode.isDestroying()
				|| !(client.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
				|| !((DestroyTargetAccessor) client.gameMode).comprehensibleInput$sameDestroyTarget(hit.getBlockPos())) return null;
		var state = client.level.getBlockState(hit.getBlockPos());
		// A survival click can move the egg while the client still predicts breaking it.
		// Ignore that prediction. Looking at or placing the egg is still a valid event.
		if (state.is(Blocks.DRAGON_EGG)) return null;
		// A stale target can be replaced at the same coordinates. Instant plants never
		// have a sustained breaking phase. Only the server's removal event knows their age.
		return state.isAir() || state.getDestroyProgress(client.player, client.level, hit.getBlockPos()) >= 1 ? null : state;
	}

	static Action breaking(BlockState state, ItemStack tool) {
		return Evidence.match("break", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(),
				tool.isEmpty() ? null : BuiltInRegistries.ITEM.getKey(tool.getItem()).toString());
	}

	static Action using(ItemStack item) {
		String trigger;
		if (item.getUseAnimation() == ItemUseAnimation.EAT) trigger = "eat";
		else if (item.getUseAnimation() == ItemUseAnimation.DRINK) {
			trigger = "drink";
			if (item.is(Items.POTION)) {
				var contents = item.get(DataComponents.POTION_CONTENTS);
				if (contents == null) return null;
				if (contents.is(Potions.WATER)) trigger = "water";
				else if (contents.hasEffects()) trigger = "potion";
				else return null;
			}
		} else return null;
		return Evidence.match(trigger, BuiltInRegistries.ITEM.getKey(item.getItem()).toString(), null);
	}
}
