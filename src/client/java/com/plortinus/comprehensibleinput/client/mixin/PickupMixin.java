package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class PickupMixin {
	// After the thread handoff, before vanilla shrinks or removes the item entity.
	@Inject(method = "handleTakeItemEntity", at = @At(value = "INVOKE", ordinal = 0,
			target = "Lnet/minecraft/client/multiplayer/ClientLevel;getEntity(I)Lnet/minecraft/world/entity/Entity;"))
	private void pickedUp(ClientboundTakeItemEntityPacket packet, CallbackInfo ci) {
		var client = Minecraft.getInstance();
		if (client.player != null && client.player.getId() == packet.playerId()
				&& client.level.getEntity(packet.itemId()) instanceof ItemEntity item) {
			ObjectEvents.submit(ObjectEvents.item(Action.PICKUP, item.getItem(), packet.amount()));
		}
	}
}
