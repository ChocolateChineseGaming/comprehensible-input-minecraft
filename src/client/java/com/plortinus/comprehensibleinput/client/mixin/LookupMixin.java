package com.plortinus.comprehensibleinput.client.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.client.EnvironmentKeys;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class LookupMixin {
	@Inject(method = "keyPress", at = @At("HEAD"))
	private void observeTab(long window, int action, KeyEvent key, CallbackInfo ci) {
		if (key.key() == InputConstants.KEY_TAB)
			EnvironmentKeys.tab(Minecraft.getInstance(), action, key.modifiers());
	}
}
