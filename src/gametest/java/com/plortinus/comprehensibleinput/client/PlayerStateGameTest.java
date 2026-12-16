package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.ActionLog;
import com.plortinus.comprehensibleinput.LearningLevel;
import com.plortinus.comprehensibleinput.NarrationPace;
import com.plortinus.comprehensibleinput.PackagedSpeech;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.InBedChatScreen;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static com.plortinus.comprehensibleinput.Action.*;

public final class PlayerStateGameTest implements FabricClientGameTest {
	private static void use(ClientGameTestContext context, BlockPos pos) {
		context.runOnClient(c -> c.gameMode.useItemOn(c.player, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(pos).relative(Direction.UP, .5), Direction.UP, pos, false)));
	}

	private static long count(ComprehensibleInputClient mod, Action action) {
		return mod.history.find(ActionLog.Filter.ALL, "").stream().filter(e -> e.card().sentence().action() == action).count();
	}

	private static void expect(ClientGameTestContext context, ComprehensibleInputClient mod, List<String> heard,
			Action action, String text, LearningLevel level) {
		context.waitFor(c -> mod.caption.current() != null && mod.caption.current().action() == action, 80);
		context.runOnClient(c -> {
			var card = mod.currentOrLatest();
			if (!card.sentence().chinese().equals(text)) throw new AssertionError(card);
			if (Voice.PORTABLE) {
				String key = PackagedSpeech.recording(PackagedSpeech.PUBLIC_NARRATOR, text, level.speechRate);
				if (key == null || !key.equals(card.suffix()) || !heard.contains(key)) throw new AssertionError(text + " " + heard);
			}
			System.out.println("Player transition " + action + " " + text + " " + card.suffix());
		});
		context.takeScreenshot("player-" + action.key());
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			var mod = FabricLoader.getInstance().getEntrypoints("client", ClientModInitializer.class).stream()
					.filter(ComprehensibleInputClient.class::isInstance)
					.map(ComprehensibleInputClient.class::cast).findFirst().orElseThrow();
			var level = context.computeOnClient(c -> mod.learning.level());
			var pace = context.computeOnClient(c -> mod.learning.pace());
			var heard = new ArrayList<String>();
			SoundEventListener listener = (sound, event, range, relative) -> {
				if (sound instanceof SpeechSound) heard.add(sound.getIdentifier().getPath());
			};
			var server = world.getServer();
			server.runCommand("gamemode survival @a");
			context.waitFor(c -> c.gui.screen() == null && !mod.refreshing() && !c.player.isCreative() && c.player.onGround());
			context.runOnClient(c -> {
				if (mod.recent.stream().anyMatch(card -> card.sentence().action().playerState()))
					throw new AssertionError("Joining a world should be quiet");
				mod.selectLevel(LearningLevel.BEGINNER);
				mod.selectPace(NarrationPace.DEFAULT);
				c.getSoundManager().addListener(listener);
			});
			long before = context.computeOnClient(c -> count(mod, HURT));
			server.runCommand("damage @p 2 minecraft:generic");
			expect(context, mod, heard, HURT, "我受伤了。", LearningLevel.BEGINNER);
			context.waitTicks(22);
			server.runCommand("damage @p 2 minecraft:generic");
			context.waitFor(c -> count(mod, HURT) == before + 2, 40);
			context.runOnClient(c -> {
				if (Voice.PORTABLE && heard.size() != 1) throw new AssertionError("Repeated hurt " + heard);
			});
			server.runCommand("kill @p");
			context.waitForScreen(DeathScreen.class);
			expect(context, mod, heard, DEATH, "我死了。", LearningLevel.BEGINNER);
			context.waitTicks(25);
			context.runOnClient(c -> {
				if (count(mod, HURT) != before + 2) throw new AssertionError("Fatal damage also narrated a hit");
			});
			context.clickScreenButton("Respawn");
			context.waitFor(c -> c.gui.screen() == null && c.player != null && c.player.isAlive(), 240);
			expect(context, mod, heard, RESPAWN, "我重生了。", LearningLevel.BEGINNER);

			context.runOnClient(c -> mod.selectLevel(LearningLevel.INTERMEDIATE));
			server.runCommand("difficulty peaceful");
			server.runCommand("time set 16000");
			context.waitFor(c -> c.player.onGround() && Math.floorMod(c.level.getOverworldClockTime(), 24000) >= 16000);
			var bed = context.computeOnClient(c -> c.player.blockPosition().south(2));
			server.runCommand("execute at @p run fill ~-1 ~ ~1 ~1 ~2 ~4 air");
			server.runCommand("execute at @p run fill ~-1 ~-1 ~1 ~1 ~-1 ~4 stone");
			server.runCommand("item replace entity @p weapon.mainhand with red_bed");
			context.waitFor(c -> c.player.getMainHandItem().is(Items.BED.red()) && c.level.getBlockState(bed.below()).is(Blocks.STONE));
			context.getInput().lookAt(bed);
			use(context, bed.below());
			context.waitFor(c -> c.level.getBlockState(bed).is(Blocks.BED.red()) && c.player.getMainHandItem().isEmpty());
			long wake = context.computeOnClient(c -> count(mod, WAKE_UP));
			use(context, bed);
			context.waitForScreen(InBedChatScreen.class);
			context.waitTicks(8);
			context.runOnClient(c -> c.gui.screen().onClose());
			context.waitFor(c -> c.gui.screen() == null && !c.player.isSleeping());
			context.waitTicks(10);
			context.runOnClient(c -> {
				if (count(mod, WAKE_UP) != wake) throw new AssertionError("Left bed before sleeping");
			});
			use(context, bed);
			context.waitFor(c -> c.player.isSleeping());
			context.waitFor(c -> !c.player.isSleeping() && c.gui.screen() == null, 220);
			expect(context, mod, heard, WAKE_UP, "我醒了。", LearningLevel.INTERMEDIATE);
			context.waitTicks(28);
			context.runOnClient(c -> {
				if (count(mod, WAKE_UP) != wake + 1) throw new AssertionError("One wake per night");
			});
			// Immediate respawn may replace the local player without ever opening DeathScreen.
			long deaths = context.computeOnClient(c -> count(mod, DEATH));
			long respawns = context.computeOnClient(c -> count(mod, RESPAWN));
			server.runCommand("gamerule immediate_respawn true");
			context.waitFor(c -> !c.player.shouldShowDeathScreen(), 40);
			server.runCommand("kill @p");
			context.waitFor(c -> count(mod, DEATH) > deaths, 80);
			// A one-tick respawn must not cut off the death recording.
			context.waitTicks(12);
			context.runOnClient(c -> {
				if (count(mod, RESPAWN) != respawns || mod.caption.current() == null
						|| mod.caption.current().action() != DEATH) throw new AssertionError("Death was cut short");
			});
			context.waitFor(c -> count(mod, RESPAWN) > respawns, 160);
			expect(context, mod, heard, RESPAWN, "我重生了。", LearningLevel.INTERMEDIATE);
			context.runOnClient(c -> {
				if (count(mod, DEATH) != deaths + 1 || count(mod, RESPAWN) != respawns + 1)
					throw new AssertionError("Expected one death and one immediate respawn");
				mod.selectPace(NarrationPace.DEFAULT.withMode(NarrationPace.Mode.ON_DEMAND));
				heard.clear();
			});
			// Respawn protection expires after three seconds in a vanilla world.
			context.waitTicks(64);
			server.runCommand("damage @p 2 minecraft:generic");
			context.waitFor(c -> count(mod, HURT) == before + 3, 60);
			context.runOnClient(c -> {
				var entry = mod.history.find(ActionLog.Filter.QUIET, "我受伤了").getFirst();
				if (mod.caption.visible() || !heard.isEmpty() || entry.card().rate() != LearningLevel.INTERMEDIATE.speechRate && Voice.PORTABLE)
					throw new AssertionError("On demand should keep the injury in history only");
				mod.selectPace(NarrationPace.DEFAULT);
			});
			server.runCommand("gamemode creative @a");
			server.runCommand("execute as @a in minecraft:the_nether run tp @s 0 124 0");
			context.waitFor(c -> c.level != null && c.level.dimension().equals(Level.NETHER) && c.gui.screen() == null, 300);
			context.waitTicks(10);
			context.runOnClient(c -> {
				if (count(mod, DEATH) != deaths + 1 || count(mod, RESPAWN) != respawns + 1)
					throw new AssertionError("Changing dimension was mistaken for a new life");
				c.getSoundManager().removeListener(listener);
				mod.selectPace(pace);
				mod.selectLevel(level);
			});
		}
	}
}
