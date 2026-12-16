package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RecipeBookComponent.class)
abstract class RecipeBookMixin {
	@Inject(method = "toggleVisibility", at = @At("RETURN"))
	private void toggled(CallbackInfo ci) {
		if (((RecipeBookComponent<?>) (Object) this).isVisible()) ObjectEvents.fact(Action.OPEN_RECIPE_BOOK);
	}
}
