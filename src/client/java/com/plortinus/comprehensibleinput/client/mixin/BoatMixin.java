package com.plortinus.comprehensibleinput.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import static com.plortinus.comprehensibleinput.Action.*;

@Mixin(BoatItem.class)
abstract class BoatMixin {
	@ModifyExpressionValue(method = "use", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
	private boolean placed(boolean added, Level level, Player player, InteractionHand hand) {
		if (added && player instanceof ServerPlayer server) {
			boolean raft = (Object) this == Items.BAMBOO_RAFT || (Object) this == Items.BAMBOO_CHEST_RAFT;
			ObjectEvents.confirmed(server, raft ? PLACE_RAFT : PLACE_BOAT);
		}
		return added;
	}
}
