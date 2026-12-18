package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.SentenceLibrary;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.FurnaceScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.item.Items;
import static net.minecraft.world.inventory.ContainerInput.PICKUP;
import static net.minecraft.world.inventory.ContainerInput.QUICK_MOVE;

import static com.plortinus.comprehensibleinput.Action.*;

public final class StorageGameTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			try (var game = new SurvivalSession(context, world.getServer()::runCommand)) {
				context.getInput().pressKey(InputConstants.KEY_E);
				context.waitForScreen(InventoryScreen.class);
				game.expect(OPEN_INVENTORY, "我打开了背包。");
				game.idle();
				game.closeMenu();
				game.expect(CLOSE_INVENTORY, "我收起了背包。");
				game.idle();

				game.run("item replace entity @p inventory.0 with oak_log 3");
				// Reproduce opening a chest during an automatic time update.
				var ambient = SentenceLibrary.load().actions().get(TIME_NOON).getFirst();
				context.runOnClient(c -> game.mod.announce(ambient));
				context.waitFor(c -> game.mod.caption.current() != null && game.mod.caption.current().action() == TIME_NOON);
				game.open("chest[facing=north]");
				context.waitForScreen(ContainerScreen.class);
				game.expect(OPEN, "我打开了箱子。");
				long stored = game.count(STORE), taken = game.count(TAKE_OUT);
				game.click(27, PICKUP);
				game.click(28, PICKUP);
				game.unchanged(STORE, stored);
				game.unchanged(TAKE_OUT, taken);
				game.click(28, QUICK_MOVE);
				game.expect(STORE, "我把木头放进去了。");
				game.click(0, PICKUP);
				game.click(1, PICKUP);
				game.unchanged(TAKE_OUT, taken);
				game.unchanged(STORE, stored + 1);
				game.click(1, PICKUP);
				game.click(28, PICKUP);
				game.expect(TAKE_OUT, "我拿出了木头。");
				game.idle();
				game.closeMenu();
				game.expect(CLOSE_STORAGE, "我关上了箱子。");
				game.idle();

				game.run("setblock 0 170 3 chest[type=left,facing=north] strict");
				game.run("setblock 1 170 3 chest[type=right,facing=north] strict");
				game.run("item replace entity @p inventory.0 with apple");
				context.waitTicks(5);
				game.useBlock(net.minecraft.core.Direction.NORTH);
				context.waitForScreen(ContainerScreen.class);
				context.waitFor(c -> c.player.containerMenu.slots.size() == 90);
				game.click(54, QUICK_MOVE);
				game.expect(STORE, "我把苹果放进去了。");
				context.takeScreenshot("survival-double-chest");
				game.closeMenu();
				game.idle();

				game.run("item replace entity @p inventory.0 with wheat 5");
				game.open("hopper");
				context.waitForScreen(HopperScreen.class);
				game.expect(OPEN_HOPPER, "我打开了漏斗。");
				game.click(5, QUICK_MOVE);
				game.expect(PUT_HOPPER, "我把小麦放进去了。");
				game.click(0, QUICK_MOVE);
				game.expect(TAKE_HOPPER, "我拿出了小麦。");
				game.closeMenu();
				game.idle();

				game.run("item replace entity @p inventory.0 with raw_iron");
				game.run("item replace entity @p inventory.1 with coal");
				game.run("item replace entity @p inventory.2 with bucket");
				game.open("furnace");
				context.waitForScreen(FurnaceScreen.class);
				game.expect(OPEN_FURNACE, "我打开了熔炉。");
				long fuel = game.count(ADD_FUEL), output = game.count(COLLECT_OUTPUT);
				long started = game.count(START_SMELTING);
				game.click(5, PICKUP);
				game.click(1, PICKUP);
				game.unchanged(ADD_FUEL, fuel);
				game.unchanged(START_SMELTING, started);
				game.click(1, QUICK_MOVE);
				game.click(3, QUICK_MOVE);
				game.click(4, QUICK_MOVE);
				game.expect(ADD_FUEL, "我加了些煤。");
				context.waitFor(c -> c.player.containerMenu.getSlot(2).getItem().is(Items.IRON_INGOT), 300);
				if (game.count(START_SMELTING) != started + 1) throw new AssertionError("Expected one smelting start");
				game.unchanged(COLLECT_OUTPUT, output);
				game.click(2, QUICK_MOVE);
				game.expect(COLLECT_OUTPUT, "我取出了铁锭。");
				game.closeMenu();
				game.unchanged(COLLECT_OUTPUT, output + 1);
			}
		}
	}
}
