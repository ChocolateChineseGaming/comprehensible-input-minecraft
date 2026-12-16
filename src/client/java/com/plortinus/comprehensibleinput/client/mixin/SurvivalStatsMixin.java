package com.plortinus.comprehensibleinput.client.mixin;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import com.plortinus.comprehensibleinput.client.ObjectEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static com.plortinus.comprehensibleinput.Action.*;

@Mixin(ServerPlayer.class)
abstract class SurvivalStatsMixin {
	// Server awards are local-player filtered and never requested from a remote server.
	@Inject(method = "awardStat(Lnet/minecraft/stats/Stat;I)V", at = @At("RETURN"))
	private void confirmedStat(Stat<?> stat, int amount, CallbackInfo ci) {
		if (amount <= 0) return;
		var player = (ServerPlayer) (Object) this;
		if (stat.getType() == Stats.CUSTOM) {
			ObjectEvents.confirmed(player, custom((Identifier) stat.getValue()));
		} else if (stat.getType() == Stats.ITEM_USED && stat.getValue() instanceof Item item) {
			ObjectEvents.confirmed(player, used(item));
		} else if (stat.getType() == Stats.ITEM_BROKEN && stat.getValue() instanceof Item item) {
			String id = BuiltInRegistries.ITEM.getKey(item).getPath();
			if (id.endsWith("_pickaxe") || id.endsWith("_shovel") || id.endsWith("_axe") || id.endsWith("_hoe")
					|| item == Items.SHEARS || item == Items.FISHING_ROD || item == Items.FLINT_AND_STEEL)
				ObjectEvents.confirmed(player, TOOL_BROKE);
		} else if (stat.getType() == Stats.ENTITY_KILLED && stat.getValue() instanceof EntityType<?> type) {
			// A generic MOB_KILLS counter would lose the actual target.
			if (type != EntityTypes.PLAYER && type != EntityTypes.ARMOR_STAND && type != EntityTypes.MANNEQUIN)
				ObjectEvents.confirmed(player, new Event(DEFEAT, "entity/" + BuiltInRegistries.ENTITY_TYPE.getKey(type), 1));
		}
	}

	// Vanilla sends this confirmation only for a different, non-null respawn location.
	@Inject(method = "setRespawnPosition", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerPlayer;sendSystemMessage(Lnet/minecraft/network/chat/Component;)V"))
	private void spawnChanged(ServerPlayer.RespawnConfig spawn, boolean notify, CallbackInfo ci) {
		ObjectEvents.confirmed((ServerPlayer) (Object) this, SET_SPAWN);
	}

	@Unique
	private static Action custom(Identifier id) {
		if (id.equals(Stats.TRADED_WITH_VILLAGER)) return TRADE;
		if (id.equals(Stats.INSPECT_DROPPER)) return OPEN_DROPPER;
		if (id.equals(Stats.INSPECT_DISPENSER)) return OPEN_DISPENSER;
		if (id.equals(Stats.EAT_CAKE_SLICE)) return EAT_CAKE;
		if (id.equals(Stats.INTERACT_WITH_CAMPFIRE)) return ADD_CAMPFIRE;
		if (id.equals(Stats.FISH_CAUGHT)) return CATCH_FISH;
		if (id.equals(Stats.ANIMALS_BRED)) return BREED;
		if (id.equals(Stats.POT_FLOWER)) return POT_FLOWER;
		if (id.equals(Stats.ENCHANT_ITEM)) return ENCHANT;
		if (id.equals(Stats.PLAY_NOTEBLOCK)) return PLAY_NOTE;
		if (id.equals(Stats.PLAY_RECORD)) return START_RECORD;
		if (id.equals(Stats.FILL_CAULDRON)) return FILL_CAULDRON;
		if (id.equals(Stats.CLEAN_ARMOR)) return WASH_ARMOR;
		if (id.equals(Stats.CLEAN_BANNER)) return WASH_BANNER;
		if (id.equals(Stats.DAMAGE_DEALT)) return HIT_TARGET;
		return null;
	}

	@Unique
	private static Action used(Item item) {
		if (item == Items.FISHING_ROD) return CAST_LINE;
		if (item == Items.EGG || item == Items.BROWN_EGG || item == Items.BLUE_EGG) return THROW_EGG;
		if (item == Items.SNOWBALL) return THROW_SNOWBALL;
		if (item == Items.ENDER_PEARL) return THROW_PEARL;
		if (item == Items.SPLASH_POTION || item == Items.LINGERING_POTION) return THROW_POTION;
		if (item == Items.MAP) return MAKE_MAP;
		if (item == Items.ENDER_EYE) return THROW_EYE;
		if (item == Items.FIREWORK_ROCKET) return LAUNCH_FIREWORK;
		if (item == Items.WIND_CHARGE) return THROW_WIND;
		if (item == Items.EXPERIENCE_BOTTLE) return THROW_EXPERIENCE;
		return null;
	}
}
