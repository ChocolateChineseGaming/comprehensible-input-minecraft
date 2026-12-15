package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(ProjectileWeaponItem.class)
abstract class RangedMixin {
	@Inject(method = "shoot", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
			target = "Lnet/minecraft/world/entity/projectile/Projectile;spawnProjectile(Lnet/minecraft/world/entity/projectile/Projectile;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Ljava/util/function/Consumer;)Lnet/minecraft/world/entity/projectile/Projectile;"))
	private void fired(ServerLevel level, LivingEntity shooter, InteractionHand hand, ItemStack stack,
			List<ItemStack> projectiles, float speed, float spread, boolean critical, LivingEntity target, CallbackInfo ci) {
		if (!(shooter instanceof ServerPlayer player)) return;
		if (stack.is(Items.BOW) || stack.is(Items.CROSSBOW)) {
			var action = stack.is(Items.BOW) ? Action.SHOOT_BOW : Action.SHOOT_CROSSBOW;
			ObjectEvents.confirmed(player, ObjectEvents.item(action, stack, 1));
		}
	}
}
