package com.plortinus.comprehensibleinput.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.plortinus.comprehensibleinput.client.SpearAttack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
abstract class SpearDamageMixin {
	// stabAttack can also return true for a knockback, dismount or deflection.
	// Sample only the actual damage call, before any subsequent weapon effects.
	@WrapOperation(method = "stabAttack", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;hurtOrSimulate(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
	private boolean damage(Entity target, DamageSource source, float amount, Operation<Boolean> original) {
		// Dragon parts forward damage to their parent. Leave the actual recipient
		// of vanilla's call alone and observe the health bar that belongs to it.
		var owner = target instanceof EnderDragonPart part ? part.parentMob : target;
		if (!((Object) this instanceof ServerPlayer player) || !SpearAttack.active(player)
				|| !(owner instanceof LivingEntity living)) return original.call(target, source, amount);
		float health = living.getHealth();
		float absorption = living.getAbsorptionAmount();
		boolean hurt = original.call(target, source, amount);
		if (hurt && (living.getHealth() < health || living.getAbsorptionAmount() < absorption))
			SpearAttack.hit(player, living);
		return hurt;
	}
}
