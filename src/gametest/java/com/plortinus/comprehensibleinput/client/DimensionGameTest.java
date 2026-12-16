package com.plortinus.comprehensibleinput.client;

import net.minecraft.world.level.Level;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import static com.plortinus.comprehensibleinput.Action.*;

public final class DimensionGameTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			try (var game = new SurvivalSession(context, world.getServer()::runCommand)) {
				game.unchanged(ENTER_OVERWORLD, 0);
				// Land directly on the roof. A four-block fall would replace the
				// arrival prompt with the higher-priority injury announcement.
				long hurts = game.count(HURT);
				game.run("execute as @p in minecraft:the_nether run tp @s 0.5 128 0.5 0 0");
				context.waitFor(c -> c.player != null && c.level.dimension().equals(Level.NETHER), 500);
				game.expect(ENTER_NETHER, "我到下界了。");
				game.finishSpeech();
				game.unchanged(HURT, hurts);
				game.run("execute as @p in minecraft:overworld run tp @s 0.5 170 0.5 0 0");
				context.waitFor(c -> c.player != null && c.level.dimension().equals(Level.OVERWORLD), 500);
				game.expect(ENTER_OVERWORLD, "我到主世界了。");
			}
		}
	}
}
