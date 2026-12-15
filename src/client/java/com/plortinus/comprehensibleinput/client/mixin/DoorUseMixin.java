package com.plortinus.comprehensibleinput.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;

@Mixin({DoorBlock.class, TrapDoorBlock.class, FenceGateBlock.class})
abstract class DoorUseMixin {
	// A neighbour update, another player's click or a villager opening a door is not our action.
	@WrapMethod(method = "useWithoutItem")
	private InteractionResult observeDoor(BlockState before, Level level, BlockPos pos, Player player,
			BlockHitResult hit, Operation<InteractionResult> original) {
		var result = original.call(before, level, pos, player, hit);
		if (result.consumesAction() && player instanceof ServerPlayer local && !player.isSpectator()) {
			var after = level.getBlockState(pos);
			var open = BlockStateProperties.OPEN;
			boolean wasOpen = before.getValue(open);
			if (after.is(before.getBlock()) && wasOpen != after.getValue(open)) {
				Action change = after.getValue(open) ? Action.OPEN_DOOR : Action.CLOSE_DOOR;
				ObjectEvents.confirmed(local, ObjectEvents.block(change, after));
			}
		}
		return result;
	}
}
