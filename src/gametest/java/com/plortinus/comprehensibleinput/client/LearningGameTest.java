package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.LearningLevel;
import com.plortinus.comprehensibleinput.NarrationPace;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.AbstractButton;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.network.chat.Component;

public final class LearningGameTest implements FabricClientGameTest {
	static List<String> buttons(ClientGameTestContext context) {
		return context.computeOnClient(c -> {
			var screen = c.gui.screen();
			var result = new ArrayList<String>();
			var controls = Screens.getWidgets(screen).stream().filter(AbstractButton.class::isInstance).toList();
			for (var control : controls) {
				var label = control.getMessage().getString();
				if (control.getX() < 0 || control.getRight() > screen.width || control.getY() < 0
						|| control.getBottom() > screen.height || c.font.width(label) + 4 > control.getWidth()) {
					throw new AssertionError("Control does not fit: " + label);
				}
				if (controls.stream().anyMatch(b -> b != control && b.getX() < control.getRight()
						&& b.getRight() > control.getX() && b.getY() < control.getBottom() && b.getBottom() > control.getY())) {
					throw new AssertionError("Overlap at " + label);
				}
				result.add(label);
			}
			return result;
		});
	}

	static void openLevels(ClientGameTestContext context) {
		var level = buttons(context).stream().filter(b -> b.startsWith("Level · ")).findFirst().orElseThrow();
		context.clickScreenButton(level);
	}

