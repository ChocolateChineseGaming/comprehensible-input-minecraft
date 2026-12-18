package com.plortinus.comprehensibleinput.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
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
	@ModifyExpressionValue(method = "shoot", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/projectile/Projectile;spawnProjectile(Lnet/minecraft/world/entity/projectile/Projectile;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Ljava/util/function/Consumer;)Lnet/minecraft/world/entity/projectile/Projectile;"))
	private Projectile fired(Projectile projectile, ServerLevel level, LivingEntity shooter, InteractionHand hand,
			ItemStack stack, List<ItemStack> projectiles, float speed, float spread, boolean critical, LivingEntity target,
			@Share("volley") LocalRef<Event> volley) {
		// Count actual spawns, not loaded ammunition. A crossbow can break mid-volley.
		if (!(shooter instanceof ServerPlayer player)
				|| level.getEntity(projectile.getId()) != projectile || projectile.getOwner() != player) return projectile;
		Action action;
		if (stack.is(Items.CROSSBOW) && projectile instanceof FireworkRocketEntity) {
			action = Action.CROSSBOW_FIREWORK;
		} else if ((stack.is(Items.BOW) || stack.is(Items.CROSSBOW))
				&& (projectile.getType() == EntityTypes.ARROW || projectile.getType() == EntityTypes.SPECTRAL_ARROW)) {
			action = stack.is(Items.BOW) ? Action.SHOOT_BOW : Action.SHOOT_CROSSBOW;
		} else return projectile;
		var first = volley.get();
		if (first == null) volley.set(ObjectEvents.item(action, stack, 1));
		else if (first.action() == action && action != Action.SHOOT_BOW)
			volley.set(new Event(action, first.object(), first.count() + 1));
		return projectile;
	}

	@Inject(method = "shoot", at = @At("RETURN"))
	private void reportVolley(ServerLevel level, LivingEntity shooter, InteractionHand hand, ItemStack stack,
			List<ItemStack> projectiles, float speed, float spread, boolean critical, LivingEntity target, CallbackInfo ci,
			@Share("volley") LocalRef<Event> volley) {
		var shot = volley.get();
		if (shot == null || !(shooter instanceof ServerPlayer player)) return;
		if (shot.action() == Action.CROSSBOW_FIREWORK) ObjectEvents.confirmedFact(player, shot.action(), shot);
		else ObjectEvents.confirmed(player, shot);
	}
}
