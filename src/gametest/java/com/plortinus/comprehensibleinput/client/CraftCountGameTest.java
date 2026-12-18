package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.ActionLog;
import com.plortinus.comprehensibleinput.LearningLevel;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;

import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.ActionLog.Filter.ALL;

/** Check actual server results and the matching packaged sound while the inventory is still open. */
public final class CraftCountGameTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			try (var game = new SurvivalSession(context, world.getServer()::runCommand)) {
				planks(game, 1, ContainerInput.PICKUP, "我做了四块木板。");
				planks(game, 2, ContainerInput.QUICK_MOVE, "我做了几块木板。");
				planks(game, 1, ContainerInput.QUICK_MOVE, "我做了四块木板。");
				for (var level : new LearningLevel[]{LearningLevel.BEGINNER, LearningLevel.INTERMEDIATE}) {
					game.idle();
					context.runOnClient(c -> game.mod.selectLevel(level));
					game.held("apple");
					game.idle();
					context.getInput().pressKey(InputConstants.KEY_Q);
					game.expect(DROP, "我把东西扔出去了。");
					game.finishSpeech();
					game.run("kill @e[type=item]");
					context.waitTicks(215);
				}
			}
		}
	}

	private void planks(SurvivalSession game, int logs, ContainerInput method, String expected) {
		var context = game.context;
		game.run("clear @p");
		game.run("item replace entity @p inventory.0 with oak_log " + logs);
		context.waitFor(c -> c.player.inventoryMenu.getSlot(9).getItem().getCount() == logs
				&& c.player.inventoryMenu.getSlot(9).getItem().is(Items.OAK_LOG));
		context.getInput().pressKey(InputConstants.KEY_E);
		context.waitForScreen(InventoryScreen.class);
		var before = game.count(CRAFT);
		game.click(9, ContainerInput.PICKUP);
		game.click(1, ContainerInput.PICKUP);
		context.waitFor(c -> c.player.inventoryMenu.getSlot(0).getItem().is(Items.OAK_PLANKS));
		game.idle();
		game.unchanged(CRAFT, before);
		game.click(0, method);
		game.expect(CRAFT, expected);
		context.runOnClient(c -> {
			var entry = game.mod.history.find(ALL, "").stream()
					.filter(e -> e.card().sentence().action() == CRAFT).findFirst().orElseThrow();
			var output = entry.observation().source();
			int actual = method == ContainerInput.PICKUP ? c.player.inventoryMenu.getCarried().getCount()
					: c.player.getInventory().countItem(Items.OAK_PLANKS);
			if (!(c.gui.screen() instanceof InventoryScreen) || actual != logs * 4
					|| output.count() != actual || !output.object().equals("item/minecraft:oak_planks"))
				throw new AssertionError(method + " " + actual + " " + entry);
			System.out.println("Craft verified " + method + " x" + actual + " " + expected);
		});
		game.unchanged(CRAFT, before + 1);
		if (method == ContainerInput.PICKUP) game.click(9, ContainerInput.PICKUP);
		game.finishSpeech();
		game.closeMenu();
		context.waitTicks(211);
	}
}
