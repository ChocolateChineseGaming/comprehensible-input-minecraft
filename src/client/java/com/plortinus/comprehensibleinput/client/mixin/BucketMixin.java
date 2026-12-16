package com.plortinus.comprehensibleinput.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import static com.plortinus.comprehensibleinput.Action.*;

@Mixin(BucketItem.class)
abstract class BucketMixin {
	@ModifyExpressionValue(method = "use", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/BucketPickup;pickupBlock(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack filled(ItemStack result, Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer server && !result.isEmpty()) {
			if (result.is(Items.WATER_BUCKET)) ObjectEvents.confirmed(server, FILL_WATER);
			if (result.is(Items.LAVA_BUCKET)) ObjectEvents.confirmed(server, FILL_LAVA);
			if (result.is(Items.POWDER_SNOW_BUCKET)) ObjectEvents.confirmed(server, SCOOP_SNOW);
		}
		return result;
	}

	@ModifyExpressionValue(method = "use", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/item/BucketItem;emptyContents(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;)Z"))
	private boolean poured(boolean emptied, Level level, Player player, InteractionHand hand) {
		if (emptied && player instanceof ServerPlayer server) {
			var bucket = player.getItemInHand(hand);
			if (bucket.is(Items.WATER_BUCKET)) ObjectEvents.confirmed(server, POUR_WATER);
			if (bucket.is(Items.LAVA_BUCKET)) ObjectEvents.confirmed(server, POUR_LAVA);
		}
		return emptied;
	}
}
