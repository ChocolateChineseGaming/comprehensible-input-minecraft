package com.plortinus.comprehensibleinput.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.plortinus.comprehensibleinput.client.MenuTransactions;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import static com.plortinus.comprehensibleinput.Action.*;

@Mixin(AbstractContainerMenu.class)
abstract class ContainerClickMixin {
	@Unique private final MenuTransactions transactions = new MenuTransactions();

	@WrapMethod(method = "clicked")
	private void trackClick(int slot, int button, ContainerInput input, Player player, Operation<Void> original) {
		if (player instanceof ServerPlayer server && !player.isSpectator())
			transactions.click((AbstractContainerMenu) (Object) this, server, () -> original.call(slot, button, input, player));
		else original.call(slot, button, input, player);
	}

	@ModifyExpressionValue(method = "doClick", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/player/Player;drop(Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/util/Prediction;)Lnet/minecraft/world/entity/item/ItemEntity;"))
	private ItemEntity dropped(ItemEntity item, int slot, int button, ContainerInput input, Player player) {
		if (player instanceof ServerPlayer server && item != null && !item.isRemoved()) {
			var stack = item.getItem();
			ObjectEvents.confirmed(server, ObjectEvents.item(DROP, stack, stack.getCount()));
		}
		return item;
	}
}
