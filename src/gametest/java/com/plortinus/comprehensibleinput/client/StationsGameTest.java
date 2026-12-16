package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import static com.plortinus.comprehensibleinput.Action.*;

public final class StationsGameTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			try (var game = new SurvivalSession(context, world.getServer()::runCommand)) {
				game.run("tp @p 0.5 170 0.5 0 -89");
				context.waitFor(c -> c.hitResult != null && c.hitResult.getType() == HitResult.Type.MISS);
				long lookup = game.count(LOOK);
				context.getInput().pressKey(InputConstants.KEY_TAB);
				context.waitTicks(6);
				game.unchanged(LOOK, lookup);
				context.takeScreenshot("survival-tab-miss");

				game.open("crafting_table");
				game.expect(OPEN_CRAFTING_TABLE, "我打开了工作台。");
				game.closeMenu();
				game.idle();
				game.open("brewing_stand");
				game.expect(OPEN_BREWING_STAND, "我打开了酿造台。");
				game.closeMenu();
				game.idle();
				game.open("blast_furnace");
				game.expect(OPEN_BLAST_FURNACE, "我打开了高炉。");
				game.closeMenu();
				game.idle();
				game.open("smoker");
				game.expect(OPEN_SMOKER, "我打开了烟熏炉。");
				game.closeMenu();
				game.idle();
				game.open("dropper");
				game.expect(OPEN_DROPPER, "我打开了投掷器。");
				game.closeMenu();
				game.idle();
				game.open("dispenser");
				game.expect(OPEN_DISPENSER, "我打开了发射器。");
				game.closeMenu();
				game.idle();

				game.site("air");
				game.run("item replace entity @p inventory.0 with wheat 20");
				game.run("summon villager 0.5 170 2.4 {NoAI:1b,VillagerData:{profession:\"minecraft:farmer\","
						+ "level:2,type:\"minecraft:plains\"},Offers:{Recipes:[{buy:{id:\"minecraft:wheat\",count:20},"
						+ "sell:{id:\"minecraft:emerald\",count:1},maxUses:8}]}}");
				context.waitFor(c -> !c.level.getEntitiesOfClass(Villager.class, c.player.getBoundingBox().inflate(4)).isEmpty());
				var villager = context.computeOnClient(c -> c.level.getEntitiesOfClass(Villager.class,
						c.player.getBoundingBox().inflate(4)).getFirst());
				long trade = game.count(TRADE);
				context.runOnClient(c -> c.gameMode.interact(c.player, villager,
						new EntityHitResult(villager), InteractionHand.MAIN_HAND));
				context.waitForScreen(MerchantScreen.class);
				game.expect(TALK_VILLAGER, "我和村民说话了。");
				game.unchanged(TRADE, trade);
				game.click(3, ContainerInput.PICKUP);
				game.click(0, ContainerInput.PICKUP);
				context.waitFor(c -> c.player.containerMenu.getSlot(2).getItem().is(Items.EMERALD));
				game.unchanged(TRADE, trade);
				game.click(2, ContainerInput.PICKUP);
				game.expect(TRADE, "我交易成功了。");
				game.click(3, ContainerInput.PICKUP);
				game.closeMenu();
				game.unchanged(TRADE, trade + 1);
			}
		}
	}
}
