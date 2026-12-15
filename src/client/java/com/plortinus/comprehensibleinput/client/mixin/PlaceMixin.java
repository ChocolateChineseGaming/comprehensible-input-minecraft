package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
abstract class PlaceMixin {
	@Inject(method = "placeBlock", at = @At("RETURN"))
	private void placed(BlockPlaceContext context, BlockState state, CallbackInfoReturnable<Boolean> result) {
		if (result.getReturnValueZ() && context.getPlayer() instanceof ServerPlayer player
				&& context.getLevel().getBlockState(context.getClickedPos()).is(state.getBlock())) {
			ObjectEvents.confirmed(player, ObjectEvents.block(Action.PLACE, state));
		}
	}
}
