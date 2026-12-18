package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.Vocabulary;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumMap;
import java.util.function.Consumer;

import static com.plortinus.comprehensibleinput.Action.*;

public final class GearDetector {
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private final EnumMap<EquipmentSlot, Item> worn = new EnumMap<>(EquipmentSlot.class);

	void reset() { worn.clear(); }

	// Hotbar selection and durability updates never imply a change of armor.
	Event changedArmor(LocalPlayer player, Vocabulary vocabulary, Consumer<Event> historyOnly) {
		Event latest = null;
		for (var slot : ARMOR) {
			var stack = player.getItemBySlot(slot);
			var old = worn.put(slot, stack.getItem());
			if (old == null || old == stack.getItem() || stack.isEmpty() || player.isSpectator()) continue;
			var event = ObjectEvents.item(slot == EquipmentSlot.HEAD ? WEAR_HEAD : WEAR_ARMOR, stack, 1);
			if (!vocabulary.supports(event)) continue;
			if (latest != null) historyOnly.accept(latest);
			latest = event;
		}
		return latest;
	}

	static Event active(Minecraft client) {
		var player = client.player;
		if (player.isSpectator()) return null;
		if (player.isUsingItem()) {
			var stack = player.getUseItem();
			if (stack.is(Items.SHIELD) && player.isBlocking()) return ObjectEvents.item(GUARD, stack, 1);
			Action use = switch (stack.getUseAnimation()) {
				case BOW -> DRAW_BOW;
				case CROSSBOW -> LOAD_CROSSBOW;
				case TRIDENT -> RAISE_TRIDENT;
				case SPEAR -> SpearAttack.spear(stack) ? RAISE_SPEAR : null;
				case SPYGLASS -> SPY;
				case TOOT_HORN -> HORN;
				case BRUSH -> BRUSH;
				default -> null;
			};
			return use == null ? null : ObjectEvents.item(use, stack, 1);
		}
		var state = ActionDetector.destroyTarget(client);
		return state == null ? null : breaking(state, player.getMainHandItem());
	}

	public static Event breaking(BlockState state, ItemStack stack) {
		if (stack.isEmpty()) return null;
		var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
		if (!key.getNamespace().equals("minecraft")) return null;
		if (key.getPath().endsWith("_pickaxe") && state.is(BlockTags.MINEABLE_WITH_PICKAXE))
			return ObjectEvents.block(PICKAXE_MINING, state);
		if (key.getPath().endsWith("_shovel") && state.is(BlockTags.MINEABLE_WITH_SHOVEL))
			return ObjectEvents.block(SHOVELING, state);
		if (stack.is(Items.SHEARS) && state.is(BlockTags.LEAVES)) return ObjectEvents.block(CLIPPING, state);
		return null;
	}
}
