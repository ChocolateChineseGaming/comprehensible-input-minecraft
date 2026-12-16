package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.ActionLog;
import com.plortinus.comprehensibleinput.LearningLevel;
import com.plortinus.comprehensibleinput.NarrationPace;
import com.plortinus.comprehensibleinput.NarrationScheduler;
import com.plortinus.comprehensibleinput.PackagedSpeech;
import com.plortinus.comprehensibleinput.SpeechTiming;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static com.plortinus.comprehensibleinput.ActionLog.Filter.*;

/** Confirm both halves of a fast real door interaction without pausing or clearing a caption between events. */
public final class InterruptionsGameTest implements FabricClientGameTest {
	// Read a separate stream of the sound Minecraft selected. Packaged speech
	// has no in-memory PCM, so measure the Ogg too, including in offline tests.
	private record Clip(ByteBuffer pcm, int end, int ticks) {
		private static Clip read(SpeechSound speech) throws IOException {
			try (var stream = speech.getAudioStream(null, null, false).join()) {
				var data = stream.read(Integer.MAX_VALUE);
				if (data != null) return measure(data.order(ByteOrder.LITTLE_ENDIAN), 22050, 1);
			}
			var resources = Minecraft.getInstance().getResourceManager();
			try (var input = resources.open(speech.getSound().getPath()); var audio = new JOrbisAudioStream(input)) {
				var format = audio.getFormat();
				int rate = (int) format.getSampleRate(), channels = format.getChannels();
				var data = audio.read(10 * rate * channels * 2);
				return measure(data.order(format.isBigEndian() ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN), rate, channels);
			}
		}

		private static Clip measure(ByteBuffer data, int rate, int channels) {
			int end = SpeechTiming.endTicks(data, rate, channels);
			if (end <= 0) throw new AssertionError("Silent or missing speech");
			return new Clip(data, end, Math.ceilDiv(data.remaining() * 10, rate * channels));
		}
	}

	private static void verifyBundledTiming(ClientGameTestContext context, ComprehensibleInputClient mod) {
		var sound = context.computeOnClient(c -> {
			var choice = Voice.FALLBACK.getFirst().forLine(mod.previewLine);
			var sample = new SpeechSound(choice, mod.previewLine.id(), new byte[0], mod.learning.voiceVolume());
			if (!sample.resolveAndSelectSound(c.getSoundManager())) throw new AssertionError("Missing voice sample");
			sample.measureSpeech(c);
			return sample;
		});
		context.waitFor(c -> sound.speechTicks() > 0, 100);
		System.out.println("Verified bundled speech timing " + sound.speechTicks() + " ticks");
	}

