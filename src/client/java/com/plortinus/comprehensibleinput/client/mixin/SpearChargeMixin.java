package com.plortinus.comprehensibleinput.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.plortinus.comprehensibleinput.client.SpearAttack;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.KineticWeapon;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(KineticWeapon.class)
abstract class SpearChargeMixin {
	@WrapMethod(method = "damageEntities")
	private void charge(ItemStack stack, int time, LivingEntity user, EquipmentSlot slot, Operation<Void> original) {
		SpearAttack.observe(user, slot, false, () -> original.call(stack, time, user, slot));
	}
}
