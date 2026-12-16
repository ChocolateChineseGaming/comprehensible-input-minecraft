package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.alchemy.Potions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class EatingMixin {
	@Inject(method = "completeUsingItem", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/item/ItemStack;finishUsingItem(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/item/ItemStack;"))
	private void finished(CallbackInfo ci) {
		if (!((Object) this instanceof LocalPlayer player)) return;
		var item = player.getUseItem();
		if (item.getUseAnimation() == ItemUseAnimation.EAT) {
			ObjectEvents.submit(ObjectEvents.item(Action.FINISH_EATING, item, 1));
		} else if (item.getUseAnimation() == ItemUseAnimation.DRINK) {
			if (item.is(Items.MILK_BUCKET)) ObjectEvents.fact(Action.FINISH_MILK);
			else if (item.is(Items.HONEY_BOTTLE)) ObjectEvents.fact(Action.FINISH_HONEY);
			else if (item.is(Items.POTION)) {
				var potion = item.get(DataComponents.POTION_CONTENTS);
				if (potion != null && potion.is(Potions.WATER)) ObjectEvents.fact(Action.FINISH_WATER);
				else if (potion != null && potion.hasEffects()) ObjectEvents.fact(Action.FINISH_POTION);
			}
		}
	}
}
