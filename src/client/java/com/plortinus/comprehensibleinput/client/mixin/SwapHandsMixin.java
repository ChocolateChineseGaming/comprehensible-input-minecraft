package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static com.plortinus.comprehensibleinput.Action.*;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class SwapHandsMixin {
	@Shadow public ServerPlayer player;

	// This call is only reached after the game has accepted both sides of the swap.
	@Inject(method = "handlePlayerAction", at = @At(value = "INVOKE", ordinal = 1, shift = At.Shift.AFTER,
			target = "Lnet/minecraft/server/level/ServerPlayer;setItemInHand(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/ItemStack;)V"))
	private void swapped(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
		if (packet.getAction() != ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND) return;
		var main = player.getMainHandItem();
		var off = player.getOffhandItem();
		if (!ItemStack.matches(main, off))
			ObjectEvents.confirmed(player, main.isEmpty() || off.isEmpty() ? SWAP_HANDS : SWAP_BOTH);
	}
}
