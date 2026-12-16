package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static com.plortinus.comprehensibleinput.Action.*;

@Mixin(FishingHook.class)
abstract class FishingMixin {
	@Inject(method = "retrieve", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/projectile/FishingHook;discard()V"))
	private void reeled(ItemStack rod, CallbackInfoReturnable<Integer> cir) {
		if (((FishingHook) (Object) this).getPlayerOwner() instanceof ServerPlayer server)
			ObjectEvents.confirmed(server, REEL_IN);
	}
}
