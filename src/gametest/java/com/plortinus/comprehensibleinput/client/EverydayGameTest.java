package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;

import static com.plortinus.comprehensibleinput.Action.*;

public final class EverydayGameTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			try (var game = new SurvivalSession(context, world.getServer()::runCommand)) {
				game.run("item replace entity @p inventory.0 with torch");
				game.run("item replace entity @p inventory.1 with wheat");
				game.run("item replace entity @p inventory.2 with water_bucket");
				game.run("item replace entity @p inventory.3 with milk_bucket");
				game.run("item replace entity @p inventory.4 with cod_bucket");
				game.run("item replace entity @p inventory.5 with honey_bottle 3");
				game.run("item replace entity @p armor.head with iron_helmet");
				context.waitFor(c -> c.player.inventoryMenu.getSlot(5).getItem().is(Items.IRON_HELMET));
				context.getInput().pressKey(InputConstants.KEY_E);
				context.waitForScreen(InventoryScreen.class);
				long removed = game.count(REMOVE_HELMET);
				game.click(9, ContainerInput.PICKUP);
				game.click(45, ContainerInput.PICKUP);
				game.expect(OFFHAND, "我用副手拿着火把。");
				long swaps = game.count(SWAP_HANDS), both = game.count(SWAP_BOTH), fills = game.count(FILL_WATER);
				int slot = 11;
				for (String text : new String[]{"我拿着一桶水。", "我提着一桶牛奶。", "桶里有一条鱼。", "瓶子里有蜂蜜。"}) {
					game.idle();
					game.click(slot, ContainerInput.PICKUP);
					game.click(45, ContainerInput.PICKUP);
					game.click(slot++, ContainerInput.PICKUP);
					game.expect(OFFHAND, text);
					context.takeScreenshot("offhand-container-" + (slot - 11));
				}
				game.unchanged(SWAP_HANDS, swaps);
				game.unchanged(SWAP_BOTH, both);
				game.unchanged(FILL_WATER, fills);
				game.unchanged(REMOVE_HELMET, removed);
				game.click(45, ContainerInput.PICKUP);
				game.click(9, ContainerInput.PICKUP);
				game.click(5, ContainerInput.QUICK_MOVE);
				game.expect(REMOVE_HELMET, "我摘下了头盔。");
				game.click(10, ContainerInput.THROW);
				game.expect(DROP, "我把东西扔出去了。");
				game.closeMenu();
				game.idle();

				game.run("execute at @p run summon experience_orb ~ ~ ~ {Value:1s}");
				game.expect(GAIN_XP, "我得到了经验值。");
				game.idle();
				game.run("execute at @p run summon experience_orb ~ ~ ~ {Value:7s}");
				game.expect(GAIN_LEVEL, "我升级了。");
				game.idle();

				game.site("torch");
				context.runOnClient(c -> c.gameMode.startDestroyBlock(SurvivalSession.SITE, Direction.NORTH));
				context.waitFor(c -> c.level.getBlockState(SurvivalSession.SITE).isAir());
				game.expect(FINISH_REMOVE, "我打掉了火把。");
				game.held("wheat_seeds 4");
				game.open("composter");
				game.expect(ADD_COMPOST, "我加了堆肥材料。");
				game.held("air");
				game.open("composter[level=8]");
				game.expect(TAKE_COMPOST, "我取出了骨粉。");
				game.held("beef");
				game.site("campfire");
				game.useBlock(Direction.UP);
				game.expect(ADD_CAMPFIRE, "我把食物放上去了。");

				game.held("minecart");
				game.site("rail");
				game.useBlock(Direction.UP);
				game.expect(PLACE_MINECART, "我放下了矿车。");
				game.held("egg");
				game.use();
				game.expect(THROW_EGG, "我扔了鸡蛋。");

				game.idle();
				game.held("written_book[written_book_content={title:'Test',author:'Test',pages:['Page']}]");
				game.use();
				game.expect(OPEN_BOOK, "我打开了书。");
				game.closeMenu();
			}
		}
	}
}
