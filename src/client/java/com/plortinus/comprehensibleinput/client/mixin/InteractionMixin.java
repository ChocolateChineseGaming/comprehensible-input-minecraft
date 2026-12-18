package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import com.plortinus.comprehensibleinput.client.GearDetector;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import com.plortinus.comprehensibleinput.client.SpearAttack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
abstract class InteractionMixin {
	// Remote clients can witness the local thrust, but cannot attribute server damage.
	@Inject(method = "piercingAttack", at = @At("RETURN"))
	private void remoteJab(CallbackInfo ci) {
		var client = Minecraft.getInstance();
		var player = client.player;
		if (client.getSingleplayerServer() == null && player != null && !player.isSpectator()
				&& SpearAttack.spear(player.getMainHandItem())) ObjectEvents.fact(Action.SPEAR_JAB);
	}

	// This is an attack request against an entity. It proves neither contact nor damage.
	@Inject(method = "attack", at = @At("HEAD"))
	private void attackRequested(Player player, Entity target, CallbackInfo ci) {
		if (target instanceof EnderDragonPart part) target = part.parentMob;
		if (player != Minecraft.getInstance().player || player.isSpectator() || !(target instanceof LivingEntity)) return;
		var held = ObjectEvents.item(Action.STRIKE, player.getMainHandItem(), 1);
		var entity = new Event(Action.ATTACK, "entity/" + BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()), 1);
		ObjectEvents.attack(held, entity);
	}

	// Fast tools can remove the block before even one client tick has elapsed.
	@Inject(method = "destroyBlock", at = @At("HEAD"))
	private void fastTool(BlockPos pos, CallbackInfoReturnable<Boolean> ci) {
		var client = Minecraft.getInstance();
		var player = client.player;
		if (player == null || player.isSpectator() || player.getAbilities().instabuild) return;
		var event = GearDetector.breaking(player.level().getBlockState(pos), player.getMainHandItem());
		if (event != null) ObjectEvents.submit(event);
	}
}
