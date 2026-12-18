package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.ActionLog;
import com.plortinus.comprehensibleinput.LearningLevel;
import com.plortinus.comprehensibleinput.NarrationPace;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.commands.arguments.EntityAnchorArgument;

import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.ActionLog.Status.*;
import static com.plortinus.comprehensibleinput.LearningLevel.*;
import static com.plortinus.comprehensibleinput.client.SurvivalSession.SITE;

/** Drive the attack key in a survival world. No sound pack or voice synthesis is required. */
public final class BlockRemovalGameTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			try (var game = new SurvivalSession(context, world.getServer()::runCommand)) {
				int volume = context.computeOnClient(c -> game.mod.learning.voiceVolume());
				try {
					context.runOnClient(c -> game.mod.setVoiceVolume(0));
					game.run("gamerule minecraft:block_drops false");
					for (var level : List.of(BEGINNER, INTERMEDIATE)) {
						game.held("air");
						var moved = hit(game, level, "dragon_egg", true);
						if (!moved.isEmpty()) throw new AssertionError("Teleport described as a break: " + moved);
						// A teleported egg can fall onto the platform between the player
						// and SITE. Let it land, then clear the sightline for the next hit.
						context.waitTicks(25);
						game.run("fill 0 170 0 0 177 3 air replace minecraft:dragon_egg");
					}
					for (var level : List.of(BEGINNER, INTERMEDIATE)) {
						game.held("diamond_axe");
						var fast = hit(game, level, "red_mushroom_block", true);
						expect(fast, level == BEGINNER ? "我敲掉了蘑菇方块。" : "我敲掉了红色蘑菇方块。", false);
						if (level == BEGINNER) checkUnderstood(game, fast.getFirst());
					}
					for (var level : List.of(BEGINNER, INTERMEDIATE)) {
						game.held("wooden_axe");
						var slow = hit(game, level, "bee_nest", true);
						expect(slow, level == BEGINNER ? "我在拆蜂巢。" : "我正在拆蜂巢。", true);
					}
					game.held("air");
					var stopped = hit(game, BEGINNER, "dried_kelp_block", false);
					if (stopped.size() != 1 || stopped.getFirst().card().sentence().action() != BREAK_BLOCK)
						throw new AssertionError("Stopped before breaking: " + stopped);
					long prior = game.count(FINISH_REMOVE);
					game.run("setblock 0 170 3 air");
					context.waitTicks(5);
					game.unchanged(FINISH_REMOVE, prior);

					context.runOnClient(c -> game.mod.selectPace(NarrationPace.DEFAULT.withMode(NarrationPace.Mode.ON_DEMAND)));
					game.held("diamond_axe");
					var quiet = hit(game, INTERMEDIATE, "brown_mushroom_block", true);
					if (quiet.size() != 1 || quiet.getFirst().status() != QUIET
							|| quiet.getFirst().card().sentence().action() != FINISH_REMOVE)
						throw new AssertionError("On demand: " + quiet);

					// Suppressing a predicted break must not hide an intentional lookup.
					game.held("air");
					game.site("dragon_egg");
					context.getInput().pressKey(InputConstants.KEY_TAB);
					context.waitFor(c -> game.mod.caption.visible() && game.mod.caption.current().action() == LOOK
							&& game.mod.caption.current().chinese().equals("龙蛋"), 25);
				} finally {
					context.runOnClient(c -> game.mod.setVoiceVolume(volume));
				}
			}
		}
	}

	private static void checkUnderstood(SurvivalSession game, ActionLog.Entry result) {
		var line = result.card().sentence();
		var context = game.context;
		if (!context.computeOnClient(c -> game.mod.toggleUnderstood(line)))
			throw new AssertionError("Could not mark result");
		try {
			// Reset the cooldown. Beginner Chinese is shared by the red and brown blocks.
			context.runOnClient(c -> game.mod.selectLevel(INTERMEDIATE));
			if (!hit(game, BEGINNER, "brown_mushroom_block", true).isEmpty()
					|| context.computeOnClient(c -> game.mod.caption.visible()))
				throw new AssertionError("An understood result was shown or logged again");
		} finally {
			if (!context.computeOnClient(c -> game.mod.toggleUnderstood(line)))
				throw new AssertionError("Could not restore result");
		}
	}

	private static void expect(List<ActionLog.Entry> events, String shown, boolean sustained) {
		if (events.size() != (sustained ? 2 : 1)
				|| events.getFirst().card().sentence().action() != FINISH_REMOVE
				|| events.getFirst().status() != (sustained ? QUIET : SHOWN)
				|| events.getLast().status() != SHOWN
				|| !events.getLast().card().sentence().chinese().equals(shown))
			throw new AssertionError(shown + " / " + events);
	}

	private static List<ActionLog.Entry> hit(SurvivalSession game, LearningLevel level, String target, boolean complete) {
		var context = game.context;
		context.runOnClient(c -> game.mod.selectLevel(level));
		game.site(target);
		context.runOnClient(c -> c.player.lookAt(EntityAnchorArgument.Anchor.EYES,
				c.level.getBlockState(SITE).getShape(c.level, SITE).bounds().move(SITE).getCenter()));
		context.waitTicks(3);
		String object = "block/minecraft:" + target;
		long before = context.computeOnClient(c -> {
			var pointed = ObjectEvents.pointedObject(c);
			if (pointed == null || !pointed.object().equals(object) || pointed.action() != LOOK)
				throw new AssertionError("Expected " + target + " under the crosshair, found " + pointed);
			return game.mod.history.find(ActionLog.Filter.ALL, "").stream().findFirst().map(ActionLog.Entry::id).orElse(0L);
		});
		context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		try {
			if (complete) context.waitFor(c -> c.level.getBlockState(SITE).isAir(), 40);
			else context.waitTicks(4);
		} finally {
			context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		}
		context.waitTicks(6);
		return context.computeOnClient(c -> {
			if (c.level.getBlockState(SITE).isAir() != complete) throw new AssertionError("Unexpected change at " + target);
			return game.mod.history.find(ActionLog.Filter.ALL, "").stream().filter(e -> e.id() > before)
					.filter(e -> e.observation() != null && e.observation().source() != null
							&& object.equals(e.observation().source().object())).toList();
		});
	}
}
