package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.ActionLog;
import com.plortinus.comprehensibleinput.LearningLevel;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;

import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.ActionLog.Filter.ALL;
import static com.plortinus.comprehensibleinput.ActionLog.Status.*;

/** Drive the real survival drop, inventory click and projectile paths in one session. */
public final class DropGameTest implements FabricClientGameTest {
	private static final String LINE = "我把东西扔出去了。";

	@Override public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			try (var game = new SurvivalSession(context, world.getServer()::runCommand)) {
				var mod = game.mod;
				// History outlives a test world. A previous world's drop is not a new input.
				lastId = context.computeOnClient(c -> mod.history.find(ALL, LINE).stream()
						.mapToLong(e -> e.id()).max().orElse(0));
				game.held("apple 4");
				game.run("item replace entity @p inventory.0 with wheat 5");
				game.idle();
				context.getInput().pressKey(InputConstants.KEY_Q);
				check(game, "apple", 1, SHOWN);
				context.takeScreenshot("drop-first");
				context.runOnClient(c -> c.gameMode.dropItem(c.player, true));
				check(game, "apple", 3, QUIET);
				context.getInput().pressKey(InputConstants.KEY_E);
				context.waitForScreen(InventoryScreen.class);
				game.click(9, ContainerInput.THROW);
				check(game, "wheat", 1, QUIET);
				game.closeMenu();

				// Outlast even the ordinary 20-second repeat timer by switching items.
				game.held("snowball 16");
				for (int i = 0; i < 15; i++) {
					context.waitTicks(28);
					context.runOnClient(c -> c.gameMode.dropItem(c.player, false));
					check(game, "snowball", 1, QUIET);
				}
				context.waitFor(c -> c.player.getMainHandItem().is(Items.SNOWBALL));
				game.use();
				context.waitFor(c -> mod.caption.visible() && mod.caption.current().action() == THROW_SNOWBALL, 70);
				context.takeScreenshot("drop-use-snowball");
				game.idle();
				game.held("egg 2");
				context.runOnClient(c -> c.gameMode.dropItem(c.player, false));
				check(game, "egg", 1, SHOWN);
				game.use();
				context.waitFor(c -> mod.caption.visible() && mod.caption.current().action() == THROW_EGG, 70);
				game.idle();
				context.runOnClient(c -> mod.selectLevel(LearningLevel.INTERMEDIATE));
				context.getInput().pressKey(InputConstants.KEY_E);
				context.waitForScreen(InventoryScreen.class);
				game.click(9, ContainerInput.THROW);
				check(game, "wheat", 1, SHOWN);
				game.closeMenu();
				game.held("dirt 2");
				context.runOnClient(c -> c.gameMode.dropItem(c.player, false));
				check(game, "dirt", 1, QUIET);
				game.site("stone");
				game.useBlock(Direction.UP);
				context.waitFor(c -> mod.caption.visible() && mod.caption.current().action() == PLACE, 70);
				System.out.println("Drop regression passed: Q, stack, menu, long burst, snowball, egg, placement");
			}
		}
	}

	private long lastId;

	private void check(SurvivalSession game, String item, int count, ActionLog.Status status) {
		var mod = game.mod;
		game.context.waitFor(c -> mod.history.find(ALL, LINE).stream().anyMatch(e -> e.id() > lastId), 30);
		game.context.runOnClient(c -> {
			var entry = mod.history.find(ALL, LINE).getFirst();
			var source = entry.observation().source();
			if (entry.status() != status || source.action() != DROP || source.count() != count
					|| !source.object().equals("item/minecraft:" + item)
					|| !entry.card().sentence().chinese().equals(LINE)
					|| status == SHOWN && (!mod.caption.visible() || !mod.caption.current().chinese().equals(LINE)))
				throw new AssertionError(entry);
			lastId = entry.id();
			System.out.println("Drop " + status + " " + item + " x" + count);
		});
	}
}
