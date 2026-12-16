package com.plortinus.comprehensibleinput.client;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.phys.EntityHitResult;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import static com.plortinus.comprehensibleinput.Action.*;

public final class AnimalCareGameTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			try (var game = new SurvivalSession(context, world.getServer()::runCommand)) {
				game.held("bone 64");
				game.run("summon wolf 0.5 170 2.4 {NoAI:1b}");
				context.waitFor(c -> !c.level.getEntitiesOfClass(Wolf.class, c.player.getBoundingBox().inflate(4)).isEmpty());
				var wolf = context.computeOnClient(c -> c.level.getEntitiesOfClass(Wolf.class,
						c.player.getBoundingBox().inflate(4)).getFirst());
				long tamed = game.count(TAME);
				for (int i = 0; i < 40 && !context.computeOnClient(c -> wolf.isTame()); i++) {
					context.runOnClient(c -> c.gameMode.interact(c.player, wolf, new EntityHitResult(wolf), InteractionHand.MAIN_HAND));
					context.waitTicks(4);
				}
				game.expect(TAME, "我驯服了狼。");
				game.unchanged(TAME, tamed + 1);
				game.idle();

				game.run("tp @e[type=wolf,limit=1,sort=nearest] -4 170 -4");
				game.held("wheat 2");
				game.run("summon cow 0.1 170 2.4");
				game.run("summon cow 1.1 170 2.4");
				context.waitFor(c -> c.level.getEntitiesOfClass(Cow.class, c.player.getBoundingBox().inflate(4)).size() == 2);
				var cows = context.computeOnClient(c -> c.level.getEntitiesOfClass(Cow.class, c.player.getBoundingBox().inflate(4)));
				long bred = game.count(BREED);
				for (var cow : cows) {
					context.runOnClient(c -> c.gameMode.interact(c.player, cow, new EntityHitResult(cow), InteractionHand.MAIN_HAND));
					context.waitTicks(4);
					game.unchanged(BREED, bred);
				}
				context.waitFor(c -> c.level.getEntitiesOfClass(Cow.class, c.player.getBoundingBox().inflate(6)).stream()
						.anyMatch(Cow::isBaby), 160);
				game.expect(BREED, "动物繁殖了。");
				game.unchanged(BREED, bred + 1);
			}
		}
	}
}
