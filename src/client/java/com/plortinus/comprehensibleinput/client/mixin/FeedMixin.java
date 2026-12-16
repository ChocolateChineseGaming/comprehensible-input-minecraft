package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.Vocabulary.Event;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static com.plortinus.comprehensibleinput.Action.*;

@Mixin(Animal.class)
abstract class FeedMixin {
	// Both server paths (breeding food, growing a baby) actually use the food.
	@Inject(method = "mobInteract", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/animal/Animal;usePlayerItem(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/ItemStack;)V"))
	private void fed(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> ci) {
		if (player instanceof ServerPlayer server) {
			var id = BuiltInRegistries.ENTITY_TYPE.getKey(((Animal) (Object) this).getType());
			ObjectEvents.confirmed(server, new Event(FEED, "entity/" + id, 1));
		}
	}
}
