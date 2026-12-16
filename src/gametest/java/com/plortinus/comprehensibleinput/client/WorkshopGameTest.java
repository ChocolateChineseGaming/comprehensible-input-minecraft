package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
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
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static com.plortinus.comprehensibleinput.Action.*;

/** Real crafting grid ingredients, tool target and worn slots in an isolated integrated world. */
public final class WorkshopGameTest implements FabricClientGameTest {
	private static void click(ClientGameTestContext context, int slot) {
		context.runOnClient(c -> c.gameMode.handleContainerInput(c.player.containerMenu.containerId,
				slot, 0, ContainerInput.PICKUP, c.player));
		context.waitTicks(2);
	}

	private void expect(ClientGameTestContext context, ComprehensibleInputClient mod, List<String> heard,
			Action action, String text) {
		context.waitFor(c -> mod.caption.current() != null && mod.caption.current().action() == action, 100);
		context.runOnClient(c -> {
			var card = mod.currentOrLatest();
			if (!card.sentence().chinese().equals(text)) throw new AssertionError(card);
			if (Voice.PORTABLE) {
				var id = PackagedSpeech.recording(PackagedSpeech.PUBLIC_NARRATOR, text, mod.learning.level().speechRate);
				if (id == null || !id.equals(card.suffix()) || !heard.contains(id)) throw new AssertionError(text + heard);
			}
			System.out.println("Verified workshop " + action + " " + text);
		});
		context.takeScreenshot("workshop-" + action.key());
	}

	private void start(ClientGameTestContext context, BlockPos target) {
		context.getInput().lookAt(target);
		context.waitTicks(4);
		context.runOnClient(c -> {
			c.options.keyAttack.setDown(true);
			c.gameMode.startDestroyBlock(target, Direction.NORTH);
		});
	}

