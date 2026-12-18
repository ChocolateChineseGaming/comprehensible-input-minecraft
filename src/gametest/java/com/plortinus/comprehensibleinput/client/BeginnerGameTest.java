package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.ActionLog;
import com.plortinus.comprehensibleinput.AnkiCard;
import com.plortinus.comprehensibleinput.LearningLevel;
import com.plortinus.comprehensibleinput.NarrationPace;
import com.plortinus.comprehensibleinput.PackagedSpeech;
import com.plortinus.comprehensibleinput.SentenceLibrary;
import com.plortinus.comprehensibleinput.VoicePack;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** A continuous beginner session. No resetting the timer between actions or simulating narration calls. */
public final class BeginnerGameTest implements FabricClientGameTest {
	private static String position(BlockPos pos) { return pos.getX() + " " + pos.getY() + " " + pos.getZ(); }

	private static void start(ClientGameTestContext context, BlockPos target) {
		context.getInput().lookAt(target);
		context.waitTicks(4);
		context.runOnClient(c -> {
			c.options.keyAttack.setDown(true);
			c.gameMode.startDestroyBlock(target, Direction.NORTH);
		});
	}

	private static void release(ClientGameTestContext context) {
		context.runOnClient(c -> c.options.keyAttack.setDown(false));
	}

	private static void expect(ClientGameTestContext context, ComprehensibleInputClient mod, String text, String image) {
		context.waitFor(c -> mod.caption.current() != null && mod.caption.current().chinese().equals(text), 80);
		context.takeScreenshot("beginner-" + image);
	}

	private static void expectQuietMovement(ClientGameTestContext context, ComprehensibleInputClient mod,
			String text, long after, AnkiCard replay) {
		context.waitFor(c -> mod.history.find(ActionLog.Filter.QUIET, text).stream()
				.anyMatch(entry -> entry.id() > after && entry.card().sentence().chinese().equals(text)), 65);
		context.runOnClient(c -> {
			if (!replay.equals(mod.currentOrLatest()) || mod.recent.stream().anyMatch(a -> a.sentence().chinese().equals(text)))
				throw new AssertionError("Movement changed the replay target " + text);
			System.out.println("Verified quiet movement " + text + " with unchanged replay target");
		});
	}

	private static void replayQuietJump(ClientGameTestContext context, ComprehensibleInputClient mod,
			List<String> replays, boolean voice) {
		var before = context.computeOnClient(c -> mod.history.find(ActionLog.Filter.ALL, ""));
		var jump = context.computeOnClient(c -> mod.history.find(ActionLog.Filter.QUIET, "我跳起来了").getFirst().card());
		context.getInput().pressKey(InputConstants.KEY_K);
		context.waitForScreen(LearningScreen.class);
		context.clickScreenButton("History");
		context.waitForScreen(MandarinScreen.class);
		context.clickScreenButton("Quiet");
		context.runOnClient(c -> {
			Screens.getWidgets(c.gui.screen()).stream().filter(EditBox.class::isInstance)
					.map(EditBox.class::cast).findFirst().orElseThrow().setValue("我跳起来了");
			if (Screens.getWidgets(c.gui.screen()).stream().noneMatch(w -> w.getMessage().getString().equals(jump.sentence().chinese())))
				throw new AssertionError("Missing quiet jump");
		});
		context.takeScreenshot("beginner-jump-history");
		if (voice) {
			context.clickScreenButton("Replay");
			context.waitFor(c -> replays.size() == 1, 100);
			context.runOnClient(c -> {
				if (jump.suffix() != null && !jump.suffix().equals(replays.getFirst())) throw new AssertionError("Wrong movement recording");
			});
		}
		context.clickScreenButton("Back");
		context.clickScreenButton("Done");
		context.waitFor(c -> c.gui.screen() == null && !c.isPaused());
		if (!before.equals(context.computeOnClient(c -> mod.history.find(ActionLog.Filter.ALL, ""))))
			throw new AssertionError("Replaying a quiet jump changed history");
		System.out.println("Verified quiet jump lookup and replay in History");
	}

