package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ThrowablePotionItem.class)
abstract class ThrowPotionMixin {
	// The projectile has been launched. Read the actual throwing hand before vanilla consumes its stack.
	@Inject(method = "use", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/player/Player;awardStat(Lnet/minecraft/stats/Stat;)V"))
	private void thrown(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> ci) {
		if (player instanceof ServerPlayer server) {
			var source = ObjectEvents.item(Action.THROW_POTION, player.getItemInHand(hand), 1);
			ObjectEvents.confirmedFact(server, Action.THROW_POTION, source);
		}
	}
}
