package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.Vocabulary.Event;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.advancements.triggers.TameAnimalTrigger;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static com.plortinus.comprehensibleinput.Action.*;

@Mixin(TameAnimalTrigger.class)
abstract class TamingMixin {
	// The trigger receives the actual owner and animal, including successful horse taming.
	@Inject(method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/entity/animal/Animal;)V",
			at = @At("HEAD"))
	private void tamed(ServerPlayer player, Animal animal, CallbackInfo ci) {
		var id = BuiltInRegistries.ENTITY_TYPE.getKey(animal.getType());
		ObjectEvents.confirmed(player, new Event(TAME, "entity/" + id, 1));
	}
}
