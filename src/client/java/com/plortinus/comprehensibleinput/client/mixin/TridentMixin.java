package com.plortinus.comprehensibleinput.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TridentItem.class)
abstract class TridentMixin {
	// ITEM_USED includes Riptide. A throw needs an actual projectile in the server level.
	@ModifyExpressionValue(method = "releaseUsing", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/projectile/Projectile;spawnProjectileFromRotation(Lnet/minecraft/world/entity/projectile/Projectile$ProjectileFactory;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;FFF)Lnet/minecraft/world/entity/projectile/Projectile;"))
	private Projectile thrown(Projectile projectile, ItemStack stack, Level level, LivingEntity user, int remaining) {
		if (user instanceof ServerPlayer player && projectile instanceof ThrownTrident
				&& level.getEntity(projectile.getId()) == projectile && projectile.getOwner() == player)
			ObjectEvents.confirmed(player, Action.THROW_TRIDENT);
		return projectile;
	}
}
