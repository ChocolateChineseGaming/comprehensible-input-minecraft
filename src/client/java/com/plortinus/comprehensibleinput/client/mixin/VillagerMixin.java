package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static com.plortinus.comprehensibleinput.Action.*;

@Mixin(Villager.class)
abstract class VillagerMixin {
	// A wandering trader also records TALKED_TO_VILLAGER. Restrict this sentence to Villager.
	@Inject(method = "mobInteract", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/player/Player;awardStat(Lnet/minecraft/resources/Identifier;)V"))
	private void spoke(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> ci) {
		if (player instanceof ServerPlayer server) ObjectEvents.confirmed(server, TALK_VILLAGER);
	}
}
