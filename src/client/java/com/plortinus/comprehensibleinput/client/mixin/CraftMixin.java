package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ResultSlot.class)
abstract class CraftMixin {
	@Shadow @Final private CraftingContainer craftSlots;

	@Unique private ItemStack quickResult = ItemStack.EMPTY;

	// In 26.4 quickMoveStack passes the remainder (often empty) to onTake.
	// Slot.onQuickCraft supplies the pre-transfer result only after a successful move.
	@Inject(method = "onQuickCraft(Lnet/minecraft/world/item/ItemStack;I)V", at = @At("HEAD"))
	private void captureResult(ItemStack original, int moved, CallbackInfo ci) {
		if (moved > 0) quickResult = original.copy();
	}

	@Inject(method = "onTake", at = @At("HEAD"))
	private void crafted(Player player, ItemStack stack, CallbackInfo ci) {
		ItemStack result = quickResult.isEmpty() ? stack : quickResult;
		quickResult = ItemStack.EMPTY;
		if (player instanceof ServerPlayer serverPlayer && !result.isEmpty()) {
			ObjectEvents.confirmed(serverPlayer, ObjectEvents.crafted(result, craftSlots));
		}
	}
}
