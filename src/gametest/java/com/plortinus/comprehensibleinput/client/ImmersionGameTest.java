package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.LearningLevel;
import com.plortinus.comprehensibleinput.NarrationPace;
import java.util.ArrayList;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class ImmersionGameTest implements FabricClientGameTest {
	private static String position(BlockPos pos) { return pos.getX() + " " + pos.getY() + " " + pos.getZ(); }

	private static void use(ClientGameTestContext context, BlockPos pos, Direction face) {
		context.runOnClient(c -> c.gameMode.useItemOn(c.player, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(pos).relative(face, 0.5), face, pos, false)));
	}

	private static void settings(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_K);
		context.waitForScreen(LearningScreen.class);
		context.clickScreenButton("Customize");
		context.clickScreenButton("Timing");
		context.waitForScreen(PacingScreen.class);
	}

	private static void cycle(ClientGameTestContext context, String name, int count) {
		for (int i = 0; i < count; i++) context.runOnClient(c -> {
			var selector = Screens.getWidgets(c.gui.screen()).stream()
					.filter(w -> w.getMessage().getString().startsWith(name) && w instanceof CycleButton<?>)
					.findFirst().orElseThrow(() -> new AssertionError("Missing " + name));
			((CycleButton<?>) selector).onPress(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false));
		});
	}

	private static void done(ClientGameTestContext context) {
		context.clickScreenButton("Back");
		context.clickScreenButton("Back");
		context.waitForScreen(LearningScreen.class);
		context.clickScreenButton("Done");
		context.waitFor(c -> c.gui.screen() == null && !c.isPaused());
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			var mod = FabricLoader.getInstance().getEntrypoints("client", ClientModInitializer.class).stream()
					.filter(ComprehensibleInputClient.class::isInstance)
					.map(ComprehensibleInputClient.class::cast).findFirst().orElseThrow();
			var originalLevel = context.computeOnClient(c -> mod.learning.level());
			var originalPace = context.computeOnClient(c -> mod.learning.pace());
			var heard = new ArrayList<String>();
			SoundEventListener listener = (sound, event, range, relative) -> {
				if (sound instanceof SpeechSound) heard.add(sound.getIdentifier().toString());
			};
			context.runOnClient(c -> {
				mod.selectLevel(LearningLevel.BEGINNER);
				mod.selectPace(NarrationPace.DEFAULT);
				c.getSoundManager().addListener(listener);
			});
			boolean voice = context.computeOnClient(c -> mod.canSynthesize(mod.selectedVoice));
			world.getServer().runCommand("gamemode survival @a");
			context.waitTicks(10);
			settings(context);
			context.takeScreenshot("pace-immersive");
			cycle(context, "Next prompt", 3);
			cycle(context, "Reading time", 3);
			context.takeScreenshot("pace-custom");
			context.clickScreenButton("comprehensible-input.pace.practice");
			context.takeScreenshot("pace-practice");
			context.clickScreenButton("comprehensible-input.pace.on_demand");
			context.takeScreenshot("pace-manual");
			context.runOnClient(c -> {
				if (Screens.getWidgets(c.gui.screen()).stream().anyMatch(w -> w.getMessage().getString().startsWith("Next prompt")))
					throw new AssertionError("On demand showed a gap control");
			});
			done(context);
			context.runOnClient(c -> {
				if (!mod.learning.pace().equals(new NarrationPace(NarrationPace.Mode.ON_DEMAND, 12, 7, 20)))
					throw new AssertionError(mod.learning.pace());
			});

			// A real placement creates both halves. Power changes must not be attributed to the learner.
			var door = context.computeOnClient(c -> c.player.blockPosition().south(2));
			world.getServer().runCommand("setblock " + position(door.below()) + " stone");
			world.getServer().runCommand("item replace entity @p weapon.mainhand with oak_door");
			context.waitFor(c -> c.player.getMainHandItem().is(Items.OAK_DOOR) && c.level.getBlockState(door.below()).is(Blocks.STONE));
			context.getInput().lookAt(door);
			use(context, door.below(), Direction.UP);
			context.waitFor(c -> c.level.getBlockState(door).is(Blocks.OAK_DOOR) && c.player.getMainHandItem().isEmpty());
			world.getServer().runCommand("setblock " + position(door.east()) + " redstone_block");
			context.waitFor(c -> c.level.getBlockState(door).getValue(BlockStateProperties.OPEN));
			world.getServer().runCommand("setblock " + position(door.east()) + " air");
			context.waitFor(c -> !c.level.getBlockState(door).getValue(BlockStateProperties.OPEN));
			context.waitTicks(4);
			context.runOnClient(c -> {
				if (mod.recent.stream().anyMatch(a -> a.sentence().action() == Action.OPEN_DOOR
						|| a.sentence().action() == Action.CLOSE_DOOR)) throw new AssertionError("Power was narrated");
			});
			use(context, door, Direction.NORTH);
			context.waitFor(c -> !mod.recent.isEmpty() && mod.recent.getFirst().sentence().chinese().equals("我打开了门。"), 60);
			context.runOnClient(c -> {
				if (mod.caption.visible() || !heard.isEmpty()) throw new AssertionError("Unexpected automatic reading");
			});
			context.getInput().pressKey(InputConstants.KEY_Y);
			context.waitFor(c -> mod.caption.current() != null && mod.caption.current().chinese().equals("我打开了门。"));
			if (voice) context.waitFor(c -> heard.size() == 1, 120);
			context.takeScreenshot("door-beginner");
			use(context, door.above(), Direction.NORTH);
			context.waitFor(c -> mod.recent.getFirst().sentence().chinese().equals("我关上了门。"), 60);
			context.getInput().pressKey(InputConstants.KEY_Y);
			context.waitTicks(4);
			if (voice) context.waitFor(c -> heard.size() == 2, 120);
			context.runOnClient(c -> {
				if (!mod.caption.current().chinese().equals("我打开了门。") || !mod.recent.getFirst().sentence().chinese().equals("我关上了门。"))
					throw new AssertionError("Replay displaced the quiet event");
			});
			context.waitTicks(120);
			context.runOnClient(c -> {
				if (!mod.caption.reading()) throw new AssertionError("Seven-second reading cut short");
			});
			context.waitFor(c -> !mod.caption.visible(), 150);
			context.getInput().pressKey(InputConstants.KEY_Y);
			context.waitFor(c -> mod.caption.current() != null && mod.caption.current().chinese().equals("我关上了门。"));
			context.takeScreenshot("door-closed");
			System.out.println("Verified manual playback, seven-second reading, door halves and redstone silence");
			settings(context);
			context.clickScreenButton("comprehensible-input.pace.immersive");
			cycle(context, "Next prompt", 3);
			context.runOnClient(c -> {
				if (mod.learning.pace().followsActions(LearningLevel.BEGINNER)) throw new AssertionError("Fixed 12s became Follow");
			});
			cycle(context, "Next prompt", 2);
			cycle(context, "Reading time", 2);
			done(context);
			context.runOnClient(c -> {
				mod.selectLevel(LearningLevel.INTERMEDIATE);
				if (!mod.learning.pace().equals(NarrationPace.DEFAULT)) throw new AssertionError("Settings changed with level");
			});
			use(context, door, Direction.NORTH);
			context.waitFor(c -> mod.caption.current() != null && mod.caption.current().chinese().equals("我把木门打开了。"), 60);
			context.takeScreenshot("door-intermediate");
			use(context, door, Direction.NORTH);
			context.waitFor(c -> mod.recent.getFirst().sentence().chinese().equals("我把木门关上了。"), 60);
			context.runOnClient(c -> {
				if (mod.caption.current().action() != Action.OPEN_DOOR) throw new AssertionError("Door reading replaced");
			});
			context.takeScreenshot("door-previous");
			// The door is closed now, but the card the learner was reading captured its opening.
			var history = context.computeOnClient(c -> java.util.List.copyOf(mod.recent));
			context.getInput().pressKey(InputConstants.KEY_K);
			context.waitForScreen(LearningScreen.class);
			context.takeScreenshot("learn-real-action");
			context.clickScreenButton("comprehensible-input.compare");
			context.waitForScreen(ComparisonScreen.class);
			context.takeScreenshot("compare-door");
			if (voice) {
				int count = context.computeOnClient(c -> heard.size());
				context.clickScreenButton("comprehensible-input.hearBeginner");
				context.waitFor(c -> heard.size() == count + 1, 120);
				context.clickScreenButton("comprehensible-input.hearIntermediate");
				context.waitFor(c -> heard.size() == count + 2, 120);
			}
			context.clickScreenButton("Back");
			context.waitForScreen(LearningScreen.class);
			context.clickScreenButton("comprehensible-input.recent");
			context.waitForScreen(MandarinScreen.class);
			context.clickScreenButton("我把木门关上了。");
			context.clickScreenButton("comprehensible-input.compare");
			context.waitForScreen(ComparisonScreen.class);
			context.takeScreenshot("compare-previous-door");
			context.clickScreenButton("Back");
			context.waitForScreen(MandarinScreen.class);
			context.clickScreenButton("Back");
			context.clickScreenButton("Back");
			context.waitForScreen(LearningScreen.class);
			context.clickScreenButton("Done");
			context.waitFor(c -> c.gui.screen() == null && !c.isPaused());
			context.runOnClient(c -> {
				if (mod.learning.level() != LearningLevel.INTERMEDIATE || !history.equals(mod.recent)
						|| mod.observation(mod.currentOrLatest()).source().action() != Action.OPEN_DOOR
						|| mod.observation(mod.recent.getFirst()).source().action() != Action.CLOSE_DOOR)
					throw new AssertionError("A preview replaced the event, level or history");
			});
			System.out.println("Verified two-level comparison of the active card and a newer quiet event");
			world.getServer().runCommand("setblock " + position(door) + " air");
			for (var block : new String[]{"oak_trapdoor", "oak_fence_gate", "iron_trapdoor"}) {
				world.getServer().runCommand("setblock " + position(door) + " " + block);
				context.waitFor(c -> BuiltInRegistries.BLOCK.getKey(c.level.getBlockState(door).getBlock()).getPath().equals(block));
				var before = context.computeOnClient(c -> mod.recent.getFirst());
				use(context, door, Direction.NORTH);
				if (block.equals("iron_trapdoor")) {
					context.waitTicks(6);
					context.runOnClient(c -> {
						if (before != mod.recent.getFirst() || c.level.getBlockState(door).getValue(BlockStateProperties.OPEN))
							throw new AssertionError("Iron trapdoor opened by hand");
					});
					continue;
				}
				context.waitFor(c -> mod.recent.getFirst().sentence().id().contains(block)
						&& mod.recent.getFirst().sentence().action() == Action.OPEN_DOOR, 40);
				use(context, door, Direction.NORTH);
				context.waitFor(c -> mod.recent.getFirst().sentence().id().contains(block)
						&& mod.recent.getFirst().sentence().action() == Action.CLOSE_DOOR, 40);
			}
			world.getServer().runCommand("setblock " + position(door) + " copper_chest");
			context.waitFor(c -> BuiltInRegistries.BLOCK.getKey(c.level.getBlockState(door).getBlock()).getPath().equals("copper_chest"));
			use(context, door, Direction.NORTH);
			context.waitForScreen(net.minecraft.client.gui.screens.inventory.ContainerScreen.class);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(c -> c.gui.screen() == null && mod.recent.getFirst().sentence().chinese().equals("我把铜箱子打开了。"), 60);
			// A replacement sent to the closing chest menu can miss the client.
			// Wait for the server to resume syncing the player's own inventory.
			world.getServer().waitFor(s -> {
				var player = s.getPlayerList().getPlayers().getFirst();
				return player.containerMenu == player.inventoryMenu;
			}, 40);
			world.getServer().runCommand("setblock " + position(door) + " air");
			world.getServer().runCommand("setblock " + position(door.below()) + " farmland[moisture=7]");
			world.getServer().runCommand("item replace entity @p weapon.mainhand with wheat_seeds");
			context.waitFor(c -> c.player.getMainHandItem().is(Items.WHEAT_SEEDS));
			context.runOnClient(c -> mod.selectLevel(LearningLevel.BEGINNER));
			use(context, door.below(), Direction.UP);
			context.waitFor(c -> c.level.getBlockState(door).is(Blocks.WHEAT)
					&& mod.recent.getFirst().sentence().chinese().equals("我种了小麦。"), 60);
			context.takeScreenshot("plant-wheat");
			context.runOnClient(c -> mod.selectLevel(LearningLevel.INTERMEDIATE));
			world.getServer().runCommand("item replace entity @a inventory.0 with oak_log");
			context.waitFor(c -> c.player.inventoryMenu.getSlot(9).getItem().is(Items.OAK_LOG));
			context.getInput().pressKey(InputConstants.KEY_E);
			context.waitForScreen(net.minecraft.client.gui.screens.inventory.InventoryScreen.class);
			VoiceMenuTest.clickSlot(context, 9);
			VoiceMenuTest.clickSlot(context, 1);
			context.waitFor(c -> c.player.inventoryMenu.getSlot(0).getItem().is(Items.OAK_PLANKS));
			VoiceMenuTest.clickSlot(context, 0);
			VoiceMenuTest.clickSlot(context, 9);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(c -> c.gui.screen() == null && mod.recent.getFirst().sentence().action() == Action.CRAFT, 60);
			context.runOnClient(c -> {
				var line = mod.recent.getFirst().sentence();
				if (voice && (!line.chinese().equals("我把木板做好了。") || !line.english().contains("some wooden planks")))
					throw new AssertionError(line);
			});
			context.takeScreenshot("craft-planks");
			System.out.println("Verified trapdoors, fence gates, copper chest, planted wheat and crafted planks");
			context.runOnClient(c -> mod.selectLevel(LearningLevel.BEGINNER));
			world.getServer().runCommand("setblock " + position(door) + " air");
			world.getServer().runCommand("item replace entity @p weapon.mainhand with golden_apple");
			context.waitFor(c -> c.player.getMainHandItem().is(Items.GOLDEN_APPLE));
			context.waitTicks(10);
			context.runOnClient(c -> c.options.keyUse.setDown(true));
			context.waitFor(c -> c.player.isUsingItem());
			context.waitTicks(7);
			context.runOnClient(c -> c.options.keyUse.setDown(false));
			context.waitFor(c -> !c.player.isUsingItem());
			context.waitTicks(20);
			context.runOnClient(c -> {
				if (mod.caption.visible() || mod.recent.getFirst().sentence().action() != Action.EAT_GOLDEN_APPLE
						|| mod.recent.stream().anyMatch(a -> a.sentence().action() == Action.FINISH_EATING))
					throw new AssertionError("Cancelled bite was treated as a finished meal");
				c.options.keyUse.setDown(true);
			});
			context.waitFor(c -> mod.caption.current() != null && mod.caption.current().action() == Action.FINISH_EATING, 80);
			context.runOnClient(c -> {
				c.options.keyUse.setDown(false);
				if (voice && !mod.caption.current().chinese().equals("我吃完金苹果了。")) throw new AssertionError(mod.caption.current());
			});
			context.takeScreenshot("immersive-finished");
			System.out.println("Verified eating in immersion, no result on cancellation and one completion on finish");
			context.runOnClient(c -> {
				c.getSoundManager().removeListener(listener);
				mod.selectPace(originalPace);
				mod.selectLevel(originalLevel);
			});
		}
	}
}
