package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.ActionLog;
import com.plortinus.comprehensibleinput.LearningLevel;
import com.plortinus.comprehensibleinput.NarrationPace;
import com.plortinus.comprehensibleinput.PackagedSpeech;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Drive the real number keys and scroll wheel. No direct calls to the narrator. */
public final class HotbarGameTest implements FabricClientGameTest {
	private static List<ActionLog.Entry> words(ComprehensibleInputClient mod, long after) {
		return mod.history.find(ActionLog.Filter.ALL, "").stream()
				.filter(e -> e.id() > after && e.card().sentence().action() == Action.HOTBAR).toList();
	}

	private static void expect(ClientGameTestContext context, ComprehensibleInputClient mod, String chinese,
			String pinyin, String english, String image) {
		expect(context, mod, chinese, pinyin, english, image, 18);
	}

	private static void expect(ClientGameTestContext context, ComprehensibleInputClient mod, String chinese,
			String pinyin, String english, String image, int limit) {
		context.waitFor(c -> mod.caption.current() != null && chinese.equals(mod.caption.current().chinese()), limit);
		context.runOnClient(c -> {
			var line = mod.caption.current();
			if (line.action() != Action.HOTBAR || !String.join(" ", line.pinyin()).equals(pinyin)
					|| !line.english().equals(english) || !line.equals(mod.currentOrLatest().sentence()))
				throw new AssertionError("Wrong hotbar word " + line);
		});
		context.waitTicks(6); // Let the new item finish moving into the player's hand.
		context.takeScreenshot("hotbar-" + image);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			var mod = FabricLoader.getInstance().getEntrypoints("client", ClientModInitializer.class).stream()
					.filter(ComprehensibleInputClient.class::isInstance)
					.map(ComprehensibleInputClient.class::cast).findFirst().orElseThrow();
			var prefs = mod.learning;
			world.getServer().runCommand("gamemode survival @a");
			context.waitFor(c -> !mod.refreshing() && c.player.onGround() && !c.player.isCreative());
			var previousLevel = context.computeOnClient(c -> prefs.level());
			var previousPace = context.computeOnClient(c -> prefs.pace());
			var previousVoice = context.computeOnClient(c -> mod.selectedVoice);
			boolean pinyin = context.computeOnClient(c -> prefs.pinyin());
			boolean english = context.computeOnClient(c -> prefs.english());
			boolean voice = context.computeOnClient(c -> {
				var word = mod.vocabulary.render(new Event(Action.HOTBAR, "item/minecraft:stick", 1), 0);
				var reader = mod.readingVoice(Voice.FALLBACK.getFirst(), word, LearningLevel.BEGINNER);
				if (Voice.PORTABLE && reader.bundledSuffix() != null)
					throw new AssertionError("Expected on-demand speech for item names");
				return reader.bundledSuffix() != null || mod.canSynthesize(reader);
			});
			if (!voice && Boolean.getBoolean("comprehensibleInput.requireLocalTts"))
				throw new AssertionError("No Mandarin voice for item names");
			var heard = new ArrayList<String>();
			SoundEventListener listener = (sound, event, range, relative) -> {
				if (!(sound instanceof SpeechSound)) return;
				var card = mod.currentOrLatest();
				var line = card.sentence();
				if (line.action() == Action.HOTBAR) {
					if (card.rate() != prefs.level().speechRate) throw new AssertionError("Wrong voice rate " + card);
					if (Voice.PORTABLE) {
						if (card.suffix() != null || !mod.canSynthesize(new Voice(card))
								|| PackagedSpeech.recording(PackagedSpeech.PUBLIC_NARRATOR, line.chinese(), card.rate()) != null)
							throw new AssertionError("Expected a local hotbar reading " + card);
					}
				}
				heard.add(line.chinese());
				System.out.println("Hotbar speech " + line.chinese() + " at rate " + card.rate());
			};
			long before = context.computeOnClient(c -> mod.history.find(ActionLog.Filter.ALL, "").stream()
					.mapToLong(ActionLog.Entry::id).max().orElse(0));
			context.runOnClient(c -> {
				mod.selectLevel(LearningLevel.BEGINNER);
				mod.selectPace(NarrationPace.DEFAULT);
				if (!pinyin) prefs.togglePinyin();
				if (!english) prefs.toggleEnglish();
				mod.selectedVoice = Voice.FALLBACK.getFirst();
				c.getSoundManager().addListener(listener);
			});
			try {
				String put = "item replace entity @p hotbar.";
				world.getServer().runCommand(put + "0 with oak_log 12");
				world.getServer().runCommand(put + "1 with stick 4");
				world.getServer().runCommand(put + "2 with apple");
				world.getServer().runCommand(put + "3 with iron_pickaxe");
				world.getServer().runCommand(put + "4 with sand 16");
				context.waitFor(c -> c.player.getInventory().getItem(4).is(Items.SAND));
				context.waitTicks(10);
				context.runOnClient(c -> c.gui.toastManager().clear());
				context.getInput().lookAt(context.computeOnClient(c -> c.player.blockPosition().north(6)));
				if (context.computeOnClient(c -> !words(mod, before).isEmpty() || mod.caption.visible()))
					throw new AssertionError("Startup or replacing the held stack triggered speech");
				context.getInput().pressKey(InputConstants.KEY_2);
				expect(context, mod, "木棍", "mù gùn", "stick", "stick");
				if (voice) context.waitFor(c -> heard.equals(List.of("木棍")), 100);
				var stick = context.computeOnClient(c -> mod.currentOrLatest());
				world.getServer().runCommand(put + "1 with stick 37");
				context.waitTicks(12);
				context.runOnClient(c -> {
					if (!stick.equals(mod.currentOrLatest()) || words(mod, before).size() != 1)
						throw new AssertionError("A stack size change repeated the word");
					prefs.togglePinyin();
				});
				context.takeScreenshot("hotbar-no-pinyin");
				context.runOnClient(c -> prefs.toggleEnglish());
				context.takeScreenshot("hotbar-chinese");
				context.runOnClient(c -> prefs.togglePinyin());
				context.takeScreenshot("hotbar-no-english");
				context.runOnClient(c -> prefs.toggleEnglish());

				// Pass the apple without lingering. Only the pickaxe should enter History.
				context.getInput().scroll(-1);
				context.waitFor(c -> c.player.getMainHandItem().is(Items.APPLE), 4);
				context.getInput().scroll(-1);
				context.waitFor(c -> c.player.getMainHandItem().is(Items.IRON_PICKAXE), 4);
				expect(context, mod, "铁镐", "tiě gǎo", "iron pickaxe", "beginner");
				if (voice) context.waitFor(c -> heard.equals(List.of("木棍", "铁镐")), 100);
				context.runOnClient(c -> {
					if (words(mod, before).size() != 2 || !mod.observation(mod.currentOrLatest()).source().object().equals("item/minecraft:iron_pickaxe"))
						throw new AssertionError("Scroll burst lost the tool or logged an intermediate slot");
				});
				System.out.println("Verified number key, rapid wheel, word-only captions and translation toggles");

				context.getInput().pressKey(InputConstants.KEY_K);
				context.waitForScreen(LearningScreen.class);
				context.clickScreenButton("Compare");
				context.waitForScreen(ComparisonScreen.class);
				context.takeScreenshot("hotbar-compare");
				context.clickScreenButton("Back");
				context.clickScreenButton("Done");
				context.waitFor(c -> c.gui.screen() == null && !c.isPaused());

				context.getInput().pressKey(InputConstants.KEY_Y);
				if (voice) context.waitFor(c -> heard.size() == 3 && heard.getLast().equals("铁镐"), 100);
				context.waitTicks(3);
				context.getInput().pressKey(InputConstants.KEY_5);
				context.waitTicks(10);
				context.runOnClient(c -> {
					var quiet = words(mod, before).getFirst();
					if (!mod.caption.current().chinese().equals("铁镐") || !quiet.card().sentence().chinese().equals("沙子")
							|| quiet.status() != ActionLog.Status.QUIET || voice && heard.size() != 3)
						throw new AssertionError("Selection interrupted manual replay");
				});
				context.waitFor(c -> !mod.caption.visible(), 180);
				context.runOnClient(c -> mod.toggleUnderstood(stick.sentence()));
				context.getInput().pressKey(InputConstants.KEY_2);
				context.waitTicks(12);
				context.runOnClient(c -> {
					if (mod.caption.visible() || words(mod, before).size() != 3 || voice && heard.size() != 3)
						throw new AssertionError("Understood word played again");
					mod.toggleUnderstood(stick.sentence());
				});
				context.getInput().pressKey(InputConstants.KEY_1);
				expect(context, mod, "木头", "mù tou", "wood", "wood");
				if (voice) context.waitFor(c -> heard.size() == 4 && heard.getLast().equals("木头"), 100);
				world.getServer().runCommand("execute at @p run summon item ~ ~ ~ {Item:{id:'minecraft:bread',count:1}}");
				context.waitFor(c -> mod.caption.current() != null && mod.caption.current().action() == Action.PICKUP, 15);
				if (voice) context.waitFor(c -> heard.size() == 5 && heard.getLast().equals("我捡到了面包。"), 100);
				System.out.println("Verified manual replay, Got it and immediate gameplay after a word");

				context.runOnClient(c -> mod.selectLevel(LearningLevel.INTERMEDIATE));
				context.waitTicks(3);
				context.getInput().pressKey(InputConstants.KEY_4);
				expect(context, mod, "铁镐", "tiě gǎo", "iron pickaxe", "intermediate");
				if (voice) context.waitFor(c -> heard.size() == 6 && heard.getLast().equals("铁镐"), 100);
				context.waitTicks(35);
				context.getInput().pressKey(InputConstants.KEY_9);
				context.waitTicks(10);
				context.runOnClient(c -> {
					if (mod.caption.visible() || words(mod, before).size() != 5 || voice && heard.size() != 6)
						throw new AssertionError("Empty slot kept a stale word");
					mod.selectPace(NarrationPace.DEFAULT.withMode(NarrationPace.Mode.ON_DEMAND));
				});
				context.waitTicks(3);
				context.getInput().pressKey(InputConstants.KEY_2);
				context.waitTicks(10);
				context.runOnClient(c -> {
					if (mod.caption.visible() || voice && heard.size() != 6 || !mod.currentOrLatest().sentence().chinese().equals("木棍"))
						throw new AssertionError("On-demand selection");
					mod.selectLevel(LearningLevel.ORIGINAL);
				});
				context.waitTicks(3);
				context.getInput().pressKey(InputConstants.KEY_3);
				context.waitTicks(12);
				context.runOnClient(c -> {
					if (mod.caption.visible() || words(mod, before).size() != 6 || voice && heard.size() != 6)
						throw new AssertionError("Changed Classic behavior");
				});
				System.out.println("Verified Intermediate hotbar, empty slot, On demand and Classic");

				// Start mining immediately, before the tool name settles. Only the action
				// should speak. A later selection should allow that voice to finish.
				context.runOnClient(c -> {
					mod.selectLevel(LearningLevel.BEGINNER);
					mod.selectPace(NarrationPace.DEFAULT);
				});
				var stone = context.computeOnClient(c -> c.player.blockPosition().north(2));
				world.getServer().runCommand("setblock " + stone.getX() + " " + stone.getY() + " " + stone.getZ() + " stone");
				context.waitFor(c -> c.level.getBlockState(stone).is(Blocks.STONE));
				context.getInput().lookAt(stone);
				context.waitTicks(4);
				context.getInput().pressKey(InputConstants.KEY_4);
				context.waitFor(c -> c.player.getMainHandItem().is(Items.IRON_PICKAXE), 4);
				context.runOnClient(c -> {
					c.options.keyAttack.setDown(true);
					c.gameMode.startDestroyBlock(stone, Direction.NORTH);
				});
				context.waitFor(c -> mod.caption.current() != null && mod.caption.current().action() == Action.PICKAXE_MINING, 12);
				context.runOnClient(c -> c.options.keyAttack.setDown(false));
				if (voice) context.waitFor(c -> heard.size() == 7, 100);
				context.waitTicks(5);
				context.runOnClient(c -> {
					var latest = words(mod, before).getFirst();
					if (latest.status() != ActionLog.Status.QUIET || !latest.card().sentence().chinese().equals("铁镐")
							|| voice && !heard.getLast().equals(mod.caption.current().chinese()))
						throw new AssertionError("Using a new item delayed the action or repeated the tool name");
				});
				context.getInput().pressKey(InputConstants.KEY_2);
				context.waitTicks(7);
				if (context.computeOnClient(c -> mod.caption.current().action() != Action.PICKAXE_MINING))
					throw new AssertionError("Selection cut off the start of the mining sentence");
				context.waitFor(c -> mod.caption.current() != null && mod.caption.current().chinese().equals("木棍"), 53);
				if (voice) context.waitFor(c -> heard.size() == 8 && heard.getLast().equals("木棍"), 100);
				System.out.println("Verified immediate tool use and delayed word after an active reading");

				// Switch directly between different materials. A generic name cannot
				// distinguish the items, even if the category has not changed.
				record Tool(int slot, String id, String chinese, String pinyin, String english, String image) {}
				var tools = List.of(
						new Tool(6, "wooden_pickaxe", "木镐", "mù gǎo", "wooden pickaxe", "wooden"),
						new Tool(7, "stone_pickaxe", "石镐", "shí gǎo", "stone pickaxe", "stone"),
						new Tool(8, "diamond_pickaxe", "钻石镐", "zuàn shí gǎo", "diamond pickaxe", "diamond"),
						new Tool(9, "copper_pickaxe", "铜镐", "tóng gǎo", "copper pickaxe", "copper"),
						new Tool(1, "golden_pickaxe", "金镐", "jīn gǎo", "golden pickaxe", "golden"),
						new Tool(3, "netherite_pickaxe", "下界合金镐", "xià jiè hé jīn gǎo", "netherite pickaxe", "netherite"),
						new Tool(5, "iron_axe", "斧头", "fǔ tou", "axe", "axe"));
				for (Tool tool : tools)
					world.getServer().runCommand(put + (tool.slot() - 1) + " with " + tool.id());
				context.waitFor(c -> c.player.getInventory().getItem(4).is(Items.IRON_AXE));
				context.waitTicks(8);
				context.runOnClient(c -> c.gui.toastManager().clear());
				context.getInput().lookAt(context.computeOnClient(c -> c.player.blockPosition().north(6)));
				for (Tool tool : tools) {
					context.getInput().pressKey(InputConstants.KEY_1 + tool.slot() - 1);
					// Even while finishing a spoken word, retire the previous label immediately.
					context.waitFor(c -> !mod.caption.visible(), 2);
					// A playing name can have 20 ticks left plus a five-tick word boundary.
					expect(context, mod, tool.chinese(), tool.pinyin(), tool.english(), tool.image(), voice ? 25 : 18);
					if (voice) context.waitFor(c -> heard.getLast().equals(tool.chinese()), 100);
				}
				if (voice && !context.computeOnClient(c -> heard.subList(8, heard.size()).equals(tools.stream().map(Tool::chinese).toList())))
					throw new AssertionError("Wrong tool order " + heard);
				context.getInput().pressKey(InputConstants.KEY_K);
				context.waitForScreen(LearningScreen.class);
				context.clickScreenButton("Compare");
				context.waitForScreen(ComparisonScreen.class);
				context.takeScreenshot("hotbar-tool-levels");
				context.clickScreenButton("Back");
				context.clickScreenButton("Done");
				System.out.println("Verified distinct pickaxe materials and level-specific tool names");
				// Equip just after the word starts. The item leaves the hand
				// immediately, but the sound needs time to reach the second syllable.
				if (Voice.PORTABLE && voice) {
					context.waitFor(c -> c.gui.screen() == null && !c.isPaused());
					world.getServer().runCommand(put + "6 with iron_helmet");
					context.waitFor(c -> c.player.getInventory().getItem(6).is(Items.IRON_HELMET));
					int count = context.computeOnClient(c -> heard.size());
					context.getInput().pressKey(InputConstants.KEY_7);
					// As for the preceding tools, check the label independently of a cold
					// system voice. Measure the equip handoff from actual audio onset.
					context.waitFor(c -> mod.caption.current() != null && mod.caption.current().action() == Action.HOTBAR
							&& mod.caption.current().chinese().equals("头盔"), 25);
					context.waitFor(c -> heard.size() == count + 1 && heard.getLast().equals("头盔"), 100);
					int onset = context.computeOnClient(c -> c.player.tickCount);
					context.waitTicks(4);
					context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_RIGHT);
					try {
						context.waitFor(c -> c.player.getMainHandItem().isEmpty(), 8);
					} finally {
						context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
					}
					context.waitTicks(2);
					if (context.computeOnClient(c -> mod.caption.visible() || heard.size() != count + 1))
						throw new AssertionError("Stale helmet label or clipped item name");
					context.waitFor(c -> heard.size() == count + 2, 35);
					context.runOnClient(c -> {
						if (c.player.tickCount - onset < 12 || !heard.getLast().equals("我戴上了头盔。")
								|| words(mod, before).getFirst().status() != ActionLog.Status.REPLACED)
							throw new AssertionError("The equip sentence interrupted the spoken name");
						System.out.println("Verified helmet label retires before its voice hands off to the equip sentence");
					});
				}
			} finally {
				context.runOnClient(c -> {
					c.options.keyAttack.setDown(false);
					c.getSoundManager().removeListener(listener);
					mod.selectedVoice = previousVoice;
					if (prefs.pinyin() != pinyin) prefs.togglePinyin();
					if (prefs.english() != english) prefs.toggleEnglish();
					mod.selectPace(previousPace);
					mod.selectLevel(previousLevel);
				});
			}
		}
	}
}
