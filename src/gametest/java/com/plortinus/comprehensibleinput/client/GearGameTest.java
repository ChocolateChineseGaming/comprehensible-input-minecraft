package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Action;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.Direction;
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
			context.takeScreenshot("shield-blocked");
			context.runOnClient(c -> c.options.keyUse.setDown(false));
			context.waitFor(c -> !c.player.isUsingItem());
			world.getServer().runCommand("item replace entity @p weapon.mainhand with iron_sword");
			world.getServer().runCommand("execute at @p run summon cow ~ ~ ~2 {NoAI:1b}");
			context.waitFor(c -> c.player.getMainHandItem().is(Items.IRON_SWORD)
					&& !c.level.getEntitiesOfClass(net.minecraft.world.entity.animal.cow.Cow.class, c.player.getBoundingBox().inflate(3)).isEmpty());
			context.runOnClient(c -> {
				var cow = c.level.getEntitiesOfClass(net.minecraft.world.entity.animal.cow.Cow.class, c.player.getBoundingBox().inflate(3)).getFirst();
				c.gameMode.attack(c.player, cow);
			});
			expectReading(context, mod, Action.STRIKE);
			context.takeScreenshot("sword-attack");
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
			});
		}
	}

	private void expectReading(ClientGameTestContext context, ComprehensibleInputClient mod, Action action) {
		context.waitFor(c -> !mod.recent.isEmpty() && mod.recent.getFirst().sentence().action() == action, 50);
		context.runOnClient(c -> System.out.println("Gear reading " + mod.recent.getFirst().sentence().chinese()));
		context.waitTicks(4);
	}

}
