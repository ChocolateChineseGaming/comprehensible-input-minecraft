package com.plortinus.comprehensibleinput.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.Vocabulary;
import com.plortinus.comprehensibleinput.Vocabulary.Placement;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
abstract class PlaceMixin {
	// At the server's placed-block criterion, components have been applied and the
	// actual placement stack (including an offhand stack) has not yet been consumed.
	@Inject(method = "place", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/advancements/triggers/ItemUsedOnLocationTrigger;trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemInstance;)V"))
	private void placed(CallbackInfoReturnable<InteractionResult> result, @Local(ordinal = 1) BlockPlaceContext context,
			@Local(ordinal = 0) BlockState expected) {
		if (!(context.getPlayer() instanceof ServerPlayer player)) return;
		var level = context.getLevel();
		var pos = context.getClickedPos();
		var state = level.getBlockState(pos);
		if (!state.is(expected.getBlock())) return;
		var placed = ObjectEvents.block(Action.PLACE, state);
		if (placed == null) return;
		if (Vocabulary.stackablePlant(placed.object())) {
			var below = level.getBlockState(pos.below());
			if (below.is(state.getBlock())) placed = placed.withPlacement(Placement.EXTENSION);
			else if (below.is(state.is(Blocks.CACTUS) ? BlockTags.SUPPORTS_CACTUS : BlockTags.SUPPORTS_SUGAR_CANE)
					&& state.canSurvive(level, pos)) placed = placed.withPlacement(Placement.ROOT);
		} else if (Vocabulary.placements(placed.object()).contains(Placement.HANGING)) {
			placed = placed.withPlacement(state.getValue(BlockStateProperties.HANGING) ? Placement.HANGING : Placement.STANDING);
		} else {
			String required = Vocabulary.placementItem(placed.object());
			var stack = context.getItemInHand();
			if (required != null && !stack.isEmpty() && required.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())
					&& (!(state.is(Blocks.TORCHFLOWER_CROP) || state.is(Blocks.PITCHER_CROP))
					|| level.getBlockState(pos.below()).is(Blocks.FARMLAND))) {
				placed = placed.withPlacement(Placement.FROM_ITEM);
			}
		}
		ObjectEvents.confirmed(player, placed);
	}
}