	private static void use(ClientGameTestContext context, BlockPos pos, Direction face) {
		context.runOnClient(c -> c.gameMode.useItemOn(c.player, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(pos).relative(face, 0.5), face, pos, false)));
	}

	private static void toggle(ClientGameTestContext context, ComprehensibleInputClient mod, BlockPos door, Action expected) {
		long before = context.computeOnClient(c -> mod.history.find(ALL, "").getFirst().id());
		use(context, door, Direction.NORTH);
		context.waitFor(c -> {
			var last = mod.history.find(ALL, "").getFirst();
			return last.id() > before && last.card().sentence().action() == expected;
		}, 8);
	}

	private static void burst(ClientGameTestContext context, ComprehensibleInputClient mod, BlockPos door, int end) {
		context.runOnClient(c -> {
			mod.selectPace(NarrationPace.DEFAULT.withMode(NarrationPace.Mode.ON_DEMAND));
			mod.selectPace(NarrationPace.DEFAULT);
		});
		toggle(context, mod, door, Action.OPEN_DOOR);
		toggle(context, mod, door, Action.CLOSE_DOOR);
		// With the warmed Yun sample the new clicks land inside the extra wait.
		int expected = NarrationScheduler.finishAt(20, end);
		boolean waitForTail = expected >= 27;
		if (waitForTail) context.waitFor(c -> mod.caption.readingAge() >= 20, 25);
		int started = context.computeOnClient(c -> c.player.tickCount - mod.caption.readingAge());
		toggle(context, mod, door, Action.OPEN_DOOR);
		toggle(context, mod, door, Action.CLOSE_DOOR);
		context.runOnClient(c -> {
			if (mod.caption.current().action() != Action.OPEN_DOOR) throw new AssertionError("Lost the first reading");
		});
		context.waitFor(c -> mod.caption.current().action() == Action.CLOSE_DOOR, 54);
		context.runOnClient(c -> {
			int elapsed = c.player.tickCount - mod.caption.age() - started;
			if (waitForTail && Math.abs(elapsed - expected) > 1)
				throw new AssertionError("A later click moved the deadline " + elapsed);
			var rows = mod.history.find(ALL, "").subList(0, 4);
			if (rows.getFirst().status() != ActionLog.Status.SHOWN || rows.get(1).status() != ActionLog.Status.QUIET
					|| rows.get(2).status() != ActionLog.Status.QUIET || !mod.history.find(INTERRUPTED, "").contains(rows.getLast()))
				throw new AssertionError("Wrong occurrence after rapid switches " + rows);
			System.out.println("Verified fast open-close-open-close, only the last close took over at " + elapsed + " ticks");
		});
	}

	// Eat twice in the world. The second finish occurs inside the normal 20 s repeat window.
	private static void mealSwitch(ClientGameTestContext context, ComprehensibleInputClient mod, String meal,
			BlockPos door, Action next, ArrayList<Clip> clips, ArrayList<Integer> starts, ArrayList<Integer> voiceDelays) {
		context.getInput().lookAt(door.above(5));
		context.runOnClient(c -> {
			mod.selectPace(NarrationPace.DEFAULT.withMode(NarrationPace.Mode.ON_DEMAND));
			mod.selectPace(NarrationPace.DEFAULT);
			mod.learning.restore(meal);
		});
		int index = context.computeOnClient(c -> clips.size());
		context.runOnClient(c -> c.options.keyUse.setDown(true));
		context.waitFor(c -> mod.caption.current() != null && mod.caption.current().action() == Action.FINISH_EATING, 80);
		context.runOnClient(c -> c.options.keyUse.setDown(false));
		context.waitFor(c -> clips.size() > index, 100);
		var first = context.computeOnClient(c -> mod.history.find(ALL, meal).getFirst());
		int end = context.computeOnClient(c -> clips.get(index).end());
		toggle(context, mod, door, next);
		context.waitFor(c -> clips.size() > index + 1, 100);
		var cut = context.computeOnClient(c -> mod.history.find(INTERRUPTED, meal).getFirst());
		int expected = NarrationScheduler.finishAt(20, end);
		boolean interrupted = expected < end;
		context.runOnClient(c -> {
			int delay = starts.get(index + 1) - voiceDelays.get(index + 1) - starts.get(index);
			if (cut.id() != first.id() || (cut.status() == ActionLog.Status.INTERRUPTED) != interrupted
					|| mod.caption.current().action() != next || Math.abs(delay - expected) > 1
					|| (end <= 50 && delay < end) || !meal.equals(cut.card().sentence().chinese()))
				throw new AssertionError("Meal switch " + end + " / " + delay + " " + cut);
			System.out.println("Verified " + meal + " switch at " + delay + " ticks, end " + end + ", " + cut.status());
		});
		context.waitTicks(162);
		context.runOnClient(c -> {
			if (clips.size() != index + 2 || mod.caption.visible()) throw new AssertionError("Old action replayed on its own");
			c.options.keyUse.setDown(true);
		});
		context.waitFor(c -> mod.history.find(ALL, meal).getFirst().id() > first.id(), 80);
		context.runOnClient(c -> {
			c.options.keyUse.setDown(false);
			var last = mod.history.find(ALL, meal).getFirst();
			if ((last.status() == ActionLog.Status.SHOWN) != interrupted)
				throw new AssertionError("Incorrect early retry " + last);
		});
		if (interrupted) {
			context.waitFor(c -> clips.size() == index + 3, 80);
			context.runOnClient(c -> {
				int gap = starts.getLast() - starts.get(index);
				if (gap < 200 || gap >= 400 || !clips.get(index).equals(clips.getLast()))
					throw new AssertionError("Did not hear the same full recording on a fresh action " + gap);
				System.out.println("Verified one early retry on a new meal after " + gap + " ticks");
			});
		}
	}

	private static void reviewQuiet(ClientGameTestContext context, ComprehensibleInputClient mod, boolean voice,
			ArrayList<Clip> clips) {
		var before = context.computeOnClient(c -> mod.history.find(ALL, ""));
		context.getInput().pressKey(InputConstants.KEY_K);
		context.waitForScreen(LearningScreen.class);
		context.clickScreenButton("History");
		context.waitForScreen(MandarinScreen.class);
		context.clickScreenButton("Quiet");
		context.runOnClient(c -> {
			var widgets = Screens.getWidgets(c.gui.screen());
			var box = widgets.stream().filter(EditBox.class::isInstance)
					.map(EditBox.class::cast).findFirst().orElseThrow();
			box.setValue("CLOSED");
			if (Screens.getWidgets(c.gui.screen()).stream().noneMatch(w -> w.getMessage().getString().equals("我关上了门。"))
					|| Screens.getWidgets(c.gui.screen()).stream().anyMatch(w -> w.getMessage().getString().equals("我打开了门。")))
				throw new AssertionError("Wrong result for English search");
			box.setValue("我关上了门");
		});
		context.takeScreenshot("quiet-search");
		if (voice) {
			int count = context.computeOnClient(c -> clips.size());
			context.clickScreenButton("Replay");
			context.waitFor(c -> clips.size() > count, 80);
			context.runOnClient(c -> {
				if (!clips.getLast().equals(clips.get(1))) throw new AssertionError("Wrong quiet sentence");
			});
		}
		context.clickScreenButton("我关上了门。");
		context.clickScreenButton("Show answer");
		context.takeScreenshot("quiet-answer");
		context.clickScreenButton("Grammar · HSK 3");
		context.waitForScreen(HskScreen.class);
		context.takeScreenshot("hsk-quiet");
		context.clickScreenButton("Back");
		context.waitForScreen(MandarinScreen.class);
		context.clickScreenButton("Back");
		context.runOnClient(c -> {
			if (!mod.history.find(ALL, "").equals(before)) throw new AssertionError("Looking up a quiet action changed history");
			if (Screens.getWidgets(c.gui.screen()).stream().noneMatch(w -> w instanceof EditBox box && box.getValue().equals("我关上了门")))
				throw new AssertionError("Returning from a sentence lost the query");
			System.out.println("Verified Quiet replay, Chinese and English search and unchanged history");
		});
		context.clickScreenButton("Back");
		context.clickScreenButton("Done");
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			var mod = FabricLoader.getInstance().getEntrypoints("client", ClientModInitializer.class).stream()
					.filter(ComprehensibleInputClient.class::isInstance)
					.map(ComprehensibleInputClient.class::cast).findFirst().orElseThrow();
			var oldLevel = context.computeOnClient(c -> mod.learning.level());
			var oldPace = context.computeOnClient(c -> mod.learning.pace());
			verifyBundledTiming(context, mod);
			var previous = context.computeOnClient(c -> mod.history.find(INTERRUPTED, "dakai").stream()
					.filter(e -> e.card().sentence().chinese().equals("我打开了门。")).findFirst().orElse(null));
			var heard = new ArrayList<String>();
			var starts = new ArrayList<Integer>();
			var voiceDelays = new ArrayList<Integer>();
			var clips = new ArrayList<Clip>();
			SoundEventListener listener = (sound, event, range, relative) -> {
				if (sound instanceof SpeechSound speech) {
					if (net.minecraft.client.Minecraft.getInstance().gui.screen() == null) {
						heard.add(mod.caption.current().chinese());
					}
					// Read a separate stream. The HUD still shows the newer sentence during a menu replay.
					try {
						clips.add(Clip.read(speech));
					} catch (IOException e) {
						throw new UncheckedIOException(e);
					}
					voiceDelays.add(mod.caption.age());
					starts.add(net.minecraft.client.Minecraft.getInstance().player.tickCount);
				}
			};
			try {
				context.runOnClient(c -> {
					mod.selectLevel(LearningLevel.BEGINNER);
					mod.selectPace(NarrationPace.DEFAULT.withMode(NarrationPace.Mode.ON_DEMAND));
					mod.learning.restore("我打开了门。");
					mod.learning.restore("我关上了门。");
				});
				boolean voice = context.computeOnClient(c -> mod.canSynthesize(mod.selectedVoice)
						|| PackagedSpeech.recording(mod.selectedVoice.name(), "我打开了门。", LearningLevel.BEGINNER.speechRate) != null);
				world.getServer().runCommand("gamemode survival @a");
				var door = context.computeOnClient(c -> c.player.blockPosition().south(2));
				world.getServer().runCommand("setblock " + door.getX() + " " + (door.getY() - 1) + " " + door.getZ() + " stone");
				world.getServer().runCommand("item replace entity @p weapon.mainhand with oak_door");
				context.waitFor(c -> c.player.getMainHandItem().is(Items.OAK_DOOR) && c.level.getBlockState(door.below()).is(Blocks.STONE));
				context.getInput().lookAt(door);
				use(context, door.below(), Direction.UP);
				context.waitFor(c -> c.level.getBlockState(door).is(Blocks.OAK_DOOR) && !mod.recent.isEmpty());
				context.runOnClient(c -> {
					mod.selectPace(NarrationPace.DEFAULT);
					c.getSoundManager().addListener(listener);
				});
				use(context, door, Direction.NORTH);
				context.waitFor(c -> mod.caption.current() != null && mod.caption.current().action() == Action.OPEN_DOOR);
				if (voice) context.waitFor(c -> heard.size() == 1, 80);
				context.takeScreenshot("follow-open");
				use(context, door.above(), Direction.NORTH);
				context.waitFor(c -> mod.recent.getFirst().sentence().action() == Action.CLOSE_DOOR);
				context.runOnClient(c -> {
					if (c.isPaused() || c.gui.screen() != null || mod.caption.current().action() != Action.OPEN_DOOR)
						throw new AssertionError("Lost first words, or paused to switch");
				});
				context.waitFor(c -> mod.caption.current().action() == Action.CLOSE_DOOR, 54);
				if (voice) context.waitFor(c -> heard.size() == 2, 80);
				context.takeScreenshot("follow-close");
				var cut = context.computeOnClient(c -> {
					var entry = mod.history.find(INTERRUPTED, "dakai").getFirst();
					if (entry.card().sentence().action() != Action.OPEN_DOOR || entry.observation() == null
							|| !entry.observation().source().object().equals("block/minecraft:oak_door")) throw new AssertionError(entry);
					if (voice) {
						int protectedTicks = starts.get(1) - voiceDelays.get(1) - starts.get(0);
						int end = clips.getFirst().end();
						int expected = NarrationScheduler.finishAt(20, end);
						var status = end <= expected ? ActionLog.Status.REPLACED : ActionLog.Status.INTERRUPTED;
						if (!heard.equals(java.util.List.of("我打开了门。", "我关上了门。"))
								|| entry.status() != status || Math.abs(protectedTicks - expected) > 1)
							throw new AssertionError(heard + " " + starts + " delays " + voiceDelays + " " + entry);
						System.out.println("Verified speech end " + end + " ticks, handoff after " + protectedTicks
								+ " ticks, full file " + clips.getFirst().ticks() + " ticks");
					}
					if (c.gui.screen() != null || c.isPaused()) throw new AssertionError("Automatic switch opened a screen");
					System.out.println("Verified automatic door switch " + heard + " at ticks " + starts + ", " + entry.status());
					if (voice) System.out.println("Door voice starts after caption, in ticks: " + voiceDelays);
					return entry;
				});

				var ground = door.below().east();
				world.getServer().runCommand("setblock " + ground.getX() + " " + ground.getY() + " " + ground.getZ() + " stone");
				world.getServer().runCommand("item replace entity @p weapon.mainhand with dirt");
				context.waitFor(c -> c.player.getMainHandItem().is(Items.DIRT) && c.level.getBlockState(ground).is(Blocks.STONE));
				context.waitTicks(45);
				context.getInput().pressKey(InputConstants.KEY_K);
				context.waitForScreen(LearningScreen.class);
				context.takeScreenshot("menu-beginner");
				context.clickScreenButton("History");
				context.waitForScreen(MandarinScreen.class);
				context.takeScreenshot("interruption-history");
				context.clickScreenButton("Interrupted");
				context.runOnClient(c -> {
					var box = Screens.getWidgets(c.gui.screen()).stream().filter(EditBox.class::isInstance)
							.map(EditBox.class::cast).findFirst().orElseThrow();
					box.setValue("da");
					box.insertText("kai");
					if (Screens.getWidgets(c.gui.screen()).stream().noneMatch(w -> w.getMessage().getString().equals("我打开了门。"))
							|| Screens.getWidgets(c.gui.screen()).stream().anyMatch(w -> w.getMessage().getString().equals("我关上了门。")))
						throw new AssertionError("Incorrect search results for " + box.getValue());
				});
				context.takeScreenshot("interrupted-search");
				if (voice) {
					context.clickScreenButton("Replay");
					context.waitFor(c -> clips.size() == 3, 80);
					context.runOnClient(c -> {
						var original = clips.getFirst();
						if (original.ticks() <= 20 || !original.equals(clips.get(2))
								|| original.equals(clips.get(1))) throw new AssertionError("Replay did not play the full original audio");
						System.out.println("Verified complete replay, all " + original.pcm().remaining() + " PCM bytes match the original");
					});
				}
				context.clickScreenButton("我打开了门。");
				context.clickScreenButton("Show answer");
				context.takeScreenshot("interrupted-answer");
				context.clickScreenButton("Grammar · HSK 1");
				context.waitForScreen(HskScreen.class);
				context.takeScreenshot("hsk-interrupted");
				context.clickScreenButton("Back");
				context.waitForScreen(MandarinScreen.class);
				context.clickScreenButton("Compare");
				context.waitForScreen(ComparisonScreen.class);
				context.clickScreenButton("Back");
				context.clickScreenButton("Back");
				context.clickScreenButton("Back");
				context.clickScreenButton("Done");
				context.waitFor(c -> c.gui.screen() == null);
				context.runOnClient(c -> {
					if (mod.learning.understood(cut.card().sentence()) || !mod.history.find(INTERRUPTED, "opened").getFirst().equals(cut)
							|| mod.recent.getFirst().sentence().action() != Action.CLOSE_DOOR)
						throw new AssertionError("History playback mutated learning or action order");
					System.out.println("Verified filtered history search, replay and original comparison");
					if (previous != null) {
						if (previous.id() >= cut.id() || !mod.history.find(INTERRUPTED, "我打开了门").contains(previous)
								|| previous.observation() == null || !previous.observation().source().equals(cut.observation().source()))
							throw new AssertionError("Earlier occurrence lost after a restart");
						System.out.println("Verified saved door observation " + previous.id() + " alongside new occurrence " + cut.id());
					}
				});
				if (voice) {
					use(context, ground, Direction.UP);
					context.waitFor(c -> c.level.getBlockState(ground.above()).is(Blocks.DIRT)
							&& mod.history.find(ALL, "").getFirst().card().sentence().action() == Action.PLACE);
					context.runOnClient(c -> {
						var last = mod.history.find(ALL, "").getFirst();
						if (last.status() != ActionLog.Status.QUIET || mod.caption.current().action() != Action.CLOSE_DOOR
								|| clips.size() != 3) throw new AssertionError("An automatic action cut into replay");
						System.out.println("Verified uninterrupted manual replay after returning to play, placement kept in Quiet");
					});
				}
				int end = voice ? context.computeOnClient(c -> clips.getFirst().end()) : 0;
				burst(context, mod, door, end);
				reviewQuiet(context, mod, voice, clips);
				if (voice) {
					world.getServer().runCommand("item replace entity @p weapon.mainhand with golden_apple 2");
					context.waitFor(c -> c.player.getMainHandItem().is(Items.GOLDEN_APPLE));
					mealSwitch(context, mod, "我吃完金苹果了。", door, Action.OPEN_DOOR, clips, starts, voiceDelays);
					world.getServer().runCommand("item replace entity @p weapon.mainhand with enchanted_golden_apple 2");
					context.waitFor(c -> c.player.getMainHandItem().is(Items.ENCHANTED_GOLDEN_APPLE));
					mealSwitch(context, mod, "我吃完附魔金苹果了。", door, Action.CLOSE_DOOR, clips, starts, voiceDelays);
				}
			} finally {
				context.runOnClient(c -> {
					c.options.keyUse.setDown(false);
					c.getSoundManager().removeListener(listener);
					mod.selectLevel(oldLevel);
					mod.selectPace(oldPace);
				});
			}
		}
	}
}
