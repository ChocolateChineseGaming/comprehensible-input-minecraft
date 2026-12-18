package com.plortinus.comprehensibleinput.client;

import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import static com.plortinus.comprehensibleinput.Action.*;

public final class UtilityBlocksGameTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			try (var game = new SurvivalSession(context, world.getServer()::runCommand)) {
				game.held("water_bucket");
				game.open("cauldron");
				context.waitFor(c -> c.player.getMainHandItem().is(Items.BUCKET));
				game.expect(FILL_CAULDRON, "我把锅装满了。");
				game.held("leather_chestplate[dyed_color=16711680]");
				game.useBlock(Direction.UP);
				game.expect(WASH_ARMOR, "我洗掉了染料。");
				long washed = game.count(WASH_ARMOR);
				game.useBlock(Direction.UP);
				context.waitTicks(5);
				game.unchanged(WASH_ARMOR, washed);

				game.held("bucket");
				game.site("powder_snow");
				game.use();
				context.waitFor(c -> c.player.getMainHandItem().is(Items.POWDER_SNOW_BUCKET));
				game.expect(SCOOP_SNOW, "我装了一桶雪。");
				game.held("cactus");
				game.open("flower_pot");
				game.expect(POT_FLOWER, "花盆里有东西了。");
				game.held("music_disc_cat");
				game.open("jukebox");
				game.expect(START_RECORD, "我放了唱片。");
				game.held("air");
				game.site("note_block");
				context.runOnClient(c -> {
					c.gameMode.startDestroyBlock(SurvivalSession.SITE, Direction.NORTH);
					c.gameMode.stopDestroyBlock();
				});
				game.expect(PLAY_NOTE, "我敲了音符盒。");

				long cake = game.count(EAT_CAKE);
				game.open("cake");
				context.waitTicks(6);
				game.unchanged(EAT_CAKE, cake);
				game.run("effect give @p hunger 3 80 true");
				context.waitFor(c -> c.player.getFoodData().getFoodLevel() < 20);
				game.useBlock(Direction.UP);
				game.expect(EAT_CAKE, "我吃了蛋糕。");
				game.held("written_book[written_book_content={title:'Test',author:'Test',pages:['Page']}]");
				game.open("lectern");
				context.waitFor(c -> c.player.getMainHandItem().isEmpty());
				game.idle();
				game.useBlock(Direction.UP);
				game.expect(READ_LECTERN, "我打开了讲台上的书。");
				game.closeMenu();
			}
		}
	}
}
