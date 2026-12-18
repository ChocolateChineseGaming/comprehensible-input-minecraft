package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.ActionLog;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import com.plortinus.comprehensibleinput.LearningLevel;
import com.plortinus.comprehensibleinput.PackagedSpeech;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.sounds.SoundEventListener;
import java.util.ArrayList;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;

public final class VoiceMenuTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			context.runOnClient(client -> RegistryExport.write());
			context.getInput().pressKey(InputConstants.KEY_V);
			context.waitTicks(3);
			context.runOnClient(client -> {
				if (client.gui.screen() != null) throw new AssertionError("V opened a screen");
			});
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitForScreen(PauseScreen.class);
			context.takeScreenshot("pause-menu");
			var initialPosition = context.computeOnClient(client -> CaptionPosition.load());
			context.clickScreenButton("comprehensible-input.mandarin");
			context.waitForScreen(LearningScreen.class);
			context.clickScreenButton("Customize");

			var mod = FabricLoader.getInstance().getEntrypoints("client", ClientModInitializer.class).stream()
					.filter(ComprehensibleInputClient.class::isInstance)
					.map(ComprehensibleInputClient.class::cast).findFirst().orElseThrow();
			var previousLevel = context.computeOnClient(c -> mod.learning.level());
			context.runOnClient(c -> mod.selectLevel(LearningLevel.ORIGINAL));
			if (Voice.PORTABLE) {
				context.runOnClient(c -> {
					if (mod.voices.size() != 1 || !mod.selectedVoice.equals(Voice.FALLBACK.getFirst())
							|| mod.canSynthesize(mod.selectedVoice))
						throw new AssertionError("Expected one self-contained narrator");
					if (Screens.getWidgets(c.gui.screen()).stream().anyMatch(widget ->
							widget.getMessage().equals(Component.translatable("comprehensible-input.voice"))))
						throw new AssertionError("No picker needed for a single built-in narrator");
					for (var level : java.util.List.of(LearningLevel.BEGINNER, LearningLevel.INTERMEDIATE)) {
						for (var example : mod.narration.examples(level)) {
							var chosen = mod.readingVoice(mod.selectedVoice, example, level);
							if (chosen.rate() != level.speechRate || chosen.bundledSuffix() == null)
								throw new AssertionError("No graded example " + level + " " + example);
						}
					}
				});
				context.takeScreenshot("offline-customize");
			} else {
				openPicker(context);
				context.waitFor(c -> !mod.offline.checking());
				context.runOnClient(c -> {
					if (PackagedSpeech.voices().contains(mod.selectedVoice.name()) && !mod.offline.complete())
						throw new AssertionError("Incomplete offline voice " + mod.offline.ready() + "/" + mod.offline.total());
				});
				context.waitTicks(2);
				context.takeScreenshot("voice-picker");
				if (context.computeOnClient(c -> mod.canSynthesize(mod.selectedVoice) && !mod.offline.complete())) {
					int ready = context.computeOnClient(c -> mod.offline.ready());
					clickPack(context, mod, "offlinePrepare");
					context.waitFor(c -> mod.offline.running(), 20);
					context.takeScreenshot("offline-progress");
					context.waitFor(c -> mod.offline.ready() > ready, 320);
					context.waitTicks(2);
					clickPack(context, mod, "offlinePause");
					context.runOnClient(c -> {
						if (mod.offline.running()) throw new AssertionError("Voice preparation did not pause");
					});
				}
				context.clickScreenButton("Back");
				context.waitForScreen(LearningScreen.class);
				openPicker(context);
				context.getInput().pressKey(InputConstants.KEY_ESCAPE);
				context.waitForScreen(LearningScreen.class);
			}
			context.clickScreenButton("comprehensible-input.settings");
			context.takeScreenshot("anki-settings");
			context.clickScreenButton("Back");
			backToPause(context);
			context.waitForScreen(PauseScreen.class);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null && !client.isPaused());

			world.getServer().runCommand("gamemode survival @a");
			var log = context.computeOnClient(client -> client.player.blockPosition().south(2).above());
			world.getServer().runCommand("setblock " + log.getX() + " " + log.getY() + " " + log.getZ() + " oak_log");
			context.waitFor(client -> client.level.getBlockState(log).is(Blocks.OAK_LOG));
			var heard = new ArrayList<String>();
			SoundEventListener listener = (sound, event, range, relative) -> {
				if (sound instanceof SpeechSound) heard.add(sound.getIdentifier().toString());
			};
			context.runOnClient(c -> c.getSoundManager().addListener(listener));
			for (int attempt = 1; attempt <= 2; attempt++) {
				context.getInput().lookAt(log);
				context.waitTicks(5);
				context.runOnClient(client -> {
					client.options.keyAttack.setDown(true);
					client.gameMode.startDestroyBlock(log, Direction.NORTH);
				});
				try {
					context.waitFor(client -> client.gameMode.isDestroying(), 30);
					context.waitTicks(6);
					context.takeScreenshot("chopping-" + attempt);
				} finally {
					context.runOnClient(client -> client.options.keyAttack.setDown(false));
				}
				if (attempt == 1) {
					context.waitTicks(40);
					world.getServer().runCommand("item replace entity @a weapon.mainhand with wooden_axe");
					context.waitFor(c -> c.player.getMainHandItem().is(Items.WOODEN_AXE));
				}
			}
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitForScreen(PauseScreen.class);
			context.clickScreenButton("comprehensible-input.mandarin");
			context.waitForScreen(LearningScreen.class);
			context.clickScreenButton("History");

			context.runOnClient(c -> {
				c.getSoundManager().removeListener(listener);
				if (heard.isEmpty()) throw new AssertionError("No Mandarin playback for chopping");
				System.out.println("Mandarin playback events: " + heard);
			});
			context.takeScreenshot("recent");
			var rows = context.computeOnClient(client -> Screens.getWidgets(client.gui.screen()).stream()
					.map(w -> w.getMessage().getString()).filter(s -> s.endsWith("。") && s.startsWith("我")).toList());
			if (context.computeOnClient(c -> mod.recent.size()) != 2 || rows.size() < 2
					|| !rows.getFirst().contains("斧头砍原木") || !rows.get(1).contains("破坏橡木原木")) throw new AssertionError(rows);
			context.clickScreenButton(rows.getFirst());
			context.clickScreenButton("comprehensible-input.replay");
			context.clickScreenButton("comprehensible-input.answer");
			context.waitTicks(5);
			context.takeScreenshot("answer");
			context.clickScreenButton("Back");
			context.clickScreenButton("Back");
			context.clickScreenButton("Customize");
			context.clickScreenButton("comprehensible-input.position");
			context.waitForScreen(CaptionPositionScreen.class);
			context.clickScreenButton(initialPosition == CaptionPosition.BOTTOM_RIGHT
					? "comprehensible-input.position.bottom_left" : "comprehensible-input.position.bottom_right");
			context.takeScreenshot("position-preview");
			context.clickScreenButton("Cancel");
			context.waitForScreen(LearningScreen.class);
			checkPosition(context, initialPosition);
			context.clickScreenButton("comprehensible-input.position");
			context.waitForScreen(CaptionPositionScreen.class);
			context.clickScreenButton(initialPosition == CaptionPosition.TOP_LEFT
					? "comprehensible-input.position.top_right" : "comprehensible-input.position.top_left");
			context.clickScreenButton("Done");
			context.waitForScreen(LearningScreen.class);
			checkPosition(context, initialPosition == CaptionPosition.TOP_LEFT ? CaptionPosition.TOP_RIGHT : CaptionPosition.TOP_LEFT);
			backToPause(context);
			context.waitForScreen(PauseScreen.class);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);
			context.runOnClient(client -> {
				check(ActionDetector.breaking(Blocks.OAK_PLANKS.defaultBlockState(), net.minecraft.world.item.ItemStack.EMPTY), null);
				check(ActionDetector.breaking(Blocks.STONE.defaultBlockState(), net.minecraft.world.item.ItemStack.EMPTY), Action.MINE_STONE);
				check(ActionDetector.breaking(Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState(), net.minecraft.world.item.ItemStack.EMPTY), Action.MINE_DIAMOND);
				check(ActionDetector.breaking(Blocks.SAND.defaultBlockState(), net.minecraft.world.item.ItemStack.EMPTY), Action.DIG_SAND);
				check(ActionDetector.breaking(Blocks.GRASS_BLOCK.defaultBlockState(), Items.STICK.getDefaultInstance()), null);
				check(ActionDetector.using(Items.ENCHANTED_GOLDEN_APPLE.getDefaultInstance()), null);
				var water = ObjectEvents.item(Action.HOLD, PotionContents.createItemStack(Items.POTION, Potions.WATER), 1);
				if (!water.water()) throw new AssertionError(water);
				check(ActionDetector.using(Items.BREAD.getDefaultInstance()), Action.EAT_BREAD);
				check(ActionDetector.using(Items.CHICKEN.getDefaultInstance()), null);
				check(ActionDetector.using(Items.COOKED_CHICKEN.getDefaultInstance()), Action.EAT_CHICKEN);
				check(ActionDetector.using(Items.MILK_BUCKET.getDefaultInstance()), Action.DRINK_MILK);
				check(ActionDetector.using(PotionContents.createItemStack(Items.POTION, Potions.WATER)), Action.DRINK_WATER);
				check(ActionDetector.using(PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS)), Action.DRINK_POTION);
			});
			String pos = log.getX() + " " + log.getY() + " " + log.getZ();
			world.getServer().runCommand("setblock " + pos + " iron_ore");
			context.waitFor(client -> client.level.getBlockState(log).is(Blocks.IRON_ORE));
			context.getInput().lookAt(log);
			context.waitTicks(5);
			context.runOnClient(client -> {
				check(new ActionDetector().detect(client), null);
				client.options.keyAttack.setDown(true);
				client.gameMode.startDestroyBlock(log, Direction.NORTH);
			});
			context.waitTicks(6);
			context.runOnClient(client -> check(new ActionDetector().detect(client), Action.MINE_IRON));
			context.takeScreenshot("iron");
			context.runOnClient(client -> client.options.keyAttack.setDown(false));
			world.getServer().runCommand("setblock " + pos + " air");
			long beforeEating = context.computeOnClient(c -> lastMatching(mod, "吃完"));
			world.getServer().runCommand("item replace entity @a weapon.mainhand with golden_apple");
			context.waitFor(client -> client.player.getMainHandItem().is(Items.GOLDEN_APPLE));
			context.waitTicks(35);
			context.runOnClient(client -> {
				check(new ActionDetector().detect(client), null);
				client.options.keyUse.setDown(true);
			});
			context.waitFor(client -> client.player.isUsingItem(), 30);
			context.waitTicks(7);
			context.runOnClient(client -> check(new ActionDetector().detect(client), Action.EAT_GOLDEN_APPLE));
			context.takeScreenshot("eating");
			context.runOnClient(c -> c.options.keyUse.setDown(false));
			context.waitFor(c -> !c.player.isUsingItem());
			context.waitTicks(20);
			checkAbsent(context, mod, "吃完", beforeEating);
			context.runOnClient(c -> c.options.keyUse.setDown(true));
			context.waitFor(c -> c.player.isUsingItem(), 30);
			context.waitFor(client -> client.player.getMainHandItem().isEmpty(), 60);
			context.waitTicks(4);
			context.takeScreenshot("finished");
			context.runOnClient(client -> client.options.keyUse.setDown(false));
			context.waitFor(client -> !client.player.isUsingItem());
			world.getServer().runCommand("item replace entity @a weapon.mainhand with milk_bucket");
			context.waitFor(client -> client.player.getMainHandItem().is(Items.MILK_BUCKET));
			context.waitTicks(40);
			context.runOnClient(client -> client.options.keyUse.setDown(true));
			context.waitFor(client -> client.player.isUsingItem(), 30);
			context.waitTicks(7);
			context.runOnClient(client -> check(new ActionDetector().detect(client), Action.DRINK_MILK));
			context.takeScreenshot("drinking");
			context.runOnClient(client -> client.options.keyUse.setDown(false));
			context.waitTicks(4);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitForScreen(PauseScreen.class);
			context.clickScreenButton("comprehensible-input.mandarin");
			context.waitForScreen(LearningScreen.class);
			context.clickScreenButton("History");

			context.takeScreenshot("expanded-history");
			checkHistory(context, "吃完");
			context.clickScreenButton("Back");
			context.clickScreenButton("Customize");
			context.clickScreenButton("comprehensible-input.position");
			context.waitForScreen(CaptionPositionScreen.class);
			context.clickScreenButton("comprehensible-input.position.top_center");
			context.clickScreenButton("Done");
			context.waitForScreen(LearningScreen.class);
			context.clickScreenButton("Back");
			context.clickScreenButton("History");
			checkPosition(context, CaptionPosition.TOP_CENTER);
			context.runOnClient(client -> {
				var history = Screens.getWidgets(client.gui.screen()).stream().map(w -> w.getMessage().getString()).toList();
				if (history.stream().noneMatch(s -> s.contains("铁矿")) || history.stream().noneMatch(s -> s.contains("金苹果"))
						|| history.stream().noneMatch(s -> s.contains("奶"))) {
					throw new AssertionError(history);
				}
			});
			backToPause(context);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);
			world.getServer().runCommand("item replace entity @a weapon.mainhand with oak_log 3");
			context.waitFor(c -> c.player.getMainHandItem().is(Items.OAK_LOG));
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitForScreen(PauseScreen.class);
			context.clickScreenButton("comprehensible-input.mandarin");
			context.clickScreenButton("Items & World");
			context.clickScreenButton("comprehensible-input.quantity");
			context.waitTicks(10);
			context.takeScreenshot("log-count");
			lookupToHistory(context);
			checkHistory(context, "三块橡木原木");
			backToPause(context);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(c -> c.gui.screen() == null);
			world.getServer().runCommand("setblock " + pos + " bookshelf");
			world.getServer().runCommand("item replace entity @a weapon.mainhand with apple 3");
			context.waitFor(c -> c.level.getBlockState(log).is(Blocks.BOOKSHELF)
					&& c.player.getMainHandItem().is(Items.APPLE));
			context.getInput().lookAt(log);
			context.waitTicks(5);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitForScreen(PauseScreen.class);
			context.clickScreenButton("comprehensible-input.mandarin");
			context.clickScreenButton("Items & World");
			context.takeScreenshot("objects");
			context.clickScreenButton("comprehensible-input.quantity");
			context.waitTicks(10);
			context.takeScreenshot("apple-count");
			lookupToHistory(context);
			checkHistory(context, "三个苹果");
			backToPause(context);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(c -> c.gui.screen() == null);
			context.getInput().pressKey(InputConstants.KEY_TAB);
			context.waitFor(c -> mod.caption.visible() && mod.caption.current().chinese().equals("书架"), 30);
			context.runOnClient(c -> {
				var saved = mod.history.find(ActionLog.Filter.ALL, "书架").getFirst().card().sentence();
				if (saved.action() != Action.LOOK || !saved.chinese().equals("书架"))
					throw new AssertionError("Expected just the name from Tab: " + saved);
			});
			context.waitFor(c -> !mod.caption.visible(), 180);
			context.runOnClient(c -> {
				c.options.keyAttack.setDown(true);
				c.gameMode.startDestroyBlock(log, Direction.NORTH);
			});
			context.waitTicks(8);
			context.takeScreenshot("bookshelf");
			context.runOnClient(c -> {
				c.options.keyAttack.setDown(false);
				c.gameMode.dropItem(c.player, false);
			});
			context.waitTicks(6);
			context.takeScreenshot("drop");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitForScreen(PauseScreen.class);
			context.clickScreenButton("comprehensible-input.mandarin");
			context.waitForScreen(LearningScreen.class);
			context.clickScreenButton("History");
			checkHistory(context, "破坏");
			checkHistory(context, "我把东西扔出去了");
			backToPause(context);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(c -> c.gui.screen() == null);
			world.getServer().runCommand("item replace entity @a weapon.mainhand with chest");
			context.waitFor(c -> c.player.getMainHandItem().is(Items.CHEST));
			context.getInput().lookAt(log);
			context.waitTicks(4);
			context.runOnClient(c -> c.gameMode.useItemOn(c.player, net.minecraft.world.InteractionHand.MAIN_HAND,
					(net.minecraft.world.phys.BlockHitResult) c.hitResult));
			context.waitFor(c -> c.level.getBlockState(log.north()).is(Blocks.CHEST), 30);
			context.waitTicks(6);
			context.takeScreenshot("placed");
			var lid = log.north().above();
			String lidPosition = lid.getX() + " " + lid.getY() + " " + lid.getZ();
			world.getServer().runCommand("setblock " + lidPosition + " stone");
			context.waitFor(c -> c.level.getBlockState(lid).is(Blocks.STONE));
			long beforeBlocked = context.computeOnClient(c -> lastMatching(mod, "打开"));
			context.runOnClient(c -> c.gameMode.useItemOn(c.player, net.minecraft.world.InteractionHand.MAIN_HAND,
					(net.minecraft.world.phys.BlockHitResult) c.hitResult));
			context.waitTicks(8);
			checkAbsent(context, mod, "打开", beforeBlocked);
			world.getServer().runCommand("setblock " + lidPosition + " air");
			context.waitFor(c -> c.level.getBlockState(lid).isAir());
			context.getInput().lookAt(log);
			context.waitTicks(4);
			context.runOnClient(c -> c.gameMode.useItemOn(c.player, net.minecraft.world.InteractionHand.MAIN_HAND,
					(net.minecraft.world.phys.BlockHitResult) c.hitResult));
			context.waitForScreen(net.minecraft.client.gui.screens.inventory.ContainerScreen.class);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(c -> c.gui.screen() == null);
			context.waitTicks(6);
			context.takeScreenshot("opened");
			world.getServer().runCommand("execute at @p run summon item ~ ~ ~ {Item:{id:'minecraft:diamond',count:1}}");
			context.waitFor(c -> c.player.getInventory().countItem(Items.DIAMOND) > 0, 60);
			context.waitTicks(6);
			context.takeScreenshot("pickup");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitForScreen(PauseScreen.class);
			context.clickScreenButton("comprehensible-input.mandarin");
			context.waitForScreen(LearningScreen.class);
			context.clickScreenButton("History");
			checkHistory(context, "我放");
			checkHistory(context, "打开了");
			checkHistory(context, "一颗钻石");
			backToPause(context);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(c -> c.gui.screen() == null);
			world.getServer().runCommand("item replace entity @a inventory.0 with oak_log");
			context.waitFor(c -> c.player.inventoryMenu.getSlot(9).getItem().is(Items.OAK_LOG));
			context.getInput().pressKey(InputConstants.KEY_E);
			context.waitForScreen(net.minecraft.client.gui.screens.inventory.InventoryScreen.class);
			// Move the log into the crafting grid, then take the result into the empty inventory slot.
			clickSlot(context, 9);
			clickSlot(context, 1);
			context.waitFor(c -> c.player.inventoryMenu.getSlot(0).getItem().is(Items.OAK_PLANKS));
			clickSlot(context, 0);
			clickSlot(context, 9);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(c -> c.gui.screen() == null);
			context.waitTicks(6);
			context.takeScreenshot("craft");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitForScreen(PauseScreen.class);
			context.clickScreenButton("comprehensible-input.mandarin");
			context.waitForScreen(LearningScreen.class);
			context.clickScreenButton("History");
			checkHistory(context, "橡木木板");
			context.takeScreenshot("history-with-environment");
			context.clickScreenButton("Back");
			context.clickScreenButton("Customize");
			context.clickScreenButton("comprehensible-input.autoOn");
			context.clickScreenButton("comprehensible-input.autoOff");
			context.clickScreenButton("Back");
			context.clickScreenButton("Back");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(c -> c.gui.screen() == null);
			world.getServer().runCommand("time pause");
			world.getServer().runCommand("time set 8000");
			world.getServer().runCommand("weather clear");
			context.waitFor(c -> EnvironmentNarrator.read(c).minute() == 840, 80);
			context.waitTicks(70);
			for (String name : new String[]{"daypart", "weather", "health", "food"}) {
				context.getInput().pressKey(InputConstants.KEY_J);
				context.waitTicks(6);
				context.runOnClient(c -> {
					if (c.gui.screen() != null || c.isPaused()) throw new AssertionError("Shortcut paused gameplay");
					var answer = mod.currentOrLatest().sentence();
					if (name.equals("daypart") && (answer.action() != Action.TIME_AFTERNOON
							|| !answer.chinese().endsWith("现在是下午。") || answer.english().contains(":")))
						throw new AssertionError("Expected the afternoon, without hours and minutes: " + answer);
				});
				context.takeScreenshot("quick-" + name);
			}
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitForScreen(PauseScreen.class);
			context.clickScreenButton("comprehensible-input.mandarin");
			context.waitForScreen(LearningScreen.class);
			context.clickScreenButton("History");
			for (String zh : new String[]{"现在是下午。", "没下雨", "生命值", "饥饿值"}) checkHistory(context, zh);
			context.clickScreenButton("Back");
			context.clickScreenButton("Items & World");
			context.takeScreenshot("environment");
			for (String key : new String[]{"daypart", "weather", "health", "food"}) {
				context.clickScreenButton("comprehensible-input." + key);
				context.waitTicks(3);
				if (key.equals("daypart")) context.takeScreenshot("game-daypart");
				context.clickScreenButton("Back");
			}
			context.clickScreenButton("Back");
			context.clickScreenButton("History");
			for (String zh : new String[]{"下午", "没下雨", "生命值", "饥饿值"}) checkHistory(context, zh);
			backToPause(context);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(c -> c.gui.screen() == null);
			// Let the previous speech and ten-second environment cooldown expire.
			context.waitTicks(220);
			world.getServer().runCommand("weather rain");
			context.waitFor(c -> EnvironmentNarrator.read(c).weather() == Action.WEATHER_RAIN, 180);
			context.waitTicks(45);
			context.takeScreenshot("rain");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitForScreen(PauseScreen.class);
			context.clickScreenButton("comprehensible-input.mandarin");
			context.waitForScreen(LearningScreen.class);
			context.clickScreenButton("History");
			checkHistory(context, "在下雨。");
			backToPause(context);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(c -> c.gui.screen() == null);
			// Isolate base health from the earlier golden apple's absorption hearts.
			world.getServer().runCommand("effect clear @p");
			context.waitFor(c -> c.player.getAbsorptionAmount() == 0, 40);
			world.getServer().runCommand("damage @p 17 minecraft:generic");
			context.waitFor(c -> EnvironmentNarrator.read(c).health() == Action.HEALTH_LOW, 50);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitForScreen(PauseScreen.class);
			context.clickScreenButton("comprehensible-input.mandarin");
			context.clickScreenButton("Items & World");
			context.takeScreenshot("low-health-menu");
			context.clickScreenButton("comprehensible-input.health");
			context.waitTicks(4);
			context.takeScreenshot("low-health");
			context.clickScreenButton("Back");
			context.clickScreenButton("Back");
			context.clickScreenButton("History");
			checkHistory(context, "生命值很低");
			backToPause(context);
			context.waitForScreen(PauseScreen.class);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(c -> c.gui.screen() == null && !c.isPaused());
			String expectedSound = context.computeOnClient(c -> {
				heard.clear();
				c.getSoundManager().addListener(listener);
				var original = mod.selectedVoice;
				var narrator = Voice.FALLBACK.getFirst();
				if (Voice.PORTABLE || narrator.bundledSuffix() != null) mod.selectedVoice = narrator;
				// A pending disk read or synthesis must never speak over the next answer.
				mod.requestReading(mod.remember(new Event(Action.HAVE, "item/minecraft:coal", 17)));
				var latest = mod.remember(Action.TIME_AFTERNOON);
				mod.requestReading(latest);
				mod.selectedVoice = original;
				// Personal packs keep the original IDs for normal-speed core sentences.
				var line = latest.sentence();
				String path = Voice.PORTABLE ? PackagedSpeech.recording(narrator.name(), line.chinese())
						: narrator.bundledSuffix() != null ? line.id() : "system_voice";
				return "comprehensible-input:" + path;
			});
			context.waitTicks(45);
			context.runOnClient(c -> {
				c.getSoundManager().removeListener(listener);
				if (heard.size() != 1 || !expectedSound.equals(heard.getFirst()))
					throw new AssertionError("Expected only " + expectedSound + " after switching cards, got " + heard);
				System.out.println("Latest Mandarin reading " + heard);
				mod.selectLevel(previousLevel);
			});
		}
	}

	private void backToPause(ClientGameTestContext context) {
		context.clickScreenButton("Back");
		context.waitForScreen(LearningScreen.class);
		context.clickScreenButton("Back");
		context.waitForScreen(PauseScreen.class);
	}

	private void lookupToHistory(ClientGameTestContext context) {
		context.clickScreenButton("Back");
		context.clickScreenButton("Back");
		context.waitForScreen(LearningScreen.class);
		context.clickScreenButton("History");
		context.waitForScreen(MandarinScreen.class);
	}

	private void clickPack(ClientGameTestContext context, ComprehensibleInputClient mod, String key) {
		context.runOnClient(c -> {
			var label = Component.translatable("comprehensible-input." + key, mod.offline.ready(), mod.offline.total());
			var button = Screens.getWidgets(c.gui.screen()).stream().filter(w -> w.getMessage().equals(label))
					.map(Button.class::cast).findFirst().orElseThrow(() -> new AssertionError(label.getString()));
			if (!button.active) throw new AssertionError("Disabled preparation button");
			button.onPress(null);
		});
	}

	// History spans worlds. Check every new entry, including Quiet, without
	// rejecting a valid completion in a previous test that is still on page one.
	private static long lastMatching(ComprehensibleInputClient mod, String text) {
		return mod.history.find(ActionLog.Filter.ALL, text).stream().mapToLong(ActionLog.Entry::id).max().orElse(0);
	}

	private void checkAbsent(ClientGameTestContext context, ComprehensibleInputClient mod, String forbidden, long before) {
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitForScreen(PauseScreen.class);
		context.clickScreenButton("comprehensible-input.mandarin");
		context.waitForScreen(LearningScreen.class);
		context.clickScreenButton("History");
		context.runOnClient(c -> {
			if (!(c.gui.screen() instanceof MandarinScreen) || lastMatching(mod, forbidden) > before)
				throw new AssertionError(mod.history.find(ActionLog.Filter.ALL, forbidden));
		});
		backToPause(context);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(c -> c.gui.screen() == null);
	}

	static void clickSlot(ClientGameTestContext context, int slot) {
		context.runOnClient(c -> c.gameMode.handleContainerInput(c.player.inventoryMenu.containerId, slot, 0,
				net.minecraft.world.inventory.ContainerInput.PICKUP, c.player));
		context.waitTicks(3);
	}

	private void checkHistory(ClientGameTestContext context, String expected) {
		context.runOnClient(c -> {
			var rows = Screens.getWidgets(c.gui.screen()).stream().map(w -> w.getMessage().getString()).toList();
			if (rows.stream().noneMatch(row -> row.contains(expected))) throw new AssertionError(rows);
		});
	}

	private void checkPosition(ClientGameTestContext context, CaptionPosition expected) {
		context.runOnClient(client -> {
			if (CaptionPosition.load() != expected) throw new AssertionError("Expected saved position " + expected);
		});
	}

	private void check(Action actual, Action expected) {
		if (actual != expected) throw new AssertionError("Expected " + expected + ", got " + actual);
	}

	private void openPicker(ClientGameTestContext context) {
		context.clickScreenButton("comprehensible-input.voice");
		context.waitForScreen(VoiceScreen.class);
		context.waitFor(client -> client.isPaused() && Screens.getWidgets(client.gui.screen()).stream()
				.anyMatch(widget -> widget.getMessage().equals(Component.translatable("comprehensible-input.preview"))));
	}
}
