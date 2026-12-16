package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static com.plortinus.comprehensibleinput.Action.*;

@Mixin(ExperienceOrb.class)
abstract class ExperienceMixin {
	// An orb entirely spent on Mending never reaches this call.
	@Inject(method = "playerTouch", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/player/Player;giveExperiencePoints(I)V"))
	private void earned(Player player, CallbackInfo ci) {
		if (player instanceof ServerPlayer server) ObjectEvents.confirmed(server, GAIN_XP);
	}
}
