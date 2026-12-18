package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.ActionLog;
import com.plortinus.comprehensibleinput.LearningLevel;
import com.plortinus.comprehensibleinput.NarrationPace;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static com.plortinus.comprehensibleinput.Action.*;

/** Test the same input paths as a player, including the negative cases. */
public final class InteractionGameTest implements FabricClientGameTest {
	private static final BlockPos DEVICE = new BlockPos(0, 170, 3);

	private void use(ClientGameTestContext context, Direction side) {
		context.runOnClient(c -> c.gameMode.useItemOn(c.player, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(DEVICE).relative(side, .45), side, DEVICE, false)));
	}

	private void expect(ClientGameTestContext context, ComprehensibleInputClient mod, List<String> heard,
			Action action, String text) {
		context.waitFor(c -> mod.caption.visible() && mod.caption.current().action() == action
				&& mod.caption.current().chinese().equals(text), 115);
		var card = context.computeOnClient(c -> mod.currentOrLatest());
		if (action == LOOK && Voice.PORTABLE && card.suffix() != null)
			throw new AssertionError("Tab should not require packaged names");
		if (action == LOOK && card.voice().isEmpty() && !Boolean.getBoolean("comprehensibleInput.requireLocalTts")) {
			System.out.println("Verified name card without system speech " + text);
		} else {
			context.waitFor(c -> heard.contains(text), 115);
			System.out.println("Verified actual game playback " + action + " " + text);
		}
		context.takeScreenshot("interaction-" + action.key());
	}

	@Override public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			var mod = FabricLoader.getInstance().getEntrypoints("client", ClientModInitializer.class).stream()
					.filter(ComprehensibleInputClient.class::isInstance)
					.map(ComprehensibleInputClient.class::cast).findFirst().orElseThrow();
			var server = world.getServer();
			server.runCommand("gamemode survival @a");
			server.runCommand("fill -4 169 -3 4 169 6 stone");
			server.runCommand("tp @p 0.5 170 0.5 0 15");
			server.runCommand("setblock 0 170 3 bell[attachment=floor,facing=north]");
			context.waitFor(c -> !mod.refreshing() && c.player.onGround() && c.level.getBlockState(DEVICE).is(Blocks.BELL));
			var heard = new ArrayList<String>();
			SoundEventListener listener = (sound, event, range, relative) -> {
				if (sound instanceof SpeechSound && mod.caption.current() != null) {
					String line = mod.caption.current().chinese();
					heard.add(line);
					System.out.println("Interaction heard " + line);
				}
			};
			var level = context.computeOnClient(c -> mod.learning.level());
			var pace = context.computeOnClient(c -> mod.learning.pace());
			context.runOnClient(c -> {
				mod.selectLevel(LearningLevel.BEGINNER);
				mod.selectPace(NarrationPace.DEFAULT);
				c.getSoundManager().addListener(listener);
			});
			try {
				context.getInput().lookAt(DEVICE);
				context.waitTicks(4);
				use(context, Direction.UP);
				server.runCommand("setblock 1 170 3 redstone_block");
				context.waitTicks(12);
				context.runOnClient(c -> {
					if (!mod.history.find(ActionLog.Filter.ALL, "敲响").isEmpty())
						throw new AssertionError("Invalid bell hit or redstone counted as the player");
				});
				server.runCommand("setblock 1 170 3 air");
				use(context, Direction.NORTH);
				expect(context, mod, heard, RING_BELL, "我敲响了钟。");
				server.runCommand("setblock 0 170 3 stone_button[face=floor]");
				context.waitFor(c -> c.level.getBlockState(DEVICE).is(Blocks.STONE_BUTTON));
				use(context, Direction.UP);
				expect(context, mod, heard, PRESS_BUTTON, "我按了一下按钮。");
				server.runCommand("setblock 0 170 3 lever[face=floor]");
				context.waitFor(c -> c.level.getBlockState(DEVICE).is(Blocks.LEVER));
				use(context, Direction.UP);
				expect(context, mod, heard, PULL_LEVER, "我拉了拉杆。");
				server.runCommand("setblock 0 170 3 note_block");
				context.waitFor(c -> c.level.getBlockState(DEVICE).is(Blocks.NOTE_BLOCK));
				use(context, Direction.NORTH);
				expect(context, mod, heard, TUNE_NOTE, "我调了音高。");

				server.runCommand("setblock 0 170 3 crafting_table");
				context.waitFor(c -> c.level.getBlockState(DEVICE).is(Blocks.CRAFTING_TABLE));
				context.getInput().lookAt(DEVICE);
				context.waitTicks(4);
				context.getInput().holdKey(InputConstants.KEY_TAB);
				context.waitTicks(10);
				context.getInput().releaseKey(InputConstants.KEY_TAB);
				context.waitTicks(3);
				context.runOnClient(c -> {
					if (heard.contains("工作台")) throw new AssertionError("Long Tab opened a lookup");
				});
				context.getInput().pressKey(InputConstants.KEY_TAB);
				expect(context, mod, heard, LOOK, "工作台");
				server.runCommand("setblock 0 170 3 air");
				server.runCommand("summon item 0.5 170.4 3.5 {NoGravity:1b,Motion:[0.0d,0.0d,0.0d],Item:{id:'minecraft:stick',count:1}}");
				server.runCommand("setblock 0 170 2 stone");
				server.runCommand("setblock 0 171 2 stone");
				context.waitTicks(6);
				context.runOnClient(c -> {
					var target = ObjectEvents.pointedObject(c);
					if (target == null || !target.object().equals("block/minecraft:stone"))
						throw new AssertionError("Picked through the wall " + target);
				});
				server.runCommand("fill 0 170 2 0 171 3 air");
				context.waitTicks(10);
				context.getInput().pressKey(InputConstants.KEY_TAB);
				expect(context, mod, heard, LOOK, "木棍");
				server.runCommand("summon cow 0.5 170 2.5 {NoAI:1b}");
				context.waitTicks(10);
				context.getInput().pressKey(InputConstants.KEY_TAB);
				expect(context, mod, heard, LOOK, "牛");
				context.waitFor(c -> !mod.caption.visible(), 150);

				server.runCommand("fill -3 155 -3 3 168 22 stone");
				server.runCommand("fill -2 156 -2 2 168 21 water");
				server.runCommand("fill -2 169 -2 2 169 6 air");
				server.runCommand("tp @p 0.5 167.6 0.5 0 0");
				context.waitFor(c -> c.player.isInWater());
				context.runOnClient(c -> {
					c.options.keyJump.setDown(true);
					c.options.keyUp.setDown(true);
				});
				expect(context, mod, heard, SWIM, "我在游泳。");
				context.runOnClient(c -> {
					c.options.keyJump.setDown(false);
					c.options.keyShift.setDown(true);
				});
				expect(context, mod, heard, DIVE, "我在潜水。");
				context.runOnClient(c -> {
					if (!c.player.isUnderWater()) throw new AssertionError("Diving above the surface");
					c.options.keyShift.setDown(false);
					c.options.keyUp.setDown(false);
				});
				server.runCommand("tp @p 0.5 170 0.5 0 0");
				context.waitFor(c -> !c.player.isInWater() && !mod.caption.visible(), 30);
			} finally {
				context.runOnClient(c -> {
					c.options.keyJump.setDown(false);
					c.options.keyShift.setDown(false);
					c.options.keyUp.setDown(false);
					c.getSoundManager().removeListener(listener);
					mod.selectLevel(level);
					mod.selectPace(pace);
				});
			}
		}
	}
}
