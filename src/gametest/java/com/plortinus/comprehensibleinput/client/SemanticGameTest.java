package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.ActionLog;
import com.plortinus.comprehensibleinput.LearningLevel;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.client.SurvivalSession.SITE;

/** Check the observation before audio selection or pacing can hide it. All input is in a disposable world. */
public final class SemanticGameTest implements FabricClientGameTest {
	private SurvivalSession game;

	@Override public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			try (var session = new SurvivalSession(context, world.getServer()::runCommand)) {
				game = session;
				int volume = context.computeOnClient(c -> game.mod.learning.voiceVolume());
				context.runOnClient(c -> game.mod.setVoiceVolume(0));
				try {
					equipment();
					bottles();
					cauldron();
					washing();
					plants();
					flowers();
					placementEvidence();
					instantBreaks();
					wheatAndSand();
					inventoryCounts();
					crafting();
					water();
				} finally {
					context.runOnClient(c -> game.mod.setVoiceVolume(volume));
				}
			}
		}
	}

	private List<ActionLog.Entry> recent() {
		return game.mod.history.find(ActionLog.Filter.ALL, "");
	}

	private long mark() {
		return game.context.computeOnClient(c -> recent().stream().findFirst().map(ActionLog.Entry::id).orElse(0L));
	}

	private void expect(long since, Action action, String text) {
		game.context.waitTicks(8);
		var matches = game.context.computeOnClient(c -> recent().stream()
				.filter(e -> e.id() > since && e.card().sentence().action() == action).toList());
		if (matches.size() != 1 || !matches.getFirst().card().sentence().chinese().equals(text))
			throw new AssertionError(action + " expected once: " + text + ", got " + matches);
		var entry = matches.getFirst();
		game.context.runOnClient(c -> {
			var again = game.mod.narration.describe(entry.observation(), LearningLevel.BEGINNER);
			var other = game.mod.narration.describe(entry.observation(), LearningLevel.INTERMEDIATE);
			if (!again.equals(entry.card().sentence()) || other.action() != action)
				throw new AssertionError("Inconsistent history " + entry);
			System.out.println("Semantic check " + action + " " + text + " " + entry.status() + " " + other.chinese());
		});
	}

	private void removeSet(String material, Item leggings, List<String> expected) {
		game.run("item replace entity @p armor.head with " + material + "_helmet");
		game.run("item replace entity @p armor.chest with " + material + "_chestplate");
		game.run("item replace entity @p armor.legs with " + material + "_leggings");
		game.context.waitFor(c -> c.player.inventoryMenu.getSlot(7).getItem().is(leggings));
		game.context.getInput().pressKey(InputConstants.KEY_E);
		game.context.waitForScreen(InventoryScreen.class);
		for (int i = 0; i < 3; i++) {
			long before = mark();
			game.click(5 + i, ContainerInput.QUICK_MOVE);
			expect(before, List.of(REMOVE_HELMET, REMOVE_CHESTPLATE, REMOVE_LEGGINGS).get(i), expected.get(i));
		}
		game.closeMenu();
	}

	private void equipment() {
		removeSet("leather", Items.LEATHER_LEGGINGS, List.of("我脱了帽子。", "我脱下了外套。", "我脱下了裤子。"));
		removeSet("iron", Items.IRON_LEGGINGS, List.of("我摘下了头盔。", "我脱下了胸甲。", "我脱下了护腿。"));
		game.run("item replace entity @p armor.head with turtle_helmet");
		game.run("item replace entity @p armor.chest with elytra");
		game.context.waitFor(c -> c.player.inventoryMenu.getSlot(6).getItem().is(Items.ELYTRA));
		game.context.getInput().pressKey(InputConstants.KEY_E);
		game.context.waitForScreen(InventoryScreen.class);
		long before = mark();
		game.click(5, ContainerInput.QUICK_MOVE);
		expect(before, REMOVE_HELMET, "我摘下了海龟壳。");
		long removed = game.count(REMOVE_CHESTPLATE);
		game.click(6, ContainerInput.QUICK_MOVE);
		game.context.waitFor(c -> c.player.inventoryMenu.getSlot(6).getItem().isEmpty());
		game.context.waitTicks(8);
		game.unchanged(REMOVE_CHESTPLATE, removed);
		game.closeMenu();
	}

	private void bottles() {
		game.held("splash_potion[potion_contents={potion:'minecraft:water'}]");
		long before = mark();
		game.use();
		expect(before, THROW_POTION, "我扔出了一瓶水。");
		game.held("splash_potion[potion_contents={potion:'minecraft:swiftness'}]");
		game.run("item replace entity @p weapon.offhand with lingering_potion[potion_contents={potion:'minecraft:water'}]");
		game.context.waitFor(c -> c.player.getOffhandItem().is(Items.LINGERING_POTION));
		before = mark();
		game.context.runOnClient(c -> c.gameMode.useItem(c.player, InteractionHand.OFF_HAND));
		expect(before, THROW_POTION, "我扔出了一瓶水。");
		before = mark();
		game.use();
		expect(before, THROW_POTION, "我扔了药水。");
		game.held("splash_potion[potion_contents={potion:'minecraft:water',custom_effects:[{id:'minecraft:speed',duration:40}]}]");
		game.context.waitFor(c -> c.player.getMainHandItem().is(Items.SPLASH_POTION)
				&& !c.player.getMainHandItem().get(DataComponents.POTION_CONTENTS).customEffects().isEmpty());
		before = mark();
		game.use();
		expect(before, THROW_POTION, "我扔了药水。");
		game.held("splash_potion[!potion_contents]");
		before = mark();
		game.use();
		expect(before, THROW_POTION, "我扔出了一个瓶子。");
	}

	private void cauldron() {
		game.site("cauldron");
		game.held("potion[potion_contents={potion:'minecraft:water'}]");
		long fills = game.count(FILL_CAULDRON);
		game.useBlock(Direction.UP);
		game.context.waitFor(c -> c.level.getBlockState(SITE).is(Blocks.WATER_CAULDRON));
		game.context.waitTicks(4);
		game.unchanged(FILL_CAULDRON, fills);
		for (String bucket : List.of("water_bucket", "powder_snow_bucket", "lava_bucket")) {
			game.held(bucket);
			long before = mark();
			game.useBlock(Direction.UP);
			expect(before, FILL_CAULDRON, "我把锅装满了。");
		}
		game.held("lava_bucket");
		fills = game.count(FILL_CAULDRON);
		game.useBlock(Direction.UP);
		game.context.waitTicks(8);
		game.unchanged(FILL_CAULDRON, fills);
	}

	private void washing() {
		game.site("water_cauldron[level=3]");
		game.held("leather_chestplate[dyed_color=16711680]");
		game.context.waitFor(c -> c.player.getMainHandItem().has(DataComponents.DYED_COLOR));
		long before = mark();
		game.useBlock(Direction.UP);
		expect(before, WASH_ARMOR, "我洗掉了染料。");
		game.context.waitFor(c -> !c.player.getMainHandItem().has(DataComponents.DYED_COLOR));
		long washed = game.count(WASH_ARMOR);
		game.useBlock(Direction.UP);
		game.context.waitTicks(8);
		game.unchanged(WASH_ARMOR, washed);
		game.held("white_banner[banner_patterns=[{pattern:'minecraft:stripe_center',color:'red'},"
				+ "{pattern:'minecraft:stripe_bottom',color:'blue'}]]");
		game.context.waitFor(c -> c.player.getMainHandItem().has(DataComponents.BANNER_PATTERNS)
				&& c.player.getMainHandItem().get(DataComponents.BANNER_PATTERNS).layers().size() == 2);
		before = mark();
		game.useBlock(Direction.UP);
		expect(before, WASH_BANNER, "我洗掉了一层图案。");
		game.context.waitFor(c -> c.player.getMainHandItem().get(DataComponents.BANNER_PATTERNS).layers().size() == 1);
	}

	private void place(String held, String support, String text) {
		game.run("setblock 0 171 3 air");
		game.site(support);
		game.held(held);
		long before = mark();
		game.useBlock(Direction.UP);
		expect(before, PLACE, text);
	}

	private void plants() {
		game.run("setblock 0 168 3 stone"); // Keep the sand from falling below the test platform.
		game.run("setblock 1 169 3 water");
		game.run("setblock 0 169 3 sand");
		game.run("fill 1 170 2 2 170 4 stone");
		game.run("setblock 0 170 3 dirt");
		game.run("setblock 1 170 3 water");
		place("sugar_cane", "sand", "我种了甘蔗。");
		game.run("fill 1 170 2 2 170 4 air");
		place("sugar_cane", "sugar_cane", "我加了一节甘蔗。");
		place("cactus", "sand", "我种了仙人掌。");
		place("cactus", "cactus", "我加了一节仙人掌。");
		place("cactus_flower", "cactus", "我放了一朵花。");
		place("cactus_flower", "stone", "我放了一朵花。");
		place("bamboo", "dirt", "我种了竹子。");
		place("bamboo", "bamboo", "我放了一节竹子。");
		game.held("cactus");
		game.site("stone");
		game.run("setblock 0 171 3 air");
		game.context.waitFor(c -> c.level.getBlockState(SITE.above()).isAir());
		long places = game.count(PLACE);
		game.useBlock(Direction.UP);
		game.context.waitTicks(8);
		game.unchanged(PLACE, places);
	}

	private void flowers() {
		place("wildflowers", "grass_block", "我种了些小花。");
		place("pink_petals", "grass_block", "我种了些小花。");
		game.run("setblock 0 171 3 air");
		game.site("flower_pot");
		game.held("stick");
		game.run("item replace entity @p weapon.offhand with poppy");
		game.context.waitFor(c -> c.player.getOffhandItem().is(Items.POPPY));
		long before = mark();
		game.useBlock(Direction.UP, InteractionHand.OFF_HAND);
		expect(before, POT_FLOWER, "我把花放进花盆里了。");
		game.context.waitFor(c -> c.level.getBlockState(SITE).is(Blocks.POTTED_POPPY));
		game.held("cactus");
		long planted = game.count(POT_FLOWER);
		game.useBlock(Direction.UP);
		game.context.waitTicks(6);
		game.unchanged(POT_FLOWER, planted);
		game.held("air");
		before = mark();
		game.useBlock(Direction.UP);
		expect(before, UNPOT_FLOWER, "我把花拿出来了。");
		game.held("cactus");
		before = mark();
		game.useBlock(Direction.UP);
		expect(before, POT_FLOWER, "花盆里有东西了。");
		game.held("air");
		long extracted = game.count(UNPOT_FLOWER);
		game.useBlock(Direction.UP);
		game.context.waitTicks(6);
		game.unchanged(UNPOT_FLOWER, extracted);
	}

	private void placementEvidence() {
		game.run("gamerule minecraft:random_tick_speed 0");
		place("torchflower_seeds", "farmland[moisture=7]", "我种了火把花。");
		place("pitcher_pod", "farmland[moisture=7]", "我种了瓶子草。");
		place("powder_snow_bucket", "stone", "我倒出了细雪。");
		place("lantern", "stone", "我放下了灯笼。");
		place("soul_lantern", "stone", "我放下了灵魂灯笼。");

		// Remove the lower support so a floor lantern cannot satisfy a hanging test.
		game.run("setblock 0 171 3 air");
		game.run("setblock 0 168 3 air");
		game.site("stone");
		for (var row : List.of(List.of("lantern", "我挂上了灯笼。"), List.of("soul_lantern", "我挂上了灵魂灯笼。"),
				List.of("glow_berries", "我种了发光浆果。"))) {
			game.run("setblock 0 169 3 air");
			game.held(row.getFirst());
			long before = mark();
			game.useBlock(Direction.DOWN);
			expect(before, PLACE, row.getLast());
		}
		game.run("setblock 0 169 3 stone");
		game.site("jungle_log");
		game.held("cocoa_beans");
		long before = mark();
		game.useBlock(Direction.NORTH);
		expect(before, PLACE, "我种了可可。");
		game.run("setblock 0 170 2 air");

		// A valid planting item aimed at the wrong surface must remain silent.
		game.site("stone");
		game.held("pitcher_pod");
		long count = game.count(PLACE);
		game.useBlock(Direction.UP);
		game.context.waitTicks(8);
		game.unchanged(PLACE, count);

		// The selected hotbar slot is a decoy. Only the hand used for placement identifies the dust.
		game.held("stick");
		game.run("item replace entity @p weapon.offhand with redstone");
		game.context.waitFor(c -> c.player.getOffhandItem().is(Items.REDSTONE));
		before = mark();
		game.useBlock(Direction.UP, InteractionHand.OFF_HAND);
		expect(before, PLACE, "我铺了红石粉。");
		game.run("setblock 0 171 3 air");
	}

	private void instantBreaks() {
		game.held("air");
		game.run("gamerule minecraft:random_tick_speed 0");
		game.run("setblock 0 169 3 dirt");
		instant("flower_pot", FINISH_REMOVE, "我敲掉了花盆。");
		for (String id : List.of("oak_sapling", "birch_sapling", "spruce_sapling", "dandelion", "poppy",
				"sugar_cane", "wheat", "carrots", "potatoes", "beetroots")) {
			boolean crop = List.of("wheat", "carrots", "potatoes", "beetroots").contains(id);
			game.run("setblock 0 169 3 " + (crop ? "farmland[moisture=7]" : "dirt"));
			instant(id, id.endsWith("sapling") || crop || id.equals("sugar_cane") ? null : PICK_FLOWER);
			if (crop) instant(id + "[age=" + (id.equals("beetroots") ? 3 : 7) + "]", HARVEST);
		}
		game.run("setblock 0 169 3 dirt");
		instant("lily_of_the_valley", PICK_FLOWER, "我摘了花。");
		// Earlier crop drops can reach the player after the level reset and occupy
		// the next reading slot. Isolate the explicit pickup in this test world.
		game.run("execute at @p run kill @e[type=minecraft:item,distance=..8]");
		game.context.waitTicks(6);
		game.context.runOnClient(c -> game.mod.selectLevel(LearningLevel.INTERMEDIATE));
		instant("lily_of_the_valley", PICK_FLOWER, "我摘下了铃兰。");
		// A pickup during the reading belongs in History without displacing the flower.
		game.context.runOnClient(c -> {
			if (!game.mod.caption.visible() || game.mod.caption.current().action() != PICK_FLOWER)
				throw new AssertionError("Missing flower caption before pickup: " + recent().getFirst());
		});
		long picked = mark();
		game.run("execute at @p run summon item ~ ~ ~ {Item:{id:'minecraft:lily_of_the_valley',count:1}}");
		game.context.waitFor(c -> recent().stream().anyMatch(e -> e.id() > picked && e.card().sentence().action() == PICKUP), 30);
		game.context.runOnClient(c -> {
			var pickup = recent().stream().filter(e -> e.id() > picked && e.card().sentence().action() == PICKUP)
					.findFirst().orElseThrow();
			if (pickup.status() != ActionLog.Status.QUIET || !"我把铃兰捡起来了。".equals(pickup.card().sentence().chinese())
					|| !game.mod.caption.visible() || game.mod.caption.current().action() != PICK_FLOWER
					|| game.mod.currentOrLatest().sentence().action() != PICK_FLOWER)
				throw new AssertionError("Unexpected pickup after picking a flower: " + pickup);
		});
		instant("dandelion", PICK_FLOWER, "我摘下了蒲公英。");
		instant("flower_pot", FINISH_REMOVE, "我把花盆敲掉了。");
		instant("short_grass", null);
		game.run("setblock 0 169 3 farmland[moisture=7]");
		instant("wheat[age=7]", null);
		game.context.runOnClient(c -> game.mod.selectLevel(LearningLevel.ORIGINAL));
		game.run("setblock 0 169 3 dirt");
		instant("poppy", null);
		game.context.runOnClient(c -> game.mod.selectLevel(LearningLevel.BEGINNER));
	}

	private void instant(String state, Action result) {
		instant(state, result, result == PICK_FLOWER ? "我摘了一朵花。" : null);
	}

	private void instant(String state, Action result, String expected) {
		game.site(state);
		long before = mark();
		try {
			game.context.runOnClient(c -> {
				c.options.keyAttack.setDown(true);
				var block = c.level.getBlockState(SITE);
				if (block.isAir() || block.getDestroyProgress(c.player, c.level, SITE) < 1
						|| !c.gameMode.startDestroyBlock(SITE, Direction.NORTH) || c.gameMode.isDestroying()
						|| ActionDetector.destroyTarget(c) != null)
					throw new AssertionError("Expected an instant break of " + state + " but saw " + block);
			});
		} finally {
			game.context.runOnClient(c -> c.options.keyAttack.setDown(false));
		}
		game.context.waitFor(c -> c.level.getBlockState(SITE).isAir());
		game.context.waitTicks(8);
		var observed = game.context.computeOnClient(c -> recent().stream().filter(e -> e.id() > before)
				.map(e -> e.card().sentence()).filter(s -> s.action() == HARVEST || s.action() == PICK_FLOWER || s.action() == CLEAR_GRASS
						|| s.action().breakingBlock() || s.action() == FINISH_REMOVE).toList());
		if (result == null ? !observed.isEmpty() : observed.size() != 1 || observed.getFirst().action() != result)
			throw new AssertionError(state + ": " + observed);
		var line = observed.isEmpty() ? "" : observed.getFirst().chinese();
		if (expected != null && !expected.equals(line)) throw new AssertionError(state + ": " + line);
		if (result == HARVEST && !line.equals(switch (state.split("\\[")[0]) {
			case "wheat" -> "我收了小麦。";
			case "carrots" -> "我收获了胡萝卜。";
			case "potatoes" -> "我收获了土豆。";
			case "beetroots" -> "我收获了甜菜。";
			default -> throw new AssertionError(state);
		})) throw new AssertionError(line);
		System.out.println("Instant plant " + state + " " + (result == null ? "[]" : "[" + result + "] " + line));
	}

	private void wheatAndSand() {
		game.run("setblock 0 169 3 stone");
		place("wheat_seeds", "farmland[moisture=7]", "我种了小麦。");
		long before = mark();
		game.run("execute at @p run summon item ~ ~ ~ {Item:{id:'minecraft:wheat',count:1}}");
		game.context.waitFor(c -> recent().stream().anyMatch(e -> e.id() > before && e.card().sentence().action() == PICKUP));
		expect(before, PICKUP, "我拿到了小麦。");
		game.run("setblock 0 171 3 air");
		game.held("air");
		game.site("sand");
		long sand = mark();
		try {
			game.context.runOnClient(c -> {
				c.options.keyAttack.setDown(true);
				c.gameMode.startDestroyBlock(SITE, Direction.NORTH);
			});
			game.context.waitFor(c -> recent().stream().anyMatch(e -> e.id() > sand && e.card().sentence().action() == DIG_SAND), 30);
		} finally {
			game.context.runOnClient(c -> c.options.keyAttack.setDown(false));
		}
		expect(sand, DIG_SAND, "我在挖沙子。");
	}

	private void inventoryCounts() {
		game.run("clear @p");
		game.held("wheat");
		game.run("item replace entity @p inventory.0 with wheat");
		game.context.waitFor(c -> c.player.getInventory().getItem(9).is(Items.WHEAT));
		game.context.runOnClient(c -> {
			var event = ObjectEvents.inventory(c.player.getInventory(), c.player.getMainHandItem());
			if (event.count() != 2 || !"小麦 × 2".equals(game.mod.vocabulary.render(event, 0).detail()))
				throw new AssertionError("Incorrect wheat count " + event);
			System.out.println("Inventory check 小麦 × 2");
		});
		game.context.waitTicks(115); // Let the new recipe and advancement notifications leave the lookup page clear.
		game.context.getInput().pressKey(InputConstants.KEY_K);
		game.context.waitForScreen(LearningScreen.class);
		game.context.clickScreenButton("comprehensible-input.lookup");
		game.context.waitForScreen(MandarinScreen.class);
		game.context.runOnClient(c -> {
			var values = Screens.getWidgets(c.gui.screen()).stream().map(w -> w.getMessage().getString()).toList();
			if (values.stream().noneMatch(s -> s.startsWith("2 × 小麦"))) throw new AssertionError(values);
			System.out.println("Inventory display 2 × 小麦");
		});
		game.context.takeScreenshot("semantic-quantity");
		game.context.clickScreenButton("Back");
		game.context.waitForScreen(LearningScreen.class);
		game.context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		game.context.waitFor(c -> c.gui.screen() == null);
		game.run("item replace entity @p weapon.mainhand with apple 64");
		game.run("item replace entity @p inventory.0 with apple 36");
		game.context.waitFor(c -> c.player.getInventory().getItem(9).is(Items.APPLE));
		game.context.runOnClient(c -> {
			var event = ObjectEvents.inventory(c.player.getInventory(), c.player.getMainHandItem());
			if (event.count() != 100 || !"我有一百个苹果。".equals(game.mod.vocabulary.render(event, 0).chinese()))
				throw new AssertionError("Incorrect apple count " + event);
			System.out.println("Inventory check 我有一百个苹果。");
		});
	}

	private void crafting() {
		game.run("clear @p");
		var ingredients = List.of("hay_block", "bamboo", "bamboo", "oak_planks", "oak_planks", "iron_block");
		for (int i = 0; i < ingredients.size(); i++)
			game.run("item replace entity @p inventory." + i + " with " + ingredients.get(i));
		game.context.waitFor(c -> c.player.inventoryMenu.getSlot(14).getItem().is(Items.IRON_BLOCK));
		game.context.getInput().pressKey(InputConstants.KEY_E);
		game.context.waitForScreen(InventoryScreen.class);
		long crafts = game.count(CRAFT);
		intoGrid(9, 1);
		game.context.waitTicks(100);
		game.unchanged(CRAFT, crafts); // The preview has been visible for five seconds. Nothing was taken.
		take(Items.WHEAT, 9, ContainerInput.PICKUP, "我取出了小麦。");
		game.click(9, ContainerInput.PICKUP);
		intoGrid(10, 1);
		intoGrid(11, 3);
		take(Items.STICK, 1, ContainerInput.QUICK_MOVE, "我做了一根木棍。");
		intoGrid(12, 1);
		intoGrid(13, 3);
		take(Items.STICK, 4, ContainerInput.QUICK_MOVE, "我做了几根木棍。");
		intoGrid(14, 1);
		take(Items.IRON_INGOT, 9, ContainerInput.QUICK_MOVE, "我取出了铁锭。");
		game.closeMenu();
		repairWithoutCrafting(ContainerInput.PICKUP);
		repairWithoutCrafting(ContainerInput.QUICK_MOVE);
	}

	private void repairWithoutCrafting(ContainerInput method) {
		game.run("clear @p");
		for (int i = 0; i < 2; i++)
			game.run("item replace entity @p inventory." + i + " with wooden_pickaxe[damage=45]");
		game.context.waitFor(c -> c.player.inventoryMenu.getSlot(10).getItem().is(Items.WOODEN_PICKAXE));
		game.context.getInput().pressKey(InputConstants.KEY_E);
		game.context.waitForScreen(InventoryScreen.class);
		intoGrid(9, 1);
		intoGrid(10, 2);
		game.context.waitFor(c -> {
			var preview = c.player.inventoryMenu.getSlot(0).getItem();
			return preview.is(Items.WOODEN_PICKAXE) && preview.getDamageValue() < 45;
		});
		long before = game.count(CRAFT);
		game.click(0, method);
		game.context.waitFor(c -> c.player.inventoryMenu.getSlot(0).getItem().isEmpty()
				&& c.player.inventoryMenu.getSlot(1).getItem().isEmpty()
				&& c.player.inventoryMenu.getSlot(2).getItem().isEmpty());
		if (method == ContainerInput.PICKUP) game.click(9, method);
		game.closeMenu();
		game.context.waitTicks(10);
		game.unchanged(CRAFT, before);
		System.out.println("Verified no new-item caption on repair " + method);
	}

	private void water() {
		game.run("fill -3 155 -3 3 169 19 stone");
		game.run("fill -2 156 -2 2 169 15 water");
		game.run("fill -2 170 -2 2 172 19 air");
		game.run("tp @p 0.5 166 0.5 0 0");
		game.context.waitFor(c -> c.player.isUnderWater());
		long dives = game.count(DIVE);
		game.context.waitTicks(16);
		game.unchanged(DIVE, dives);
		long since = mark();
		try {
			// A controlled vertical descent has no horizontal swimming input.
			game.context.runOnClient(c -> c.options.keyShift.setDown(true));
			game.context.waitFor(c -> recent().stream().anyMatch(e -> e.id() > since && e.card().sentence().action() == DIVE), 40);
			game.context.runOnClient(c -> {
				c.options.keyShift.setDown(false);
				c.options.keyJump.setDown(true);
			});
			expect(since, DIVE, "我在潜水。");
			game.context.waitFor(c -> !c.player.isUnderWater(), 100);
			game.context.runOnClient(c -> c.options.keyUp.setDown(true));
			game.context.waitFor(c -> c.player.getZ() > 16 && !c.player.isInWater() && c.player.onGround(), 185);
		} finally {
			game.context.runOnClient(c -> {
				c.options.keyJump.setDown(false);
				c.options.keyShift.setDown(false);
				c.options.keyUp.setDown(false);
			});
		}
		expect(since, SURFACE, "我浮上来了。");
		expect(since, SWIM, "我在游泳。");
		expect(since, LEAVE_WATER, "我从水里出来了。");
	}

	private void intoGrid(int from, int to) {
		game.click(from, ContainerInput.PICKUP);
		game.click(to, ContainerInput.PICKUP);
	}

	private void take(Item item, int count, ContainerInput method, String text) {
		game.context.waitFor(c -> {
			var preview = c.player.inventoryMenu.getSlot(0).getItem();
			return preview.is(item) && preview.getCount() == count;
		});
		long before = mark();
		game.click(0, method);
		expect(before, CRAFT, text);
		game.context.runOnClient(c -> {
			if (!(c.gui.screen() instanceof InventoryScreen)) throw new AssertionError("Craft delayed until menu closed");
			var entry = recent().stream().filter(e -> e.id() > before && e.card().sentence().action() == CRAFT)
					.findFirst().orElseThrow();
			if (entry.observation().source().count() != count) throw new AssertionError(entry);
		});
	}
}
