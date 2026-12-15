package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Action;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import com.plortinus.comprehensibleinput.Evidence;
import com.plortinus.comprehensibleinput.client.mixin.DestroyTargetAccessor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.entity.vehicle.boat.ChestBoat;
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
			if (!moving) return null;
			var vehicle = player.getVehicle();
			if (vehicle instanceof Horse) return RIDE_HORSE;
			if (vehicle instanceof Camel) return RIDE_CAMEL;
			if (vehicle instanceof Boat || vehicle instanceof ChestBoat) return RIDE_BOAT;
			if (vehicle instanceof AbstractMinecart) return RIDE_MINECART;
			return null;
		}
		if (player.getAbilities().flying || player.isFallFlying()) return null;
		if (beginner && jumped) return JUMP;
		if (delta.y > 0.01 && player.onClimbable() && player.getInBlockState().is(Blocks.LADDER)) return CLIMB_LADDER;
		if (player.isSwimming() && player.isInWater() && delta.lengthSqr() > 0.0004) return SWIM;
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
		return client.level.getBlockState(hit.getBlockPos());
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
