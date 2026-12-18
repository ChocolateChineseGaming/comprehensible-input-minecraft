package com.plortinus.comprehensibleinput.client;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;

import static com.plortinus.comprehensibleinput.Action.*;

public final class SurvivalTransitionsGameTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			try (var game = new SurvivalSession(context, world.getServer()::runCommand)) {
				try {
					game.run("fill -4 168 1 4 169 20 stone");
					game.run("fill -3 169 2 3 169 17 water");
					context.waitTicks(6);
					context.runOnClient(c -> c.options.keyUp.setDown(true));
					game.expect(ENTER_WATER, "我进水里了。");
					game.expect(WADE, "我在水里走。");
					context.runOnClient(c -> c.options.keyUp.setDown(false));
					game.idle();
					game.run("tp @p 0.5 169 16.8 0 0");
					context.waitFor(c -> c.player.getZ() > 16 && c.player.isInWater());
					context.runOnClient(c -> {
						c.options.keyJump.setDown(true);
						c.options.keyUp.setDown(true);
					});
					context.waitFor(c -> c.player.getZ() > 18 && !c.player.isInWater());
					context.runOnClient(c -> {
						c.options.keyJump.setDown(false);
						c.options.keyUp.setDown(false);
					});
					game.expect(LEAVE_WATER, "我从水里出来了。");
					game.idle();

					game.run("fill -4 160 1 4 168 19 stone");
					game.run("fill -3 161 2 3 169 17 water");
					game.run("tp @p 0.5 166 4.5 0 0");
					context.waitFor(c -> c.player.isUnderWater());
					context.waitTicks(20);
					long dives = game.count(DIVE);
					context.runOnClient(c -> c.options.keyJump.setDown(true));
					game.expect(SURFACE, "我浮上来了。");
					game.unchanged(DIVE, dives);
					context.runOnClient(c -> c.options.keyJump.setDown(false));
					game.run("tp @p 0.5 170 0.5 0 16");
					context.waitFor(c -> !c.player.isInWater() && c.player.onGround());
					game.idle();

					game.run("fill 0 170 4 0 177 4 stone");
					game.run("fill 0 170 3 0 177 3 ladder[facing=north]");
					game.run("tp @p 0.5 176 3.5 0 25");
					game.expect(DOWN_LADDER, "我在往下爬。");
					game.run("tp @p 0.5 170 0.5 0 16");
					game.run("fill 0 170 3 0 177 4 air");
					game.idle();

					game.held("oak_boat");
					context.getInput().lookAt(SurvivalSession.SITE.below());
					game.use();
					context.waitFor(c -> c.player.getMainHandItem().isEmpty());
					game.expect(PLACE_BOAT, "我放下了船。");
					game.run("kill @e[type=oak_boat]");
					game.held("bamboo_raft");
					game.use();
					game.expect(PLACE_RAFT, "我放下了竹筏。");
					game.run("kill @e[type=bamboo_raft]");
					game.idle();

					game.run("fill -3 169 2 3 169 17 stone");
					game.held("red_bed");
					context.getInput().lookAt(SurvivalSession.SITE);
					context.runOnClient(c -> c.gameMode.useItemOn(c.player, net.minecraft.world.InteractionHand.MAIN_HAND,
							new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(SurvivalSession.SITE.below()),
									Direction.UP, SurvivalSession.SITE.below(), false)));
					context.waitFor(c -> !c.player.getMainHandItem().is(Items.BED.red()));
					game.expect(PLACE, "我放了一张床。");
					game.useBlock(Direction.UP);
					game.expect(SET_SPAWN, "重生点设置好了。");
					game.idle();
					long spawn = game.count(SET_SPAWN);
					game.run("time set midnight");
					context.waitTicks(5);
					game.useBlock(Direction.UP);
					game.expect(SLEEP_BED, "我上床了。");
					game.unchanged(SET_SPAWN, spawn);
					context.waitFor(c -> !c.player.isSleeping() && c.gui.screen() == null, 220);
					game.expect(WAKE_UP, "我醒了。");
				} finally {
					context.runOnClient(c -> {
						c.options.keyJump.setDown(false);
						c.options.keyUp.setDown(false);
					});
				}
			}
		}
	}
}
