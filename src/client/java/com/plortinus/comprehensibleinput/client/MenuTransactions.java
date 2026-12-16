package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Action;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

import static com.plortinus.comprehensibleinput.Action.*;

/** Only compare changes made by accepted server clicks. Automation between clicks is irrelevant. */
public final class MenuTransactions {
	private static final EquipmentSlot[] WORN = {
			EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
	};

	private record Stack(ItemStack sample) {
		Stack { sample = sample.copyWithCount(1); }
		@Override public int hashCode() { return ItemStack.hashItemAndComponents(sample); }
		@Override public boolean equals(Object obj) {
			return obj instanceof Stack s && ItemStack.isSameItemSameComponents(sample, s.sample);
		}
	}

	private final Map<Stack, Integer> storage = new HashMap<>();
	private final Map<Stack, Integer> inventory = new HashMap<>();

	private void count(AbstractContainerMenu menu, ServerPlayer player, int sign) {
		for (Slot slot : menu.slots) {
			var stack = slot.getItem();
			if (stack.isEmpty()) continue;
			var counts = slot.container == player.getInventory() ? inventory : storage;
			counts.merge(new Stack(stack), sign * stack.getCount(), Integer::sum);
		}
	}

	// Cursor clicks can span several slots. Require opposite deltas across the boundary
	// when the cursor is empty. A drag within one side or an ambiguous swap stays quiet.
	private void transferred(AbstractContainerMenu menu, ServerPlayer player) {
		count(menu, player, 1);
		storage.values().removeIf(n -> n == 0);
		inventory.values().removeIf(n -> n == 0);
		if (!menu.getCarried().isEmpty()) return;
		if (storage.size() == 1 && inventory.size() == 1) {
			var change = storage.entrySet().iterator().next();
			int amount = change.getValue();
			if (inventory.getOrDefault(change.getKey(), 0) == -amount) {
				boolean hopper = menu instanceof HopperMenu;
				Action action = amount > 0 ? (hopper ? PUT_HOPPER : STORE) : (hopper ? TAKE_HOPPER : TAKE_OUT);
				ObjectEvents.confirmed(player, ObjectEvents.item(action, change.getKey().sample, Math.abs(amount)));
			}
		}
		storage.clear();
		inventory.clear();
	}

	private static int owned(AbstractContainerMenu menu, ServerPlayer player, ItemStack type) {
		if (type.isEmpty()) return 0;
		int total = matching(menu.getCarried(), type);
		var inv = player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) total += matching(inv.getItem(i), type);
		return total;
	}

	private static int matching(ItemStack stack, ItemStack type) {
		return ItemStack.isSameItemSameComponents(stack, type) ? stack.getCount() : 0;
	}

	public void click(AbstractContainerMenu menu, ServerPlayer player, Runnable apply) {
		boolean storageMenu = menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu || menu instanceof HopperMenu;
		if (storageMenu) count(menu, player, -1);
		var offhand = player.getOffhandItem().copy();
		var armor = new ItemStack[WORN.length];
		if (menu instanceof InventoryMenu) {
			for (int i = 0; i < WORN.length; i++) armor[i] = player.getItemBySlot(WORN[i]).copy();
		}
		boolean furnace = menu instanceof AbstractFurnaceMenu;
		boolean cutter = menu instanceof StonecutterMenu;
		ItemStack output = furnace ? menu.getSlot(AbstractFurnaceMenu.RESULT_SLOT).getItem().copy()
				: cutter ? menu.getSlot(StonecutterMenu.RESULT_SLOT).getItem().copy() : ItemStack.EMPTY;
		ItemStack fuel = furnace ? menu.getSlot(AbstractFurnaceMenu.FUEL_SLOT).getItem().copy() : ItemStack.EMPTY;
		int before = owned(menu, player, output);
		int input = cutter ? menu.getSlot(StonecutterMenu.INPUT_SLOT).getItem().getCount() : 0;

		apply.run();

		if (storageMenu) transferred(menu, player);
		if (menu instanceof InventoryMenu) {
			for (int i = 0; i < WORN.length; i++) {
				if (!armor[i].isEmpty() && player.getItemBySlot(WORN[i]).isEmpty())
					ObjectEvents.confirmed(player, removed(armor[i], WORN[i]));
			}
		}
		if (!player.getOffhandItem().isEmpty() && !ItemStack.isSameItemSameComponents(offhand, player.getOffhandItem()))
			ObjectEvents.confirmed(player, ObjectEvents.item(OFFHAND, player.getOffhandItem(), 1));

		if (furnace) {
			var added = menu.getSlot(AbstractFurnaceMenu.FUEL_SLOT).getItem();
			if (added.has(DataComponents.COOKING_FUEL) && added.getCount() > matching(fuel, added))
				ObjectEvents.confirmed(player, ADD_FUEL);
			int taken = output.getCount() - matching(menu.getSlot(AbstractFurnaceMenu.RESULT_SLOT).getItem(), output);
			if (taken > 0 && owned(menu, player, output) - before == taken)
				ObjectEvents.confirmed(player, ObjectEvents.item(COLLECT_OUTPUT, output, taken));
		}
		if (cutter && menu.getSlot(StonecutterMenu.INPUT_SLOT).getItem().getCount() < input
				&& owned(menu, player, output) > before) ObjectEvents.confirmed(player, CUT_STONE);
	}

	private static Action removed(ItemStack stack, EquipmentSlot slot) {
		// Pumpkins, mob heads and elytra use the same equipment slots.
		var type = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
		if (!type.getNamespace().equals("minecraft")) return null;
		String id = type.getPath();
		return switch (slot) {
			case HEAD -> id.endsWith("_helmet") ? REMOVE_HELMET : null;
			case CHEST -> id.endsWith("_chestplate") ? REMOVE_CHESTPLATE : null;
			case LEGS -> id.endsWith("_leggings") ? REMOVE_LEGGINGS : null;
			case FEET -> id.endsWith("_boots") ? REMOVE_BOOTS : null;
			default -> null;
		};
	}
}
