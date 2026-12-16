package com.plortinus.comprehensibleinput.client;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.inventory.FurnaceScreen;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.inventory.ContainerInput;

import static com.plortinus.comprehensibleinput.Action.*;

public final class OutcomesGameTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			try (var game = new SurvivalSession(context, world.getServer()::runCommand)) {
				game.run("item replace entity @p inventory.0 with raw_iron");
				game.site("furnace");
				game.run("item replace block 0 170 3 container.1 with coal");
				game.useBlock(Direction.NORTH);
				context.waitForScreen(FurnaceScreen.class);
				game.expect(OPEN_FURNACE, "我打开了熔炉。");
				game.idle();
				long started = game.count(START_SMELTING);
				game.click(3, ContainerInput.QUICK_MOVE);
				game.expect(START_SMELTING, "炉子开始工作了。");
				game.unchanged(START_SMELTING, started + 1);
				game.closeMenu();
				game.idle();

				game.held("wooden_pickaxe[damage=58]");
				game.site("stone");
				try {
					context.runOnClient(c -> {
						c.options.keyAttack.setDown(true);
						c.gameMode.startDestroyBlock(SurvivalSession.SITE, Direction.NORTH);
					});
					context.waitFor(c -> c.player.getMainHandItem().isEmpty(), 90);
				} finally {
					context.runOnClient(c -> c.options.keyAttack.setDown(false));
				}
				game.expect(TOOL_BROKE, "我的工具坏了。");
				game.idle();

				// Immune to fire damage, visibly burning. Injury must not be inferred.
				long hurts = game.count(HURT);
				game.run("effect give @p minecraft:fire_resistance 60 0 true");
				game.run("setblock 0 170 0 fire");
				game.expect(ON_FIRE, "我着火了。");
				game.unchanged(HURT, hurts);
				game.run("setblock 0 170 0 water");
				context.waitFor(c -> !c.player.isOnFire());
				game.run("setblock 0 170 0 air");
				game.run("tp @p 0.5 170 0.5 0 15");
				game.idle();

				game.run("summon cow 0.5 170 2.4 {NoAI:1b,Invulnerable:1b}");
				context.waitFor(c -> !c.level.getEntitiesOfClass(Cow.class, c.player.getBoundingBox().inflate(4)).isEmpty());
				var cow = context.computeOnClient(c -> c.level.getEntitiesOfClass(Cow.class,
						c.player.getBoundingBox().inflate(4)).getFirst());
				long hit = game.count(HIT_TARGET), defeated = game.count(DEFEAT);
				context.runOnClient(c -> c.gameMode.attack(c.player, cow));
				context.waitTicks(10);
				game.unchanged(HIT_TARGET, hit);
				game.unchanged(DEFEAT, defeated);
				game.idle();
				game.run("data merge entity @e[type=cow,limit=1,sort=nearest] {Invulnerable:0b,Health:2.0f}");
				context.waitTicks(5);
				context.runOnClient(c -> c.gameMode.attack(c.player, cow));
				game.expect(HIT_TARGET, "我打中了。");
				game.unchanged(DEFEAT, defeated);
				context.waitTicks(15);
				game.run("tp @e[type=cow,limit=1,sort=nearest] 0.5 170 2.4");
				context.waitTicks(4);
				context.runOnClient(c -> c.gameMode.attack(c.player, cow));
				game.expect(DEFEAT, "我杀死了牛。");
				game.unchanged(DEFEAT, defeated + 1);
			}
		}
	}
}
