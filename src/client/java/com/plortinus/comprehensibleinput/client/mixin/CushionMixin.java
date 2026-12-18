package com.plortinus.comprehensibleinput.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.Cushion;
import net.minecraft.world.item.CushionItem;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CushionItem.class)
abstract class CushionMixin {
	@ModifyExpressionValue(method = "useOn", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
	private boolean placed(boolean added, UseOnContext context, @Local Cushion cushion) {
		// Read the colour on the new cushion. The player can already be holding another item.
		if (added && context.getPlayer() instanceof ServerPlayer player)
			ObjectEvents.confirmed(player, ObjectEvents.item(Action.PLACE_CUSHION, cushion.getPickResult(), 1));
		return added;
	}
}
