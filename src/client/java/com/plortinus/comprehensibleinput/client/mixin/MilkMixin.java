package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.cow.AbstractCow;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static com.plortinus.comprehensibleinput.Action.*;

@Mixin(AbstractCow.class)
abstract class MilkMixin {
	@Inject(method = "mobInteract", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/player/Player;setItemInHand(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/ItemStack;)V"))
	private void milked(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> ci) {
		if (player instanceof ServerPlayer server) ObjectEvents.confirmed(server, MILK);
	}
}
