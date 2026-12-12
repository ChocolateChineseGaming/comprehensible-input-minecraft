package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayerGameMode.class)
abstract class OpenMixin {
	@Unique private int previousMenu;

	@Inject(method = "useItemOn", at = @At("HEAD"))
	private void beforeUse(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
			BlockHitResult hit, CallbackInfoReturnable<InteractionResult> result) {
		previousMenu = player.containerMenu.containerId;
	}

	@Inject(method = "useItemOn", at = @At("RETURN"))
	private void afterUse(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
			BlockHitResult hit, CallbackInfoReturnable<InteractionResult> result) {
		if (previousMenu == player.containerMenu.containerId || !result.getReturnValue().consumesAction()) return;
		var event = ObjectEvents.block(Action.OPEN, level.getBlockState(hit.getBlockPos()));
		if (event == null) return;
		boolean shulker = event.object().endsWith("shulker_box");
		if (shulker ? player.containerMenu instanceof ShulkerBoxMenu : player.containerMenu instanceof ChestMenu) {
			ObjectEvents.confirmed(player, event);
		}
	}
}
