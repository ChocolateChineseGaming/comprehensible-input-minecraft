package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BellBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BellBlock.class)
abstract class BellMixin {
	@Inject(method = "attemptToRing(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z", at = @At("RETURN"))
	private void ring(Entity source, Level level, BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> result) {
		if (result.getReturnValue() && source instanceof ServerPlayer player && !player.isSpectator())
			ObjectEvents.confirmed(player, ObjectEvents.block(Action.RING_BELL, level.getBlockState(pos)));
	}
}
