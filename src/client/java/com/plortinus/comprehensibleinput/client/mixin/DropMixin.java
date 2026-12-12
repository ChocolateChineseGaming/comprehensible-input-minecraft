package com.plortinus.comprehensibleinput.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayer.class)
abstract class DropMixin {
	@ModifyExpressionValue(method = "drop(Z)V", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerPlayer;drop(Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/util/Prediction;)Lnet/minecraft/world/entity/item/ItemEntity;"))
	private ItemEntity dropped(ItemEntity entity) {
		if (entity != null && !entity.isRemoved()) {
			var stack = entity.getItem();
			ObjectEvents.confirmed((ServerPlayer) (Object) this, ObjectEvents.item(Action.DROP, stack, stack.getCount()));
		}
		return entity;
	}
}
