package com.plortinus.comprehensibleinput.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.plortinus.comprehensibleinput.client.SpearAttack;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.PiercingWeapon;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(PiercingWeapon.class)
abstract class SpearJabMixin {
	@WrapMethod(method = "attack")
	private void jab(LivingEntity user, EquipmentSlot slot, Operation<Void> original) {
		SpearAttack.observe(user, slot, true, () -> original.call(user, slot));
	}
}