	@Override public void runTest(ClientGameTestContext context) {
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
			context.waitFor(c -> !mod.refreshing() && !c.player.isCreative() && c.player.onGround());
			context.runOnClient(c -> {
				mod.selectLevel(LearningLevel.INTERMEDIATE);
				mod.selectPace(NarrationPace.PRACTICE);
				c.getSoundManager().addListener(listener);
			});
			try {
				var pos = context.computeOnClient(c -> c.player.blockPosition().north(2));
				String xyz = pos.getX() + " " + pos.getY() + " " + pos.getZ();
				server.runCommand("setblock " + xyz + " crafting_table");
				for (int i = 0; i < 5; i++)
					server.runCommand("item replace entity @p inventory." + i + " with " + (i < 3 ? "cobblestone" : "stick"));
				context.waitFor(c -> c.level.getBlockState(pos).is(Blocks.CRAFTING_TABLE)
						&& c.player.inventoryMenu.getSlot(13).getItem().is(Items.STICK));
				context.runOnClient(c -> c.gameMode.useItemOn(c.player, InteractionHand.MAIN_HAND,
						new BlockHitResult(Vec3.atCenterOf(pos).relative(Direction.UP, .5), Direction.UP, pos, false)));
				context.waitForScreen(CraftingScreen.class);
				int from = 10;
				for (int to : List.of(1, 2, 3, 5, 8)) {
					click(context, from++);
					click(context, to);
				}
				context.waitFor(c -> c.player.containerMenu.getSlot(0).getItem().is(Items.STONE_PICKAXE));
				click(context, 0);
				expect(context, mod, heard, CRAFT, "我用石头做了一把镐。");
				context.runOnClient(c -> {
					if (!(c.gui.screen() instanceof CraftingScreen) || !c.player.containerMenu.getCarried().is(Items.STONE_PICKAXE))
						throw new AssertionError("Expected speech before storing the pickaxe");
				});
				int beforeStore = heard.size();
				click(context, 10);
				context.getInput().pressKey(InputConstants.KEY_ESCAPE);
				context.waitFor(c -> c.gui.screen() == null);
				context.runOnClient(c -> {
					if (heard.size() != beforeStore) throw new AssertionError("Duplicate craft on close");
					var observation = mod.observation(mod.currentOrLatest());
					if (!observation.source().materialConfirmed()
							|| !mod.narration.describe(observation, LearningLevel.BEGINNER).chinese().equals("我做了一把石镐。"))
						throw new AssertionError("Lost material evidence in Compare");
				});
				context.waitFor(c -> !mod.caption.reading(), 120);
				start(context, pos);
				expect(context, mod, heard, BREAK_BLOCK, "我正在拆工作台。");
				context.runOnClient(c -> {
					c.options.keyAttack.setDown(false);
					mod.selectLevel(LearningLevel.BEGINNER);
					mod.selectPace(NarrationPace.DEFAULT);
				});
				server.runCommand("setblock " + xyz + " coal_ore");
				server.runCommand("item replace entity @p weapon.mainhand with stone_pickaxe");
				context.waitFor(c -> c.level.getBlockState(pos).is(Blocks.COAL_ORE)
						&& c.player.getMainHandItem().is(Items.STONE_PICKAXE));
				start(context, pos);
				expect(context, mod, heard, PICKAXE_MINING, "我在挖煤。");
				context.runOnClient(c -> c.options.keyAttack.setDown(false));
				server.runCommand("item replace entity @p armor.legs with golden_leggings");
				expect(context, mod, heard, WEAR_ARMOR, "我穿上了护腿。");
				// The first piece after mining must speak. A second piece in the
				// same breath should stay available in Quiet, never play late.
				var heads = context.computeOnClient(c -> mod.history.find(ActionLog.Filter.QUIET, "我戴上了头盔").size());
				var voices = context.computeOnClient(c -> heard.size());
				server.runCommand("item replace entity @p armor.head with iron_helmet");
				context.waitFor(c -> mod.history.find(ActionLog.Filter.QUIET, "我戴上了头盔").size() > heads, 20);
				context.waitTicks(45);
				context.runOnClient(c -> {
					if (heard.size() != voices || mod.caption.current() == null || mod.caption.current().action() != WEAR_ARMOR
							|| mod.history.find(ActionLog.Filter.QUIET, "我戴上了头盔").size() != heads + 1)
						throw new AssertionError("A rapid helmet change cut in or was played late");
					System.out.println("Verified first equipment after mining and quiet rapid helmet change");
				});
				server.runCommand("item replace entity @p armor.head with air");
				context.waitTicks(6);
				server.runCommand("item replace entity @p armor.head with iron_helmet");
				expect(context, mod, heard, WEAR_HEAD, "我戴上了头盔。");
				context.waitTicks(45);
				server.runCommand("item replace entity @p armor.feet with iron_boots");
				expect(context, mod, heard, WEAR_ARMOR, "我穿上了靴子。");
				// Repeat the craft check with the player's two-by-two grid and a different result.
				context.runOnClient(c -> mod.selectLevel(LearningLevel.INTERMEDIATE));
				for (int i = 0; i < 4; i++) server.runCommand("item replace entity @p inventory." + i + " with sand");
				context.waitFor(c -> c.player.inventoryMenu.getSlot(12).getItem().is(Items.SAND));
				context.getInput().pressKey(InputConstants.KEY_E);
				context.waitForScreen(InventoryScreen.class);
				for (int slot = 1; slot <= 4; slot++) {
					click(context, slot + 8);
					click(context, slot);
				}
				context.waitFor(c -> c.player.inventoryMenu.getSlot(0).getItem().is(Items.SANDSTONE));
				context.waitTicks(8);
				context.runOnClient(c -> {
					if (mod.caption.showingCraft()) throw new AssertionError("Recipe preview counted as a craft");
					c.gameMode.handleContainerInput(c.player.containerMenu.containerId,
							0, 0, ContainerInput.QUICK_MOVE, c.player);
				});
				expect(context, mod, heard, CRAFT, "我做了一块砂岩。");
				context.runOnClient(c -> {
					if (!(c.gui.screen() instanceof InventoryScreen) || !c.player.containerMenu.getCarried().isEmpty())
						throw new AssertionError("Expected shift-click to craft inside the inventory");
				});
				context.getInput().pressKey(InputConstants.KEY_ESCAPE);
				context.waitFor(c -> c.gui.screen() == null);
				expect(context, mod, heard, CRAFT, "我做了一块砂岩。");
			} finally {
				context.runOnClient(c -> {
					c.options.keyAttack.setDown(false);
					c.getSoundManager().removeListener(listener);
					mod.selectLevel(level);
					mod.selectPace(pace);
				});
			}
		}
	}
}
