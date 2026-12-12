package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

// Client-thread events can arrive several times per tick. Keep only the most recent one.
public final class ObjectEvents {
	private static Event pending, alternate;

	public static void submit(Event event) {
		pending = event;
		alternate = null;
	}

	public static void attack(Event weapon, Event target) {
		submit(weapon);
		alternate = target;
	}

	// The integrated server can confirm results that a remote client can only predict.
	public static void confirmed(ServerPlayer player, Event event) {
		if (event == null) return;
		var server = player.level().getServer();
		var uuid = player.getUUID();
		var client = Minecraft.getInstance();
		client.execute(() -> {
			if (client.getSingleplayerServer() == server && client.player != null
					&& client.player.getUUID().equals(uuid)) submit(event);
		});
	}

	static Event poll(com.plortinus.comprehensibleinput.Vocabulary vocabulary) {
		var event = vocabulary.supports(pending) ? pending : alternate;
		submit(null);
		return event;
	}

	public static Event item(Action action, ItemStack stack, int count) {
		if (stack.isEmpty() || count < 1) return null;
		boolean water = false;
		if (stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION)) {
			var contents = stack.get(DataComponents.POTION_CONTENTS);
			if (contents == null || contents.potion().isEmpty()) return null;
			water = contents.is(Potions.WATER);
		}
		return new Event(action, "item/" + BuiltInRegistries.ITEM.getKey(stack.getItem()), count, water);
	}

	static Event inventory(Inventory inventory, ItemStack held) {
		var selected = item(Action.HAVE, held, 1);
		if (selected == null) return null;
		int count = 0;
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			var stack = inventory.getItem(i);
			if (stack.is(held.getItem()) && selected.equals(item(Action.HAVE, stack, 1))) count += stack.getCount();
		}
		return item(Action.HAVE, held, count);
	}

	public static Event block(Action action, BlockState state) {
		if (state.isAir()) return null;
		return new Event(action, "block/" + BuiltInRegistries.BLOCK.getKey(state.getBlock()), 1);
	}

	static Event target(Minecraft client) {
		if (client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
			return block(Action.LOOK, client.level.getBlockState(hit.getBlockPos()));
		}
		if (client.hitResult instanceof EntityHitResult hit) {
			if (hit.getEntity() instanceof ItemEntity item) return item(Action.LOOK, item.getItem(), item.getItem().getCount());
			return new Event(Action.LOOK, "entity/" + BuiltInRegistries.ENTITY_TYPE.getKey(hit.getEntity().getType()), 1);
		}
		return null;
	}
}
