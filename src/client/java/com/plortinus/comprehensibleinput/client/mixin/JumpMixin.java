package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class JumpMixin {
	@Inject(method = "jumpFromGround", at = @At("TAIL"))
	private void jumped(CallbackInfo ci) {
		if ((Object) this instanceof LocalPlayer player && player.onGround() && player.input.keyPresses.jump()
				&& !player.isInWater() && !player.isInLava() && !player.isPassenger() && !player.getAbilities().flying) {
			ObjectEvents.jump(player);
		}
	}
}
