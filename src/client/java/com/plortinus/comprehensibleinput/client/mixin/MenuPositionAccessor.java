package com.plortinus.comprehensibleinput.client.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractContainerScreen.class)
public interface MenuPositionAccessor {
	@Accessor("topPos") int comprehensibleInput$top();
	@Accessor("leftPos") int comprehensibleInput$left();
}
