package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.Action;
import net.minecraft.client.gui.screens.inventory.AbstractMountInventoryScreen;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import static com.plortinus.comprehensibleinput.Action.*;

public final class MountTravelGameTest implements FabricClientGameTest {
	// Use a real mount and a single impulse. The client must observe continued travel
	// before speaking. A seat occupied for the same period without movement stays quiet.
	private static void ride(SurvivalSession game, String kind, Action action, String line) {
		var context = game.context;
		long before = game.count(action);
		game.run("tp @p 0.5 170 0.5 0 0");
		// Once AI is restored an untamed equine can throw its rider before the
		// required continuous movement. Keep the rider mounted for the whole test.
		String tame = switch (action) {
			case RIDE_DONKEY, RIDE_MULE, RIDE_ZOMBIE_HORSE, RIDE_SKELETON_HORSE -> "Tame:1b,";
			default -> "";
		};
		game.run("summon " + kind + " 0.5 171 0.5 {" + tame + "Tags:['travel'],NoAI:1b,Invulnerable:1b,NoGravity:1b}");
		game.run("ride @p mount @e[tag=travel,limit=1]");
		context.waitFor(c -> c.player.isPassenger());
		context.waitTicks(65);
		game.unchanged(action, before);
		var beforeMove = context.computeOnClient(c -> c.player.position());
		game.run("data merge entity @e[tag=travel,limit=1] {NoAI:0b,Motion:[0.0d,0.12d,0.6d]}");
		context.waitFor(c -> c.player.isPassenger()
				&& c.player.position().subtract(beforeMove).horizontalDistanceSqr() > .5, 50);
		try {
			game.expect(action, line);
		} catch (AssertionError error) {
			String state = context.computeOnClient(c -> "vehicle=" + c.player.getVehicle()
					+ ", delta=" + c.player.position().subtract(beforeMove));
			throw new AssertionError("Expected sustained " + action + ", " + state, error);
		}
		// Dismount immediately after the first few syllables. No stale card,
		// and no reason to truncate the line when this mount has no exit prompt.
		game.run("ride @p dismount");
		context.waitFor(c -> !c.player.isPassenger());
		context.waitTicks(2);
		game.expectSoundWithoutCard(action);
		game.finishSpeech();
		game.run("kill @e[tag=travel]");
	}

	@Override public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			try (var game = new SurvivalSession(context, world.getServer()::runCommand)) {
				// Don't let a fall from the suspended test mount turn a silent exit
				// into a real injury. PlayerStateGameTest covers injury priority.
				game.run("gamerule fall_damage false");
				game.run("fill -6 169 -6 6 169 21 stone");
				game.run("summon donkey 0.5 170 0.5 {Tame:1b,NoAI:1b,Invulnerable:1b}");
				game.run("ride @p mount @e[type=donkey,limit=1]");
				context.waitFor(c -> c.player.isPassenger());
				context.getInput().pressKey(InputConstants.KEY_E);
				context.waitFor(c -> c.gui.screen() instanceof AbstractMountInventoryScreen<?>);
				game.expect(MOUNT_INVENTORY, "我打开了坐骑的物品栏。");
				game.closeMenu();
				game.run("ride @p dismount");
				context.waitFor(c -> !c.player.isPassenger());
				game.idle();

				ride(game, "donkey", RIDE_DONKEY, "我在骑驴。");
				ride(game, "mule", RIDE_MULE, "我在骑骡子。");
				ride(game, "pig", RIDE_PIG, "我在骑猪。");
				ride(game, "strider", RIDE_STRIDER, "我在骑炽足兽。");
				ride(game, "nautilus", RIDE_NAUTILUS, "我在骑鹦鹉螺。");
				ride(game, "zombie_nautilus", RIDE_ZOMBIE_NAUTILUS, "我在骑僵尸鹦鹉螺。");
				ride(game, "skeleton_horse", RIDE_SKELETON_HORSE, "我在骑骷髅马。");
				ride(game, "zombie_horse", RIDE_ZOMBIE_HORSE, "我在骑僵尸马。");
				ride(game, "happy_ghast", RIDE_GHAST, "我在骑快乐恶魂。");

				game.run("fill -5 168 -5 5 168 20 stone");
				game.run("fill -5 169 -5 5 169 20 water");
				game.run("summon bamboo_raft 0.5 170 0.5");
				game.run("ride @p mount @e[type=bamboo_raft,limit=1]");
				context.waitFor(c -> c.player.getVehicle() instanceof AbstractBoat);
				try {
					context.runOnClient(c -> c.options.keyUp.setDown(true));
					game.expect(ROW_RAFT, "我在划竹筏。");
				} finally {
					context.runOnClient(c -> c.options.keyUp.setDown(false));
				}
			}
		}
	}
}
