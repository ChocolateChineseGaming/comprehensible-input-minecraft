package com.plortinus.comprehensibleinput.client;

import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import static com.plortinus.comprehensibleinput.Action.*;

public final class TravelConditionsGameTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			try (var game = new SurvivalSession(context, world.getServer()::runCommand)) {
				try {
					game.run("fill 0 170 0 0 177 0 scaffolding");
					context.waitFor(c -> c.player.onClimbable());
					context.runOnClient(c -> c.options.keyJump.setDown(true));
					game.expect(CLIMB_SCAFFOLD, "我在爬脚手架。");
					context.runOnClient(c -> c.options.keyJump.setDown(false));
					game.run("tp @p 0.5 170 1.5 0 15");
					game.idle();

					game.run("item replace entity @p armor.chest with elytra");
					game.run("tp @p 0.5 209 1.5 0 0");
					context.waitFor(c -> c.player.getY() > 200 && c.player.getDeltaMovement().y < -.25);
					context.runOnClient(c -> c.options.keyJump.setDown(true));
					context.waitFor(c -> c.player.isFallFlying(), 35);
					context.runOnClient(c -> c.options.keyJump.setDown(false));
					game.expect(GLIDE, "我在滑翔。");
					game.run("tp @p 0.5 170 1.5 0 15");
					game.run("item replace entity @p armor.chest with air");
					context.waitFor(c -> c.player.onGround());
					game.idle();

					game.run("fill -2 157 -2 2 168 5 stone");
					game.run("fill -1 158 -1 1 168 4 water");
					game.run("tp @p 0.5 163 1.5 0 0");
					context.waitFor(c -> c.player.isUnderWater());
					context.waitFor(c -> c.player.getAirSupply() <= 0, 380);
					game.expect(OUT_OF_AIR, "氧气用完了。");
					game.run("tp @p 0.5 170 0.5 0 12");
					context.waitFor(c -> c.player.onGround() && !c.player.isInWater());
					game.idle();

					game.run("time set midnight");
					game.held("straw_bed");
					var floor = SurvivalSession.SITE.below();
					context.getInput().lookAt(SurvivalSession.SITE);
					context.runOnClient(c -> c.gameMode.useItemOn(c.player, InteractionHand.MAIN_HAND,
							new BlockHitResult(Vec3.atCenterOf(floor), Direction.UP, floor, false)));
					context.waitFor(c -> c.player.getMainHandItem().isEmpty());
					context.waitTicks(8);
					game.idle();
					game.useBlock(Direction.UP);
					context.waitFor(c -> c.player.isSleeping());
					game.expect(SLEEP_STRAW, "我躺在草床上了。");
					context.runOnClient(c -> c.gui.screen().onClose());
				} finally {
					context.runOnClient(c -> c.options.keyJump.setDown(false));
				}
			}
		}
	}
}