	private static void checkSimultaneous(ComprehensibleInputClient mod) {
		var placed = new Event(Action.PLACE, "block/minecraft:dirt", 1);
		var pickup = new Event(Action.PICKUP, "item/minecraft:wheat_seeds", 1);
		for (boolean directFirst : List.of(true, false)) {
			for (boolean follow : List.of(true, false)) {
				ObjectEvents.submit(directFirst ? placed : pickup);
				ObjectEvents.submit(directFirst ? pickup : placed);
				var expected = follow ? List.of(placed, pickup) : List.of(directFirst ? pickup : placed);
				var quiet = new ArrayList<Event>();
				if (!ObjectEvents.poll(mod.vocabulary, follow, quiet::add).equals(expected)
						|| !ObjectEvents.poll(mod.vocabulary, follow, quiet::add).isEmpty()
						|| !quiet.equals(follow ? List.of() : List.of(directFirst ? placed : pickup)))
					throw new AssertionError("Wrong order or delayed playback");
				quiet.clear();
				var wheat = new Event(Action.PICKUP, "item/minecraft:wheat", 1);
				var harvest = new Event(Action.HARVEST, "block/minecraft:wheat", 1);
				var first = directFirst ? wheat : pickup;
				var last = directFirst ? pickup : wheat;
				ObjectEvents.submit(harvest);
				ObjectEvents.submit(first);
				ObjectEvents.submit(last);
				var primary = ObjectEvents.poll(mod.vocabulary, follow, quiet::add);
				if (!primary.equals(follow ? List.of(harvest, last) : List.of(last))
						|| !quiet.equals(follow ? List.of(first) : List.of(harvest, first))
						|| !ObjectEvents.poll(mod.vocabulary, follow, quiet::add).isEmpty())
					throw new AssertionError("Simultaneous wheat and seed pickups " + primary + " / " + quiet);
			}
		}
	}

