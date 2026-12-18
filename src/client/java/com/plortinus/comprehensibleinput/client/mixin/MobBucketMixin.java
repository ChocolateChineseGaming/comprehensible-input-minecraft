package com.plortinus.comprehensibleinput.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.Vocabulary;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Bucketable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MobBucketItem.class)
abstract class MobBucketMixin {
	// Only checkExtraContent knows the user. Bind it for this spawn, including null for dispensers.
	@Unique private static final ScopedValue<LivingEntity> BUCKET_USER = ScopedValue.newInstance();

	@WrapMethod(method = "checkExtraContent")
	private void withUser(LivingEntity user, Level level, ItemStack stack, BlockPos pos, Operation<Void> original) {
		ScopedValue.where(BUCKET_USER, user).run(() -> original.call(user, level, stack, pos));
	}

	@Inject(method = "spawn", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntityWithPassengers(Lnet/minecraft/world/entity/Entity;)V",
			shift = At.Shift.AFTER))
	private void released(ServerLevel level, ItemStack stack, BlockPos pos, CallbackInfo ci, @Local Mob mob) {
		if (!BUCKET_USER.isBound() || !(BUCKET_USER.get() instanceof ServerPlayer player)
				|| level.getEntity(mob.getId()) != mob) return;
		String key = "entity/" + BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
		if (Vocabulary.bucketFish(key) && mob instanceof Bucketable fish && fish.fromBucket()
				&& stack.is(fish.getBucketItemStack().getItem()))
			ObjectEvents.confirmed(player, new Vocabulary.Event(Action.RELEASE_FISH, key, 1));
	}
}
