package com.plortinus.comprehensibleinput.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import static com.plortinus.comprehensibleinput.Action.*;

@Mixin(MinecartItem.class)
abstract class MinecartMixin {
	@ModifyExpressionValue(method = "useOn", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
	private boolean placed(boolean added, UseOnContext context) {
		if (added && context.getPlayer() instanceof ServerPlayer server) ObjectEvents.confirmed(server, PLACE_MINECART);
		return added;
	}
}
