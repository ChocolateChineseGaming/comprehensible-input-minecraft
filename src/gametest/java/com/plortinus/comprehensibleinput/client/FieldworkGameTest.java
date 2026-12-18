package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;

import static com.plortinus.comprehensibleinput.Action.*;

public final class FieldworkGameTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			try (var game = new SurvivalSession(context, world.getServer()::runCommand)) {
				game.held("bucket");
				long fills = game.count(FILL_WATER);
				game.site("stone");
				game.use();
				context.waitTicks(6);
				game.unchanged(FILL_WATER, fills);
				game.run("fill -1 170 2 1 170 4 glass");
				game.run("setblock 0 170 2 air");
				game.site("water");
				game.use();
				context.waitFor(c -> c.player.getMainHandItem().is(Items.WATER_BUCKET));
				game.expect(FILL_WATER, "我打了一桶水。");
				game.use();
				context.waitFor(c -> c.player.getMainHandItem().is(Items.BUCKET));
				game.expect(POUR_WATER, "我把水倒出来了。");
				game.run("fill -2 170 1 2 170 5 air");

				game.held("fishing_rod");
				game.use();
				game.expect(CAST_LINE, "我抛出了鱼线。");
				long caught = game.count(CATCH_FISH);
				game.use();
				game.expect(REEL_IN, "我收回了鱼线。");
				game.unchanged(CATCH_FISH, caught);

				game.held("bone_meal 4");
				game.run("setblock 0 169 3 farmland[moisture=7]");
				game.site("wheat[age=0]");
				game.useBlock(Direction.UP);
				game.expect(FERTILIZE, "我施肥了。");
				game.held("air");
				game.run("setblock 0 169 3 dirt");
				game.site("sweet_berry_bush[age=3]");
				game.useBlock(Direction.NORTH);
				game.expect(PICK_BERRIES, "我摘了浆果。");
				game.site("air");

				game.run("summon cow 0.5 170 2.4 {NoAI:1b}");
				context.waitFor(c -> !c.level.getEntitiesOfClass(Cow.class, c.player.getBoundingBox().inflate(4)).isEmpty());
				var cow = context.computeOnClient(c -> c.level.getEntitiesOfClass(Cow.class,
						c.player.getBoundingBox().inflate(4)).getFirst());
				game.held("wheat 2");
				context.runOnClient(c -> c.gameMode.interact(c.player, cow, new EntityHitResult(cow), InteractionHand.MAIN_HAND));
				game.expect(FEED, "我喂了牛。");
				long fed = game.count(FEED);
				context.runOnClient(c -> c.gameMode.interact(c.player, cow, new EntityHitResult(cow), InteractionHand.MAIN_HAND));
				context.waitTicks(5);
				game.unchanged(FEED, fed);
				game.held("bucket");
				context.runOnClient(c -> c.gameMode.interact(c.player, cow, new EntityHitResult(cow), InteractionHand.MAIN_HAND));
				context.waitFor(c -> c.player.getMainHandItem().is(Items.MILK_BUCKET));
				game.expect(MILK, "我拿到牛奶了。");

				long drinks = game.count(FINISH_MILK);
				game.use();
				context.waitTicks(6);
				context.runOnClient(c -> c.gameMode.releaseUsingItem(c.player));
				context.waitTicks(5);
				game.unchanged(FINISH_MILK, drinks);
				context.runOnClient(c -> c.options.keyUse.setDown(true));
				context.waitFor(c -> c.player.getMainHandItem().is(Items.BUCKET), 85);
				context.runOnClient(c -> c.options.keyUse.setDown(false));
				game.expect(FINISH_MILK, "我喝完奶了。");

				game.held("torch");
				context.getInput().pressKey(InputConstants.KEY_F);
				game.expect(SWAP_HANDS, "我换手了。");
				context.runOnClient(c -> {
					if (!c.player.getOffhandItem().is(Items.TORCH)) throw new AssertionError("Offhand did not change");
				});
				game.held("snowball");
				game.use();
				game.expect(THROW_SNOWBALL, "我把雪球丢出去了。");
			}
		}
	}
}
