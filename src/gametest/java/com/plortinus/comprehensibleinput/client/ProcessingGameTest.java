package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import static com.plortinus.comprehensibleinput.Action.*;

public final class ProcessingGameTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			try (var game = new SurvivalSession(context, world.getServer()::runCommand)) {
				context.getInput().pressKey(InputConstants.KEY_E);
				context.waitForScreen(InventoryScreen.class);
				long recipe = game.count(OPEN_RECIPE_BOOK);
				for (int i = 0; i < 2 && game.count(OPEN_RECIPE_BOOK) == recipe; i++) {
					context.runOnClient(c -> Screens.getWidgets(c.gui.screen()).stream()
							.filter(w -> w.getClass().getSimpleName().equals("RecipeBookToggleButton"))
							.map(AbstractButton.class::cast).findFirst().orElseThrow().onPress(null));
					context.waitTicks(5);
				}
				game.expect(OPEN_RECIPE_BOOK, "我打开了配方书。");
				game.closeMenu();
				game.idle();
				game.open("cartography_table");
				game.expect(OPEN_CARTOGRAPHY_TABLE, "我打开了制图台。");
				game.closeMenu();
				game.idle();
				game.open("grindstone");
				game.expect(OPEN_GRINDSTONE, "我打开了砂轮。");
				game.closeMenu();
				game.idle();

				game.run("item replace entity @p inventory.0 with stone");
				game.open("stonecutter");
				context.waitFor(c -> c.player.containerMenu instanceof StonecutterMenu);
				long cut = game.count(CUT_STONE);
				game.click(2, ContainerInput.QUICK_MOVE);
				context.waitFor(c -> ((StonecutterMenu)c.player.containerMenu).hasInputItem());
				context.runOnClient(c -> {
					var menu = c.player.containerMenu;
					if (!menu.clickMenuButton(c.player, 0)) throw new AssertionError("No stonecutting recipe");
					c.gameMode.handleInventoryButtonClick(menu.containerId, 0);
				});
				context.waitFor(c -> c.player.containerMenu.getSlot(1).hasItem());
				game.unchanged(CUT_STONE, cut);
				game.click(1, ContainerInput.QUICK_MOVE);
				game.expect(CUT_STONE, "我用了切石机。");
				game.closeMenu();
				game.idle();

				game.run("experience set @p 30 levels");
				game.run("item replace entity @p inventory.0 with book");
				game.run("item replace entity @p inventory.1 with lapis_lazuli 3");
				game.open("enchanting_table");
				context.waitFor(c -> c.player.containerMenu instanceof EnchantmentMenu);
				game.click(2, ContainerInput.QUICK_MOVE);
				game.click(3, ContainerInput.QUICK_MOVE);
				context.waitFor(c -> ((EnchantmentMenu)c.player.containerMenu).costs[0] > 0);
				context.runOnClient(c -> c.gameMode.handleInventoryButtonClick(c.player.containerMenu.containerId, 0));
				game.expect(ENCHANT, "我附魔了。");
				game.closeMenu();
			}
		}
	}
}
