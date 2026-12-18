package com.plortinus.comprehensibleinput.client;

import net.minecraft.core.Direction;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import static com.plortinus.comprehensibleinput.Action.*;

public final class ItemUseGameTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		// An Eye of Ender needs a world with strongholds. The default flat fixture has none.
		try (var world = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setSeed("572353");
			settings.setAllowCommands(true);
		}).create()) {
			world.getConnection().waitForChunksDownload();
			// A normal world's spawn may be outside the platform's loaded chunks.
			// Stay airborne until both sides of the origin are available for the fixture.
			world.getServer().runCommand("gamemode spectator @p");
			world.getServer().runCommand("tp @p 0.5 170 0.5");
			context.waitFor(c -> {
				// ClientLevel.hasChunk always returns true in Java 26.4.
				var chunks = c.level.getChunkSource();
				return c.player.isSpectator() && chunks.getChunkNow(-1, -1) != null
						&& chunks.getChunkNow(0, -1) != null && chunks.getChunkNow(-1, 0) != null
						&& chunks.getChunkNow(0, 0) != null;
			}, 500);
			try (var game = new SurvivalSession(context, world.getServer()::runCommand)) {
				game.held("map");
				game.use();
				game.expect(MAKE_MAP, "我做了一张地图。");
				game.held("firework_rocket");
				game.site("stone");
				game.useBlock(Direction.UP);
				game.expect(LAUNCH_FIREWORK, "我放了烟花。");
				game.site("air");

				// A use in the air should preserve the item type even after the last item leaves the hand.
				game.held("splash_potion[potion_contents={potion:'minecraft:swiftness'}]");
				game.use();
				game.expect(THROW_POTION, "我扔了药水。");
				game.held("experience_bottle");
				game.use();
				game.expect(THROW_EXPERIENCE, "我扔了经验瓶。");
				game.held("wind_charge");
				game.use();
				game.expect(THROW_WIND, "我扔了风弹。");
				game.held("ender_eye");
				game.use();
				game.expect(THROW_EYE, "我扔出了末影之眼。");
				// An immediate impact can correctly preempt the pending throw with
				// HURT. Use a high arc to observe both the launch and the landing.
				game.run("tp @p 0.5 170 0.5 0 -89");
				context.waitFor(c -> c.player.getXRot() < -85);
				long pearls = game.count(THROW_PEARL);
				game.held("ender_pearl");
				game.use();
				game.expect(THROW_PEARL, "我扔了末影珍珠。");
				game.expect(HURT, "我受伤了。");
				game.unchanged(THROW_PEARL, pearls + 1);
			}
		}
	}
}
