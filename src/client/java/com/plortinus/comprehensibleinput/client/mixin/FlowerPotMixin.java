package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.Vocabulary;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FlowerPotBlock.class)
abstract class FlowerPotMixin {
	// POT_FLOWER is also awarded for a cactus, sapling or mushroom. Inspect the
	// resulting pot and the actual hand before vanilla consumes its last item.
	@Inject(method = "useItemOn", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/player/Player;awardStat(Lnet/minecraft/resources/Identifier;)V"))
	private void filled(ItemStack stack, BlockState before, Level level, BlockPos pos, Player user,
			InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> ci) {
		if (!(user instanceof ServerPlayer player) || !before.is(Blocks.FLOWER_POT)
				|| !(stack.getItem() instanceof BlockItem item)
				|| !(level.getBlockState(pos).getBlock() instanceof FlowerPotBlock pot)
				|| pot.getPotted() != item.getBlock()) return;
		ObjectEvents.confirmedFact(player, Action.POT_FLOWER,
				ObjectEvents.block(Action.POT_FLOWER, pot.getPotted().defaultBlockState()));
	}

	// The extracted flower can fall to the ground if the inventory is full.
	// Only the changed pot is certain. This is neither picking nor a pickup.
	@Inject(method = "useWithoutItem", at = @At("RETURN"))
	private void emptied(BlockState before, Level level, BlockPos pos, Player user, BlockHitResult hit,
			CallbackInfoReturnable<InteractionResult> ci) {
		if (!(user instanceof ServerPlayer player) || !(before.getBlock() instanceof FlowerPotBlock pot)
				|| before.is(Blocks.FLOWER_POT) || !level.getBlockState(pos).is(Blocks.FLOWER_POT)) return;
		var content = ObjectEvents.block(Action.UNPOT_FLOWER, pot.getPotted().defaultBlockState());
		if (content != null && Vocabulary.pottableFlower(content.object()))
			ObjectEvents.confirmedFact(player, Action.UNPOT_FLOWER, content);
	}
}
