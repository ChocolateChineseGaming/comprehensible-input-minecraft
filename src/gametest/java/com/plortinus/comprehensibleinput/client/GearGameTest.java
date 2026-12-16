package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.LearningLevel;
import com.plortinus.comprehensibleinput.NarrationPace;
import java.util.ArrayList;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public final class GearGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			var mod = FabricLoader.getInstance().getEntrypoints("client", ClientModInitializer.class).stream()
					.filter(ComprehensibleInputClient.class::isInstance)
					.map(ComprehensibleInputClient.class::cast).findFirst().orElseThrow();
			world.getServer().runCommand("gamemode survival @a");
			context.waitTicks(10);
			var previousLevel = context.computeOnClient(c -> mod.learning.level());
			var previousPace = context.computeOnClient(c -> mod.learning.pace());
			context.runOnClient(c -> mod.selectPace(NarrationPace.PRACTICE));
			context.runOnClient(c -> mod.selectLevel(LearningLevel.ORIGINAL));
			var log = context.computeOnClient(c -> c.player.blockPosition().south(2).above());
			String pos = log.getX() + " " + log.getY() + " " + log.getZ();
			world.getServer().runCommand("item replace entity @p armor.head with iron_helmet");
			expectReading(context, mod, Action.WEAR_HEAD);
			world.getServer().runCommand("item replace entity @p armor.feet with iron_boots");
			expectReading(context, mod, Action.WEAR_ARMOR);
			context.getInput().lookAt(log);
			world.getServer().runCommand("item replace entity @p weapon.mainhand with shield");
			context.waitFor(c -> c.player.getMainHandItem().is(Items.SHIELD));
			context.waitTicks(6);
			context.runOnClient(c -> {
				if (GearDetector.active(c) != null) throw new AssertionError("Idle shield");
				c.options.keyUse.setDown(true);
			});
			context.waitTicks(12);
			context.runOnClient(c -> {
				if (!c.player.isBlocking()) throw new AssertionError("Shield did not enter the blocking state");
			});
			expectReading(context, mod, Action.GUARD);
			context.takeScreenshot("shield-raised");
			context.runOnClient(c -> {
				if (mod.recent.stream().anyMatch(card -> card.sentence().action() == Action.SHIELD_BLOCK))
					throw new AssertionError("Guarding alone claimed a block");
			});
			world.getServer().runCommand("execute as @p at @s run damage @s 1 minecraft:mob_attack at ^ ^ ^2");
			expectReading(context, mod, Action.SHIELD_BLOCK);
			context.runOnClient(c -> {
				if (mod.recent.stream().anyMatch(card -> card.sentence().action() == Action.HURT))
					throw new AssertionError("A fully blocked hit should not claim an injury");
			});
			context.takeScreenshot("shield-blocked");
			context.runOnClient(c -> c.options.keyUse.setDown(false));
			context.waitFor(c -> !c.player.isUsingItem());
			world.getServer().runCommand("item replace entity @p weapon.mainhand with iron_sword");
			world.getServer().runCommand("execute at @p run summon cow ~ ~ ~2 {NoAI:1b,Invulnerable:1b}");
			context.waitFor(c -> c.player.getMainHandItem().is(Items.IRON_SWORD)
					&& !c.level.getEntitiesOfClass(Cow.class, c.player.getBoundingBox().inflate(3)).isEmpty());
			context.runOnClient(c -> {
				var cow = c.level.getEntitiesOfClass(Cow.class, c.player.getBoundingBox().inflate(3)).getFirst();
				c.gameMode.attack(c.player, cow);
			});
			expectReading(context, mod, Action.ATTACK);
			context.runOnClient(c -> {
				String text = mod.recent.getFirst().sentence().chinese();
				if (!text.contains("牛") || (mod.canSynthesize(mod.selectedVoice) && !text.contains("铁剑")))
					throw new AssertionError(text);
			});
			context.takeScreenshot("sword-attack");
			if (context.computeOnClient(c -> mod.canSynthesize(mod.selectedVoice)
					|| com.plortinus.comprehensibleinput.PackagedSpeech.recording(mod.selectedVoice.name(),
							"我在砍这头牛。", LearningLevel.BEGINNER.speechRate) != null)) {
				world.getServer().runCommand("execute at @p run summon pig ~1 ~ ~2 {NoAI:1b,Invulnerable:1b}");
				context.waitFor(c -> !c.level.getEntitiesOfClass(Pig.class, c.player.getBoundingBox().inflate(3)).isEmpty());
				gradedAttack(context, mod, LearningLevel.BEGINNER, "我在砍这头牛。");
				gradedAttack(context, mod, LearningLevel.INTERMEDIATE, "我用剑砍这头牛。");
				world.getServer().runCommand("item replace entity @p weapon.mainhand with air");
				context.waitFor(c -> c.player.getMainHandItem().isEmpty());
				context.getInput().pressKey(InputConstants.KEY_K);
				context.waitForScreen(LearningScreen.class);
				context.clickScreenButton("comprehensible-input.recent");
				context.waitForScreen(MandarinScreen.class);
				context.clickScreenButton("我在砍这头牛。");
				context.clickScreenButton("comprehensible-input.compare");
				context.waitForScreen(ComparisonScreen.class);
				context.runOnClient(c -> {
					var saved = mod.recent.stream().filter(a -> a.sentence().chinese().equals("我在砍这头牛。")).findFirst().orElseThrow();
					String replay = mod.narration.describe(mod.observation(saved), LearningLevel.INTERMEDIATE).chinese();
					if (!c.player.getMainHandItem().isEmpty() || !replay.equals("我用剑砍这头牛。"))
						throw new AssertionError("Comparison used current hand " + replay);
				});
				context.takeScreenshot("compare-target");
				context.clickScreenButton("Back");
				context.waitForScreen(MandarinScreen.class);
				context.clickScreenButton("Back");
				context.clickScreenButton("Back");
				context.waitForScreen(LearningScreen.class);
				context.clickScreenButton("Done");
				context.waitFor(c -> c.gui.screen() == null && !c.isPaused());
				context.waitTicks(31);
				context.runOnClient(c -> c.gameMode.attack(c.player,
						c.level.getEntitiesOfClass(Pig.class, c.player.getBoundingBox().inflate(3)).getFirst()));
				context.waitFor(c -> mod.caption.current() != null
						&& mod.caption.current().chinese().equals("我攻击了这头猪。"), 30);
				context.takeScreenshot("attack-empty-hand");
				context.runOnClient(c -> mod.selectLevel(LearningLevel.ORIGINAL));
			}
			world.getServer().runCommand("item replace entity @p weapon.mainhand with iron_axe");
			world.getServer().runCommand("setblock " + pos + " oak_log");
			context.waitFor(c -> c.player.getMainHandItem().is(Items.IRON_AXE) && c.level.getBlockState(log).is(Blocks.OAK_LOG));
			context.runOnClient(c -> c.gameMode.useItemOn(c.player, net.minecraft.world.InteractionHand.MAIN_HAND,
					new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(log.getX()+0.5, log.getY()+0.5, log.getZ()), Direction.NORTH, log, false)));
			expectReading(context, mod, Action.STRIP_LOG);
			context.takeScreenshot("stripped-log");
			world.getServer().runCommand("item replace entity @p weapon.mainhand with bow");
			world.getServer().runCommand("item replace entity @p weapon.offhand with arrow");
			context.waitFor(c -> c.player.getMainHandItem().is(Items.BOW) && c.player.getOffhandItem().is(Items.ARROW));
			context.runOnClient(c -> c.options.keyUse.setDown(true));
			expectReading(context, mod, Action.DRAW_BOW);
			context.waitTicks(12);
			context.runOnClient(c -> c.options.keyUse.setDown(false));
			expectReading(context, mod, Action.SHOOT_BOW);
			world.getServer().runCommand("item replace entity @p weapon.mainhand with iron_hoe");
			world.getServer().runCommand("setblock " + pos + " dirt");
			context.waitFor(c -> c.player.getMainHandItem().is(Items.IRON_HOE) && c.level.getBlockState(log).is(Blocks.DIRT));
			context.runOnClient(c -> c.gameMode.useItemOn(c.player, net.minecraft.world.InteractionHand.MAIN_HAND,
					new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(log.getX()+0.5, log.getY()+0.5, log.getZ()), Direction.NORTH, log, false)));
			expectReading(context, mod, Action.TILL);
			world.getServer().runCommand("setblock " + pos + " air");
			world.getServer().runCommand("item replace entity @p weapon.mainhand with shears");
			world.getServer().runCommand("execute at @p run summon sheep ~ ~ ~1 {NoAI:1b}");
			context.waitFor(c -> c.player.getMainHandItem().is(Items.SHEARS)
					&& !c.level.getEntitiesOfClass(net.minecraft.world.entity.animal.sheep.Sheep.class, c.player.getBoundingBox().inflate(3)).isEmpty());
			context.runOnClient(c -> {
				var sheep = c.level.getEntitiesOfClass(net.minecraft.world.entity.animal.sheep.Sheep.class, c.player.getBoundingBox().inflate(3)).getFirst();
				c.gameMode.interact(c.player, sheep, new net.minecraft.world.phys.EntityHitResult(sheep), net.minecraft.world.InteractionHand.MAIN_HAND);
			});
			expectReading(context, mod, Action.SHEAR_SHEEP);
			context.runOnClient(c -> {
				if (GearDetector.breaking(Blocks.STONE.defaultBlockState(), Items.IRON_PICKAXE.getDefaultInstance()).action() != Action.PICKAXE_MINING
						|| GearDetector.breaking(Blocks.SAND.defaultBlockState(), Items.IRON_SHOVEL.getDefaultInstance()).action() != Action.SHOVELING
						|| GearDetector.breaking(Blocks.OAK_LEAVES.defaultBlockState(), Items.SHEARS.getDefaultInstance()).action() != Action.CLIPPING
						|| GearDetector.breaking(Blocks.STONE.defaultBlockState(), Items.IRON_SHOVEL.getDefaultInstance()) != null)
					throw new AssertionError("Incorrect block and tool pairing");
				mod.selectLevel(previousLevel);
				mod.selectPace(previousPace);
			});
		}
	}

	private void gradedAttack(ClientGameTestContext context, ComprehensibleInputClient mod, LearningLevel level, String expected) {
		context.runOnClient(c -> mod.learning.restore(expected));
		String name = level == LearningLevel.BEGINNER ? "beginner" : "intermediate";
		int size = context.computeOnClient(c -> mod.recent.size());
		var heard = new ArrayList<String>();
		SoundEventListener listener = (sound, event, range, relative) -> {
			if (sound instanceof SpeechSound) heard.add(sound.getIdentifier().toString());
		};
		context.getInput().pressKey(InputConstants.KEY_K);
		context.waitForScreen(LearningScreen.class);
		LearningGameTest.openLevels(context);
		context.clickScreenButton("comprehensible-input." + name);
		context.waitTicks(3);
		context.takeScreenshot("level-" + name);
		context.clickScreenButton("comprehensible-input.nextSample");
		context.takeScreenshot("example-" + name);
		context.runOnClient(c -> c.getSoundManager().addListener(listener));
		context.clickScreenButton("comprehensible-input.hearSample");
		context.waitFor(c -> heard.size() == 1, 120);
		context.clickScreenButton("comprehensible-input.nextSample");
		context.takeScreenshot("pickup-" + name);
		context.clickScreenButton("Back");
		context.clickScreenButton("Done");
		context.waitFor(c -> c.gui.screen() == null && !c.isPaused());
		context.runOnClient(c -> {
			if (mod.learning.level() != level || mod.recent.size() != size) throw new AssertionError("Example affected history");
			var cow = c.level.getEntitiesOfClass(Cow.class, c.player.getBoundingBox().inflate(3)).getFirst();
			c.gameMode.attack(c.player, cow);
		});
		context.waitFor(c -> mod.caption.current() != null && mod.caption.current().chinese().equals(expected), 40);
		int firstTick = context.computeOnClient(c -> c.player.tickCount);
		context.waitFor(c -> heard.size() == 2, 100);
		context.runOnClient(c -> {
			var card = mod.recent.getFirst();
			if (card.rate() != level.speechRate || !card.sentence().equals(mod.caption.current()))
				throw new AssertionError("Playback and caption diverged " + card);
			System.out.println("Verified " + name + " playback " + card.sentence().chinese());
		});
		context.takeScreenshot("attack-" + name);
		var line = context.computeOnClient(c -> mod.caption.current());
		// A second target using the same item reaches history without interrupting the first reading.
		context.runOnClient(c -> c.gameMode.attack(c.player,
				c.level.getEntitiesOfClass(Pig.class, c.player.getBoundingBox().inflate(3)).getFirst()));
		context.waitFor(c -> mod.recent.getFirst().sentence().chinese().contains("猪"), 25);
		context.waitFor(c -> c.player.tickCount - firstTick >= level.readingTicks - 5, level.readingTicks + 10);
		context.runOnClient(c -> {
			if (mod.caption.current() != line || !mod.caption.reading() || heard.size() != 2) throw new AssertionError("Interrupted reading");
			if (!mod.toggleUnderstood(line)) throw new AssertionError("Could not mark attack");
			c.gameMode.attack(c.player, c.level.getEntitiesOfClass(Cow.class, c.player.getBoundingBox().inflate(3)).getFirst());
		});
		context.waitTicks(12);
		context.runOnClient(c -> {
			c.getSoundManager().removeListener(listener);
			if (mod.caption.visible() || heard.size() != 2 || !mod.recent.getFirst().sentence().chinese().contains("猪"))
				throw new AssertionError("Understood attack replaced a new target");
			if (!mod.toggleUnderstood(line)) throw new AssertionError("Could not restore attack");
			System.out.println("Verified target switching, reading time and quiet marking " + name);
		});
	}

	private void expectReading(ClientGameTestContext context, ComprehensibleInputClient mod, Action action) {
		context.waitFor(c -> !mod.recent.isEmpty() && mod.recent.getFirst().sentence().action() == action, 50);
		context.runOnClient(c -> System.out.println("Gear reading " + mod.recent.getFirst().sentence().chinese()));
		context.waitTicks(4);
	}

}
