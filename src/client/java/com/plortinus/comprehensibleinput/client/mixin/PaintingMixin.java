package com.plortinus.comprehensibleinput.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.item.HangingEntityItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(HangingEntityItem.class)
abstract class PaintingMixin {
	// Frames share this path, and useOn can consume the click even when nothing fits.
	@ModifyExpressionValue(method = "useOn", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
	private boolean hung(boolean added, UseOnContext context, @Local HangingEntity entity) {
		if (added && entity instanceof Painting && context.getItemInHand().is(Items.PAINTING)
				&& context.getPlayer() instanceof ServerPlayer player)
			ObjectEvents.confirmed(player, Action.HANG_PAINTING);
		return added;
	}
}
