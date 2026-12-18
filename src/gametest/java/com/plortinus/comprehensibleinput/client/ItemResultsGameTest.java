package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.ActionLog;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.Cushion;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.LearningLevel.*;

/** Successful entity creation, sitting and failed uses are different observations. */
public final class ItemResultsGameTest implements FabricClientGameTest {
	private SurvivalSession game;
	private long since;

	@Override public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			try (var session = new SurvivalSession(context, world.getServer()::runCommand)) {
				game = session;
				int volume = context.computeOnClient(c -> game.mod.learning.voiceVolume());
				context.runOnClient(c -> game.mod.setVoiceVolume(0));
				try {
					since = context.computeOnClient(c -> game.mod.history.find(ActionLog.Filter.ALL, "").stream()
							.findFirst().map(ActionLog.Entry::id).orElse(0L));
					game.site("stone");
					game.held("painting");
					game.useBlock(Direction.NORTH);
					expect(HANG_PAINTING, "我挂了一幅画。", "我把画挂上了。");
					// The same space is still occupied. A second click must not count.
					game.held("painting");
					game.useBlock(Direction.NORTH);
					expectQuiet();
					seating();
					buckets();
				} finally {
					context.runOnClient(c -> game.mod.setVoiceVolume(volume));
				}
			}
		}
	}

	private void seating() {
		var context = game.context;
		game.held("red_cushion");
		// The click height sets the bottom of the cushion. Hit the surface exactly.
		var floor = SurvivalSession.SITE.below().west(2);
		var hit = new BlockHitResult(Vec3.atBottomCenterOf(floor.above()), Direction.UP, floor, false);
		context.getInput().lookAt(floor);
		context.runOnClient(c -> c.gameMode.useItemOn(c.player, InteractionHand.MAIN_HAND, hit));
		expect(PLACE_CUSHION, "我放下了坐垫。", "我放了个红色的坐垫。");
		context.runOnClient(c -> {
			if (c.player.isPassenger()) throw new AssertionError("Placement made the player sit");
			for (var e : c.level.entitiesForRendering()) if (e instanceof Cushion) {
				c.gameMode.interact(c.player, e, new EntityHitResult(e), InteractionHand.MAIN_HAND);
				return;
			}
			throw new AssertionError("Missing cushion");
		});
		context.waitFor(c -> c.player.getVehicle() instanceof Cushion);
		expect(SIT_DOWN, "我坐下了。", "我坐到坐垫上了。");
		context.waitTicks(22);
		context.waitFor(c -> game.mod.caption.visible() && game.mod.caption.current().action() == SIT_DOWN, 30);
		context.getInput().holdKey(InputConstants.KEY_LSHIFT);
		try {
			context.waitFor(c -> !c.player.isPassenger(), 40);
		} finally {
			context.getInput().releaseKey(InputConstants.KEY_LSHIFT);
		}
		expectQuiet();
		context.runOnClient(c -> {
			if (game.mod.caption.visible() && game.mod.caption.current().action() == SIT_DOWN)
				throw new AssertionError("Seat label remained after dismount");
		});
	}

	private void buckets() {
		var context = game.context;
		context.runOnClient(c -> game.mod.selectLevel(INTERMEDIATE));
		game.run("tp @p 0.5 170 6.5 180 20");
		context.waitFor(c -> c.player.getZ() > 6);
		context.getInput().lookAt(SurvivalSession.SITE);
		game.held("cod_bucket");
		game.use();
		context.waitFor(c -> !c.level.getEntities(EntityTypes.COD, c.player.getBoundingBox().inflate(6), e -> true).isEmpty());
		expect(RELEASE_FISH, "我放出了一条鱼。", "我把鳕鱼放出来了。");
		game.held("axolotl_bucket");
		game.use();
		context.waitFor(c -> c.level.getEntities(EntityTypes.AXOLOTL, c.player.getBoundingBox().inflate(6), e -> true).size() == 1);
		expectQuiet();

		// A dispenser uses the same mob-bucket code with no player.
		game.run("setblock -3 170 3 dispenser[facing=south]");
		game.run("item replace block -3 170 3 container.0 with salmon_bucket");
		game.run("setblock -3 171 3 redstone_block");
		context.waitFor(c -> !c.level.getEntities(EntityTypes.SALMON, c.player.getBoundingBox().inflate(8), e -> true).isEmpty());
		expectQuiet();
	}

	private List<ActionLog.Entry> results() {
		game.context.waitTicks(8);
		return game.context.computeOnClient(c -> game.mod.history.find(ActionLog.Filter.ALL, "").stream()
				.filter(e -> e.id() > since && switch (e.card().sentence().action()) {
					case PLACE_CUSHION, SIT_DOWN, HANG_PAINTING, RELEASE_FISH, POUR_WATER -> true;
					default -> false;
				}).toList());
	}

	private void expectQuiet() {
		var matches = results();
		if (!matches.isEmpty()) throw new AssertionError("Unexpected results " + matches);
	}

	private void expect(Action expected, String beginner, String intermediate) {
		var matches = results();
		if (matches.size() != 1 || matches.getFirst().card().sentence().action() != expected)
			throw new AssertionError("Expected " + expected + ", got " + matches);
		var entry = matches.getFirst();
		since = entry.id();
		var obs = entry.observation();
		if (!beginner.equals(game.mod.narration.describe(obs, BEGINNER).chinese())
				|| !intermediate.equals(game.mod.narration.describe(obs, INTERMEDIATE).chinese())
				|| !entry.card().sentence().equals(game.mod.narration.describe(obs, entry.level())))
			throw new AssertionError("Inconsistent history " + entry);
	}
}
