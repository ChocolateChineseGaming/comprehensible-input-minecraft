package com.plortinus.comprehensibleinput.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.cauldron.CauldronInteractions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CauldronInteractions.class)
abstract class CauldronMixin {
	// FILL_CAULDRON is awarded before the write, even on a repeated pour into a full pot.
	@ModifyExpressionValue(method = "emptyBucket", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
	private static boolean filled(boolean changed, Level level, BlockPos pos, Player player, InteractionHand hand,
			ItemStack bucket, BlockState expected) {
		if (changed && player instanceof ServerPlayer server && expected.getBlock() instanceof AbstractCauldronBlock pot
				&& level.getBlockState(pos) == expected && pot.isFull(expected))
			ObjectEvents.confirmed(server, Action.FILL_CAULDRON);
		return changed;
	}
}
