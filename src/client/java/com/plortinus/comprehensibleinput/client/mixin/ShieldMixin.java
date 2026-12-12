package com.plortinus.comprehensibleinput.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;

import java.util.Optional;

@Mixin(LivingEntity.class)
abstract class ShieldMixin {
	@WrapMethod(method = "applyItemBlocking")
	private Optional<Float> observedBlock(ServerLevel level, DamageSource source, float amount, Operation<Optional<Float>> original) {
		if (!((Object) this instanceof ServerPlayer player)) return original.call(level, source, amount);
		var stack = player.getItemBlockingWith();
		boolean shield = stack != null && stack.is(Items.SHIELD);
		var blocked = original.call(level, source, amount);
		if (shield && blocked.orElse(0f) > 0) {
			ObjectEvents.confirmed(player, ObjectEvents.item(Action.SHIELD_BLOCK, Items.SHIELD.getDefaultInstance(), 1));
		}
		return blocked;
	}
}