	private static void home(ClientGameTestContext context, boolean example, boolean pause) {
		var labels = buttons(context);
		// Literal English is intentional. The host can be running in any language.
		var expected = List.of(example ? "Play example" : "Replay", example ? "Next example" : pause ? "Resume" : "Got it",
				"History", "Items & World", "Level · Beginner", "Customize", pause ? "Back" : "Done");
		if (!labels.equals(expected)) throw new AssertionError("Unexpected home " + labels);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			var mod = FabricLoader.getInstance().getEntrypoints("client", ClientModInitializer.class).stream()
					.filter(ComprehensibleInputClient.class::isInstance)
					.map(ComprehensibleInputClient.class::cast).findFirst().orElseThrow();
			var prefs = mod.learning;
			var previousPace = context.computeOnClient(c -> prefs.pace());
			var previousLevel = context.computeOnClient(c -> prefs.level());
			context.runOnClient(c -> {
				mod.selectLevel(LearningLevel.BEGINNER);
				mod.selectPace(NarrationPace.DEFAULT);
			});
			context.getInput().pressKey(InputConstants.KEY_K);
			context.waitForScreen(LearningScreen.class);
			home(context, true, false);
			context.takeScreenshot("menu-first-use");
			context.clickScreenButton("Next example");
			openLevels(context);
			buttons(context);
			context.takeScreenshot("menu-levels");
			context.clickScreenButton("Classic");
			context.clickScreenButton("Back");
			context.clickScreenButton("Customize");
			context.runOnClient(c -> {
				if (prefs.level() != LearningLevel.ORIGINAL || Screens.getWidgets(c.gui.screen()).stream()
						.noneMatch(b -> b.getMessage().getString().equals("Timing") && !b.active))
					throw new AssertionError("Classic timing");
			});
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			openLevels(context);
			context.clickScreenButton("comprehensible-input.beginner");
			context.clickScreenButton("Back");
			home(context, true, false);
			context.clickScreenButton("Done");
			context.waitFor(c -> c.gui.screen() == null && !c.isPaused());
			context.runOnClient(c -> {
				if (!mod.recent.isEmpty() || !prefs.pace().equals(NarrationPace.DEFAULT)) throw new AssertionError("Preview changed history or pace");
				mod.selectPace(NarrationPace.PRACTICE);
			});
			var line = context.computeOnClient(c -> Voice.PORTABLE || mod.canSynthesize(Voice.FALLBACK.getFirst())
					? mod.narration.sample(prefs.level()) : mod.previewLine);
			var heard = new ArrayList<String>();
			SoundEventListener listener = (sound, event, range, relative) -> {
				if (sound instanceof SpeechSound) heard.add(sound.getIdentifier().toString());
			};
			var previous = context.computeOnClient(c -> mod.selectedVoice);
			context.runOnClient(c -> {
				if (!prefs.english()) prefs.toggleEnglish();
				if (!prefs.pinyin()) prefs.togglePinyin();
				prefs.restore(line.chinese());
				mod.selectedVoice = Voice.FALLBACK.getFirst();
				c.getSoundManager().addListener(listener);
				mod.announce(line);
			});
			context.waitFor(c -> heard.size() == 1, 60);
			context.getInput().pressKey(InputConstants.KEY_K);
			context.waitForScreen(LearningScreen.class);
			home(context, false, false);
			context.takeScreenshot("menu-current");
			context.clickScreenButton("Replay");
			context.waitFor(c -> heard.size() == 2, 120);
			context.clickScreenButton("Customize");
			var options = buttons(context);
			var expected = new ArrayList<>(List.of("Test voice", "Pinyin · On", "Translation · On", "Caption position",
					"Timing", "World updates · On", "Anki settings", "Back"));
			if (!Voice.PORTABLE) expected.add(4, "Voice");
			if (!options.equals(expected)) throw new AssertionError(options);
			context.takeScreenshot("learning-both");
			context.clickScreenButton("comprehensible-input.englishOn");
			context.takeScreenshot("learning-pinyin");
			context.clickScreenButton("comprehensible-input.pinyinOn");
			context.takeScreenshot("learning-chinese");
			context.clickScreenButton("comprehensible-input.englishOff");
			context.takeScreenshot("learning-english");
			context.clickScreenButton("comprehensible-input.pinyinOff");
			context.clickScreenButton("Back");
			context.clickScreenButton("Got it");
			context.takeScreenshot("menu-understood");
			context.clickScreenButton("Done");
			context.waitFor(c -> c.gui.screen() == null && !c.isPaused());
			context.runOnClient(c -> {
				if (!prefs.english() || !prefs.pinyin() || !prefs.understood(line)) throw new AssertionError("Settings");
				var original = mod.recent.getFirst();
				mod.announce(line);
				if (mod.caption.visible() || mod.recent.getFirst() != original) throw new AssertionError("Skipped card");
			});
			context.waitTicks(5);
			context.runOnClient(c -> {
				if (heard.size() != 2) throw new AssertionError("Repeated voice " + heard);
				mod.requestReading(mod.remember(line));
				if (!mod.caption.visible()) throw new AssertionError("Explicit request hidden");
			});
			context.waitFor(c -> heard.size() == 3, 60);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitForScreen(net.minecraft.client.gui.screens.PauseScreen.class);
			context.clickScreenButton("Mandarin");
			context.waitForScreen(LearningScreen.class);
			home(context, false, true);
			context.clickScreenButton("History");
			context.waitForScreen(MandarinScreen.class);
			context.takeScreenshot("learning-history");
			context.clickScreenButton("comprehensible-input.resumeShort");
			context.clickScreenButton("comprehensible-input.markShort");
			context.clickScreenButton(line.chinese());
			context.clickScreenButton("comprehensible-input.unmark");
			context.clickScreenButton("comprehensible-input.understood");
			context.takeScreenshot("learning-detail");
			context.clickScreenButton("Back");
			context.clickScreenButton(Component.translatable("comprehensible-input.learnedList", prefs.sentences().size()).getString());
			context.takeScreenshot("learning-restore");
			context.clickScreenButton(Component.translatable("comprehensible-input.restoreLine", line.chinese()).getString());
			context.clickScreenButton("Back");
			context.clickScreenButton("Back");
			context.waitForScreen(LearningScreen.class);
			context.clickScreenButton("Back");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(c -> c.gui.screen() == null && !c.isPaused());
			context.runOnClient(c -> {
				if (prefs.understood(line)) throw new AssertionError("Did not restore");
				mod.announce(line);
				if (!mod.caption.visible()) throw new AssertionError("Missing restored caption");
			});
			context.waitFor(c -> heard.size() == 4, 60);
			context.runOnClient(c -> {
				c.getSoundManager().removeListener(listener);
				mod.selectedVoice = previous;
				mod.selectPace(previousPace);
				mod.selectLevel(previousLevel);
				System.out.println("Verified English menus, preview, replay, customization, history and restoration");
			});
		}
	}
}
