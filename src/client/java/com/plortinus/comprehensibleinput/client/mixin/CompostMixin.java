package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static com.plortinus.comprehensibleinput.Action.*;

@Mixin(ComposterBlock.class)
abstract class CompostMixin {
	// Compost can be consumed without advancing the level. Describe the input only.
	@Inject(method = "useItemOn", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/item/ItemStack;consume(ILnet/minecraft/world/entity/LivingEntity;)V"))
	private void added(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
			InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> ci) {
		if (player instanceof ServerPlayer server) ObjectEvents.confirmed(server, ADD_COMPOST);
	}
}
