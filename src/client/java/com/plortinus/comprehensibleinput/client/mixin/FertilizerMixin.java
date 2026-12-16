package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static com.plortinus.comprehensibleinput.Action.*;

@Mixin(BoneMealItem.class)
abstract class FertilizerMixin {
	@Inject(method = "useOn", at = @At("RETURN"))
	private void fertilized(UseOnContext context, CallbackInfoReturnable<InteractionResult> ci) {
		if (context.getPlayer() instanceof ServerPlayer server && ci.getReturnValue() instanceof InteractionResult.Success)
			ObjectEvents.confirmed(server, FERTILIZE);
	}
}
