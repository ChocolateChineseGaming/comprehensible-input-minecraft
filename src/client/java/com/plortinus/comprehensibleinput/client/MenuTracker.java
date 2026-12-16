package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.world.inventory.AbstractFurnaceMenu;

import static com.plortinus.comprehensibleinput.Action.*;

/** Follow a real screen once, including recipe-book relayouts and GUI scale changes. */
final class MenuTracker {
	private Screen previous;
	private int ticks;
	private String storage;
	private boolean used;
	private boolean readyToStart;
	private int villagerTicks;

	static boolean readable(Screen screen) {
		return screen instanceof AbstractContainerScreen<?> && !(screen instanceof CreativeModeInventoryScreen)
				|| screen instanceof BookViewScreen;
	}

	// Written books pause the integrated server, but their UI is still open for reading.
	static boolean paused(Minecraft client) {
		return client.isPaused() && !(client.gui.screen() instanceof BookViewScreen);
	}

	void reset() {
		previous = null;
		storage = null;
		ticks = villagerTicks = 0;
		used = false;
		readyToStart = false;
	}

	void observed(Action action) {
		if (action == TALK_VILLAGER) villagerTicks = 12;
		if (action.inMenu()) used = true;
	}

	void opened(Event event) {
		if (event.action() == OPEN) storage = event.object();
		observed(event.action());
	}

	/** A quick glance should not chatter. Never infer a container from its title. */
	Event tick(Minecraft client, boolean playing) {
		if (client.player == null || !client.player.isAlive() || client.player.isSpectator()
				|| client.gui.overlay() != null || paused(client)) {
			reset();
			return null;
		}
		var screen = client.gui.screen();
		if (villagerTicks > 0) villagerTicks--;
		Event closed = null;
		if (previous != screen) {
			if (playing && ticks >= 6) {
				if (previous instanceof InventoryScreen) ObjectEvents.fact(CLOSE_INVENTORY);
				if (storage != null) closed = new Event(CLOSE_STORAGE, storage, 1);
			}
			previous = screen;
			storage = null;
			used = false;
			readyToStart = false;
			ticks = 0;
		}
		if (readable(screen) && ++ticks == 4 && !used) {
			// Vanilla creates the client menu after it has accepted the interaction.
			// The dispenser/dropper screens share a class and are handled by their separate statistics.
			ObjectEvents.fact(switch (screen) {
				case InventoryScreen ignored -> OPEN_INVENTORY;
				case CraftingScreen ignored -> OPEN_CRAFTING_TABLE;
				case FurnaceScreen ignored -> OPEN_FURNACE;
				case BlastFurnaceScreen ignored -> OPEN_BLAST_FURNACE;
				case SmokerScreen ignored -> OPEN_SMOKER;
				case BrewingStandScreen ignored -> OPEN_BREWING_STAND;
				case HopperScreen ignored -> OPEN_HOPPER;
				case AbstractMountInventoryScreen<?> ignored -> MOUNT_INVENTORY;
				case GrindstoneScreen ignored -> OPEN_GRINDSTONE;
				case CartographyTableScreen ignored -> OPEN_CARTOGRAPHY_TABLE;
				case LecternScreen ignored -> READ_LECTERN;
				case BookViewScreen ignored -> OPEN_BOOK;
				case MerchantScreen ignored -> villagerTicks == 0 ? TRADE_MENU : null;
				default -> null;
			});
		}
		if (screen instanceof AbstractFurnaceScreen<?> furnace && ticks >= 4) {
			AbstractFurnaceMenu menu = furnace.getMenu();
			// Fuel can burn without cooking anything. Wait for actual recipe progress.
			if (readyToStart && menu.isLit() && menu.getBurnProgress() > 0) ObjectEvents.fact(START_SMELTING);
			if (menu.getBurnProgress() > 0) readyToStart = false;
			else if (!menu.isLit()) readyToStart = true;
		}
		return closed;
	}
}
