package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.Vocabulary;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

// Only the latest incidental pickup competes for speech. Other items can still be reviewed.
public final class ObjectEvents {
	private static Event pending, held;
	private static final LinkedHashSet<Event> pickups = new LinkedHashSet<>();
	private static boolean pickupLast;
	private static LocalPlayer jumper;
	private static double takeoff;

	public static void jump(LocalPlayer player) {
		jumper = player;
		takeoff = player.getY();
	}

	// Consumed on this tick only. A blocked jump, a fall or a held key cannot count as a takeoff.
	static boolean pollJump(LocalPlayer player) {
		boolean jumped = player != null && jumper == player && player.getY() > takeoff && !player.onGround();
		jumper = null;
		return jumped;
	}

	public static void submit(Event event) {
		pickupLast = event != null && event.action() == Action.PICKUP;
		if (pickupLast) pickups.addLast(event);
		else {
			pending = event;
			held = null;
		}
	}

	public static void attack(Event weapon, Event target) {
		submit(target);
		held = weapon;
	}

	// The integrated server can confirm results that a remote client can only predict.
	public static void confirmed(ServerPlayer player, Event event) {
		confirmed(player, event, () -> true);
	}

	static void removedPlant(ServerPlayer player, BlockState before, BooleanSupplier beginner) {
		String object = "block/" + BuiltInRegistries.BLOCK.getKey(before.getBlock());
		Action action = Vocabulary.removedPlant(object, before.getBlock() instanceof CropBlock crop && crop.isMaxAge(before));
		if (action != null) confirmed(player, new Event(action, object, 1), beginner);
	}

	private static void confirmed(ServerPlayer player, Event event, BooleanSupplier enabled) {
		if (event == null) return;
		var server = player.level().getServer();
		var uuid = player.getUUID();
		var client = Minecraft.getInstance();
		client.execute(() -> {
			if (client.getSingleplayerServer() == server && client.player != null
					&& client.player.getUUID().equals(uuid) && enabled.getAsBoolean()) submit(event);
		});
	}

	static void keepLatest() {
		if (pickupLast) {
			pending = held = null;
			while (pickups.size() > 1) pickups.removeFirst();
		} else pickups.clear();
	}

	static void clear() {
		pending = held = null;
		pickups.clear();
		pickupLast = false;
	}

	static List<Event> poll(Vocabulary vocabulary, boolean follow, Consumer<Event> historyOnly) {
		if (!follow) keepLatest();
		var event = pending != null && pending.action() == Action.ATTACK
				? vocabulary.attack(held, pending) : vocabulary.supports(pending) ? pending : null;
		var pickup = pickups.isEmpty() ? null : pickups.removeLast();
		// Wheat and seeds often arrive on the same tick. Do not lose one or queue extra audio.
		for (var earlier : pickups) if (vocabulary.supports(earlier)) historyOnly.accept(earlier);
		var item = vocabulary.supports(pickup) ? pickup : null;
		clear();
		if (event == null) return item == null ? List.of() : List.of(item);
		return item == null ? List.of(event) : List.of(event, item);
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