	private static void verifyOffline(ComprehensibleInputClient mod) {
		var voice = Voice.FALLBACK.getFirst();
		String name = voice.name();
		if (!PackagedSpeech.voices().equals(Set.of(name)))
			throw new AssertionError("Expected one offline narrator, got " + PackagedSpeech.voices());
		var readings = new VoicePack(SentenceLibrary.load(), mod.vocabulary).readings(!Voice.PORTABLE);
		var assets = new HashSet<String>();
		for (var line : readings) {
			String asset = PackagedSpeech.recording(name, line.chinese(), line.rate());
			if (asset == null || !assets.add(asset))
				throw new AssertionError("Missing recording or reused speed " + name + " " + line);
		}
		int rate = LearningLevel.BEGINNER.speechRate;
		for (var line : mod.narration.examples(LearningLevel.BEGINNER)) {
			var choice = mod.readingVoice(voice, line, LearningLevel.BEGINNER);
			if (!name.equals(choice.name()) || choice.rate() != rate || choice.bundledSuffix() == null
					|| !choice.bundledSuffix().equals(PackagedSpeech.recording(name, line.chinese(), rate)))
				throw new AssertionError("Wrong beginner preview " + choice);
		}
		System.out.println("Verified " + readings.size() + " offline recordings for " + name);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			var mod = FabricLoader.getInstance().getEntrypoints("client", ClientModInitializer.class).stream()
					.filter(ComprehensibleInputClient.class::isInstance)
					.map(ComprehensibleInputClient.class::cast).findFirst().orElseThrow();
			world.getServer().runCommand("gamemode survival @a");
			context.waitFor(c -> !mod.refreshing() && c.player.onGround() && !c.player.isCreative());
			var level = context.computeOnClient(c -> mod.learning.level());
			var pace = context.computeOnClient(c -> mod.learning.pace());
			var selected = context.computeOnClient(c -> mod.selectedVoice);
			boolean packed = !PackagedSpeech.voices().isEmpty();
			var heard = new ArrayList<String>();
			var replays = new ArrayList<String>();
			var times = new ArrayList<Integer>();
			SoundEventListener listener = (sound, event, range, relative) -> {
				if (sound instanceof SpeechSound) {
					if (Minecraft.getInstance().gui.screen() instanceof MandarinScreen) {
						replays.add(sound.getIdentifier().getPath());
						return;
					}
					heard.add(mod.caption.current().chinese());
					if (packed) {
						var card = mod.currentOrLatest();
						String name = Voice.FALLBACK.getFirst().name();
						String id = PackagedSpeech.recording(name, heard.getLast(), LearningLevel.BEGINNER.speechRate);
						if (id == null || !id.equals(sound.getIdentifier().getPath()) || !id.equals(card.suffix())
								|| !card.voice().equals(name) || card.rate() != LearningLevel.BEGINNER.speechRate)
							throw new AssertionError("Wrong sound for " + heard.getLast() + " " + card);
					}
					times.add(Minecraft.getInstance().player.tickCount);
					System.out.println("Beginner speech " + times.getLast() + " " + heard.getLast());
				}
			};
			context.runOnClient(c -> {
				mod.selectLevel(LearningLevel.BEGINNER);
				mod.selectPace(NarrationPace.DEFAULT);
				if (packed) {
					verifyOffline(mod);
					// Even on a Mac with system voices installed, exercise the path where
					// the preferred system voice is missing and only the pack can speak.
					mod.selectedVoice = new Voice("Unavailable test voice", null);
				}
				c.getSoundManager().addListener(listener);
			});
			boolean voice = packed || context.computeOnClient(c -> mod.canSynthesize(mod.selectedVoice));
			var target = context.computeOnClient(c -> c.player.blockPosition().south(2));
			try {
				world.getServer().runCommand("setblock " + position(target) + " grass_block");
				context.waitFor(c -> c.level.getBlockState(target).is(Blocks.GRASS_BLOCK));
				start(context, target);
				expect(context, mod, "我在挖土。", "dig");
				release(context);
				context.runOnClient(c -> {
					var line = mod.caption.current();
					if (!"草方块 · Grass Block".equals(line.detail())) throw new AssertionError(line);
				});
				// Replacing a block or looking at it must not dismiss a reading.
				// Only the confirmed start of a different action retires the label.
				world.getServer().runCommand("setblock " + position(target) + " oak_log");
				context.waitFor(c -> c.level.getBlockState(target).is(Blocks.OAK_LOG));
				context.waitTicks(72);
				context.runOnClient(c -> {
					if (mod.caption.current() == null || !mod.caption.current().chinese().equals("我在挖土。"))
						throw new AssertionError("Looking at another block retired the card");
				});
				start(context, target);
				context.waitFor(c -> mod.recent.getFirst().sentence().chinese().equals("我在敲木头。"), 12);
				context.runOnClient(c -> {
					if (mod.caption.visible() || !mod.caption.reading())
						throw new AssertionError("Old block label stayed visible or its handoff clock was lost");
					System.out.println("Verified looking preserves the old card and digging a different block hides it");
				});
				expect(context, mod, "我在敲木头。", "wood");
				release(context);
				context.waitFor(c -> !mod.caption.visible(), 200);

				world.getServer().runCommand("setblock " + position(target) + " short_grass");
				context.waitFor(c -> c.level.getBlockState(target).is(Blocks.SHORT_GRASS));
				start(context, target);
				release(context);
				expect(context, mod, "我除掉了草。", "grass");
				context.waitFor(c -> !mod.caption.visible(), 200);
				world.getServer().runCommand("setblock " + position(target) + " poppy");
				context.waitFor(c -> c.level.getBlockState(target).is(Blocks.POPPY));
				start(context, target);
				release(context);
				expect(context, mod, "我摘了一朵花。", "flower");
				context.waitFor(c -> !mod.caption.visible(), 200);
				long beforeMovement = context.computeOnClient(c -> mod.history.find(ActionLog.Filter.ALL, "").getFirst().id());
				var afterFlower = context.computeOnClient(c -> mod.currentOrLatest());
				context.runOnClient(c -> c.options.keyJump.setDown(true));
				context.waitFor(c -> !c.player.onGround(), 20);
				context.runOnClient(c -> c.options.keyJump.setDown(false));
				expectQuietMovement(context, mod, "我跳起来了。", beforeMovement, afterFlower);
				context.waitFor(c -> c.player.onGround(), 30);
				if (context.computeOnClient(c -> mod.caption.visible())) throw new AssertionError("Jump showed a card");
				// Collect immediately on landing. No movement timer should delay the pickup.
				world.getServer().runCommand("execute at @p run summon item ~ ~ ~ {Item:{id:'minecraft:stick',count:1}}");
				context.waitFor(c -> mod.caption.current() != null && mod.caption.current().chinese().equals("我拿到了一根木棍。"), 15);
				var stick = context.computeOnClient(c -> mod.currentOrLatest());
				context.takeScreenshot("beginner-jump-pickup-stick");
				context.runOnClient(c -> c.options.keyShift.setDown(true));
				expectQuietMovement(context, mod, "我蹲着。", beforeMovement, stick);
				context.runOnClient(c -> c.options.keyShift.setDown(false));
				if (voice) context.waitFor(c -> heard.size() == 5 && heard.getLast().equals("我拿到了一根木棍。"), 100);
				context.waitFor(c -> !mod.caption.visible(), 200);

				// Run away from the earlier plant drops, then walk after a separate pickup.
				context.getInput().lookAt(context.computeOnClient(c -> c.player.blockPosition().north(6)));
				context.runOnClient(c -> {
					c.options.keyUp.setDown(true);
					c.options.keySprint.setDown(true);
				});
				expectQuietMovement(context, mod, "我在跑步。", beforeMovement, stick);
				context.runOnClient(c -> {
					c.options.keySprint.setDown(false);
					c.options.keyUp.setDown(false);
					if (mod.caption.visible()) throw new AssertionError("Sprinting showed a card");
				});
				context.waitTicks(8);
				world.getServer().runCommand("execute at @p run summon item ~ ~ ~ {Item:{id:'minecraft:sand',count:1}}");
				expect(context, mod, "我捡到了沙子。", "sprint-pickup-sand");
				var sandPickup = context.computeOnClient(c -> mod.currentOrLatest());
				context.waitFor(c -> !mod.caption.visible(), 200);
				context.runOnClient(c -> c.options.keyLeft.setDown(true));
				expectQuietMovement(context, mod, "我在走路。", beforeMovement, sandPickup);
				context.runOnClient(c -> c.options.keyLeft.setDown(false));
				if (context.computeOnClient(c -> mod.caption.visible())) throw new AssertionError("Walking showed a card");
				context.takeScreenshot("beginner-walk-quiet");
				context.waitTicks(36);
				world.getServer().runCommand("execute at @p run summon item ~ ~ ~ {Item:{id:'minecraft:sugar_cane',count:1}}");
				expect(context, mod, "我捡到了甘蔗。", "walk-pickup-sugar-cane");
				context.waitTicks(80);
				String apple = "execute at @p run summon item ~ ~ ~ {Item:{id:'minecraft:apple',count:1}}";
				world.getServer().runCommand(apple);
				context.waitFor(c -> mod.recent.getFirst().sentence().chinese().equals("我捡到了一个苹果。"), 15);
				context.runOnClient(c -> {
					if (!mod.caption.current().chinese().equals("我捡到了甘蔗。")) throw new AssertionError("Pickup interrupted a card");
					if (voice && (!heard.equals(List.of("我在挖土。", "我在敲木头。", "我除掉了草。", "我摘了一朵花。",
							"我拿到了一根木棍。", "我捡到了沙子。", "我捡到了甘蔗。")) || times.getLast() - times.getFirst() >= 1200))
						throw new AssertionError(heard + " " + times);
					if (mod.recent.stream().anyMatch(a -> a.sentence().action() == Action.CHOPPING))
						throw new AssertionError("Bare hand reported as chopping");
					System.out.println("Verified continuous beginner play, speech ticks " + times);
				});
				context.waitFor(c -> !mod.caption.reading(), 80);
				// A real second pickup, less than 30 ticks after the first one.
				world.getServer().runCommand(apple);
				expect(context, mod, "我捡到了一个苹果。", "pickup");
				// Stop a new action before the apple card expires. It is history only, even after the fade.
				var crop = context.computeOnClient(c -> c.player.blockPosition().south(2));
				world.getServer().runCommand("setblock " + position(crop) + " stone");
				context.waitFor(c -> c.level.getBlockState(crop).is(Blocks.STONE));
				start(context, crop);
				context.waitFor(c -> mod.recent.getFirst().sentence().chinese().equals("我在挖石头。"), 15);
				release(context);
				context.waitFor(c -> !mod.caption.visible(), 150);
				context.waitTicks(10);
				context.runOnClient(c -> {
					if (mod.caption.visible() || voice && heard.size() != 8) throw new AssertionError("Replayed a stopped action");
				});

				world.getServer().runCommand("setblock " + position(crop.below()) + " farmland[moisture=7]");
				for (int age : List.of(0, 7)) {
					world.getServer().runCommand("setblock " + position(crop) + " wheat[age=" + age + "]");
					context.waitFor(c -> c.level.getBlockState(crop).is(Blocks.WHEAT));
					start(context, crop);
					release(context);
					context.waitFor(c -> c.level.getBlockState(crop).isAir(), 25);
					if (age == 0) {
						// A broken seedling can drop seeds inside or outside pickup range.
						// Always collect a seed here so the next harvest also tests a real handoff.
						world.getServer().runCommand("execute at @p run summon item ~ ~ ~ {Item:{id:'minecraft:wheat_seeds',count:1}}");
						expect(context, mod, "我捡到了种子。", "seed");
						if (voice) context.waitFor(c -> heard.size() == 9, 100);
						context.runOnClient(c -> {
							if (mod.recent.stream().anyMatch(a -> a.sentence().action() == Action.HARVEST))
								throw new AssertionError("Young wheat narrated as a harvest");
						});
					}
				}
				expect(context, mod, "我收了小麦。", "harvest");
				if (voice) context.waitFor(c -> heard.size() == 10, 100);
				String looseWheat = "execute at @p run summon item ~ ~ ~ {Item:{id:'minecraft:wheat',count:1}}";
				// Drops from the real crop may land just beyond pickup range. Guarantee a
				// separate pickup while the harvest is still visible, then check its own entry.
				int wheatBefore = context.computeOnClient(c -> mod.history.find(ActionLog.Filter.QUIET, "我拿到了小麦。").size());
				world.getServer().runCommand(looseWheat);
				context.waitFor(c -> mod.history.find(ActionLog.Filter.QUIET, "我拿到了小麦。").size() > wheatBefore, 30);
				context.runOnClient(c -> {
					if (mod.caption.current().action() != Action.HARVEST || mod.currentOrLatest().sentence().action() != Action.HARVEST)
						throw new AssertionError("A pickup replaced the harvest");
					if (voice && !heard.subList(7, 10).equals(List.of("我捡到了一个苹果。", "我捡到了种子。", "我收了小麦。")))
						throw new AssertionError(heard);
					checkSimultaneous(mod);
					System.out.println("Verified fresh pickups, simultaneous event priority and mature wheat only");
				});
				// Open inventory while still reading. After the card expires in the menu, craft once.
				world.getServer().runCommand("item replace entity @a inventory.0 with oak_log");
				context.waitFor(c -> c.player.inventoryMenu.getSlot(9).getItem().is(Items.OAK_LOG));
				context.getInput().pressKey(InputConstants.KEY_E);
				context.waitForScreen(InventoryScreen.class);
				context.waitFor(c -> !mod.caption.visible(), 180);
				VoiceMenuTest.clickSlot(context, 9);
				VoiceMenuTest.clickSlot(context, 1);
				context.waitFor(c -> c.player.inventoryMenu.getSlot(0).getItem().is(Items.OAK_PLANKS));
				VoiceMenuTest.clickSlot(context, 0);
				context.waitFor(c -> c.gui.screen() instanceof InventoryScreen && mod.caption.showingCraft()
						&& c.player.inventoryMenu.getCarried().is(Items.OAK_PLANKS)
						&& (!voice || heard.size() == 11 && heard.getLast().equals("我做了四块木板。")), 100);
				VoiceMenuTest.clickSlot(context, 9);
				context.getInput().pressKey(InputConstants.KEY_ESCAPE);
				context.waitFor(c -> c.gui.screen() == null);
				expect(context, mod, "我做了四块木板。", "craft");
				if (voice) context.waitFor(c -> heard.size() == 11 && heard.getLast().equals("我做了四块木板。"), 100);
				System.out.println("Verified craft narration immediately after reading in inventory");

				// Dig by hand to exercise the core action, then collect a different item while reading.
				context.waitFor(c -> !mod.caption.visible(), 180);
				// Leave the farmland alone. Filling it can push old crop drops into the player.
				var sand = context.computeOnClient(c -> c.player.blockPosition().north(2));
				world.getServer().runCommand("setblock " + position(sand) + " sand");
				context.waitFor(c -> c.level.getBlockState(sand).is(Blocks.SAND));
				start(context, sand);
				expect(context, mod, "我在挖沙子。", "sand");
				release(context);
				if (voice) context.waitFor(c -> heard.size() == 12 && heard.getLast().equals("我在挖沙子。"), 100);
				world.getServer().runCommand("execute at @p run summon item ~ ~ ~ {Item:{id:'minecraft:bread',count:1}}");
				context.waitFor(c -> mod.recent.getFirst().sentence().chinese().equals("我捡到了面包。"), 20);
				context.waitTicks(3);
				context.takeScreenshot("beginner-sand-quiet-pickup");
				context.runOnClient(c -> {
					var line = mod.caption.current();
					if (line == null || line.action() != Action.DIG_SAND || !line.chinese().equals("我在挖沙子。")
							|| !mod.currentOrLatest().sentence().equals(line) || voice && heard.size() != 12)
						throw new AssertionError("A quiet pickup changed the sand caption or replay target");
					System.out.println("Verified 我在挖沙子。 remains the visible card and replay target after a quiet pickup");
				});
				// A loose wheat item can be picked up without ever touching a crop.
				context.waitFor(c -> !mod.caption.visible(), 180);
				world.getServer().runCommand(looseWheat);
				expect(context, mod, "我拿到了小麦。", "pickup-wheat");
				if (voice) context.waitFor(c -> heard.size() == 13 && heard.getLast().equals("我拿到了小麦。"), 100);
				context.runOnClient(c -> {
					if (mod.caption.current().action() != Action.PICKUP
							|| !mod.currentOrLatest().sentence().english().equals("I got some wheat."))
						throw new AssertionError("A loose wheat item was confused with a harvest");
					System.out.println("Verified separate wheat harvest and pickup captions, audio and replay targets");
					mod.selectLevel(LearningLevel.INTERMEDIATE);
				});
				var before = context.computeOnClient(c -> List.copyOf(mod.recent));
				context.runOnClient(c -> c.options.keyJump.setDown(true));
				context.waitFor(c -> !c.player.onGround(), 20);
				context.runOnClient(c -> c.options.keyJump.setDown(false));
				context.waitFor(c -> c.player.onGround(), 30);
				context.runOnClient(c -> c.options.keyShift.setDown(true));
				context.waitTicks(10);
				context.runOnClient(c -> {
					c.options.keyShift.setDown(false);
					c.options.keyLeft.setDown(true);
				});
				context.waitTicks(37);
				context.runOnClient(c -> {
					c.options.keyLeft.setDown(false);
					if (mod.caption.visible() || !before.equals(mod.recent)) throw new AssertionError("Beginner movement leaked into Intermediate");
					System.out.println("Verified release before the reading deadline and no new Intermediate movement cues");
					mod.selectLevel(LearningLevel.BEGINNER);
				});
				replayQuietJump(context, mod, replays, voice);
				context.waitTicks(55);
				context.runOnClient(c -> {
					mod.selectPace(NarrationPace.PRACTICE);
					c.options.keyJump.setDown(true);
				});
				context.waitFor(c -> !c.player.onGround(), 20);
				context.runOnClient(c -> c.options.keyJump.setDown(false));
				expect(context, mod, "我跳起来了。", "practice-jump");
				if (voice) context.waitFor(c -> heard.size() == 14 && heard.getLast().equals("我跳起来了。"), 100);
				System.out.println("Verified automatic movement in Beginner Practice");
			} finally {
				context.runOnClient(c -> {
					c.options.keyAttack.setDown(false);
					c.options.keyJump.setDown(false);
					c.options.keySprint.setDown(false);
					c.options.keyUp.setDown(false);
					c.options.keyShift.setDown(false);
					c.options.keyLeft.setDown(false);
					c.getSoundManager().removeListener(listener);
					mod.selectedVoice = selected;
					mod.selectPace(pace);
					mod.selectLevel(level);
				});
			}
		}
	}
}
