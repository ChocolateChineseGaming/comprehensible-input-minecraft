package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.ActionLog;
import com.plortinus.comprehensibleinput.Environment;
import com.plortinus.comprehensibleinput.SentenceLibrary;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;

import static com.plortinus.comprehensibleinput.LearningLevel.*;

public final class HskHistoryGameTest implements FabricClientGameTest {
	private static Sentence item(ComprehensibleInputClient mod, Action action, String name) {
		var event = new Event(action, "item/minecraft:" + name, 1);
		return mod.narration.event(event, BEGINNER, mod.vocabulary.render(event, 0));
	}

	private static List<String> texts(ClientGameTestContext context) {
		return context.computeOnClient(c -> Screens.getWidgets(c.gui.screen()).stream()
				.map(w -> w.getMessage().getString()).toList());
	}

	private static void open(ClientGameTestContext context, String line, String summary) {
		context.clickScreenButton(line);
		if (!LearningGameTest.buttons(context).contains(summary)) throw new AssertionError(texts(context));
		context.clickScreenButton(summary);
		context.waitForScreen(HskScreen.class);
		LearningGameTest.buttons(context);
	}

	private static void back(ClientGameTestContext context) {
		context.clickScreenButton("Back");
		context.waitForScreen(MandarinScreen.class);
		context.clickScreenButton("Back");
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			var mod = FabricLoader.getInstance().getEntrypoints("client", ClientModInitializer.class).stream()
					.filter(ComprehensibleInputClient.class::isInstance)
					.map(ComprehensibleInputClient.class::cast).findFirst().orElseThrow();
			var prefs = mod.learning;
			var oldLevel = context.computeOnClient(c -> prefs.level());
			boolean pinyin = context.computeOnClient(c -> prefs.pinyin());
			boolean english = context.computeOnClient(c -> prefs.english());
			context.getInput().pressKey(InputConstants.KEY_K);
			context.waitForScreen(LearningScreen.class);
			var lines = SentenceLibrary.load().actions();
			var sand = mod.narration.core(lines.get(Action.DIG_SAND).getFirst(), null, BEGINNER);
			var pickup = item(mod, Action.PICKUP, "oak_log");
			var craft = item(mod, Action.CRAFT, "stone_pickaxe");
			var name = item(mod, Action.HOTBAR, "iron_pickaxe");
			var apple = item(mod, Action.HOTBAR, "apple");
			var bark = item(mod, Action.STRIP_LOG, "iron_axe");
			var previousBark = new Sentence("earlier", "我剥掉了树皮。", List.of("Wǒ", "bō", "diào", "le", "shù", "pí"),
					"I stripped the bark off.", Action.STRIP_LOG);
			var clock = new Environment(11 * 60 + 58, null, null, null).clock();
			var other = mod.narration.core(lines.get(Action.EAT_APPLE).getFirst(), null, INTERMEDIATE);
			context.runOnClient(c -> {
				mod.selectLevel(BEGINNER);
				if (!pinyin) prefs.togglePinyin();
				if (!english) prefs.toggleEnglish();
				for (var s : List.of(clock, name, craft, pickup, sand)) mod.remember(s);
				mod.selectLevel(INTERMEDIATE);
			});
			var before = context.computeOnClient(c -> mod.history.find(ActionLog.Filter.ALL, ""));
			context.clickScreenButton("History");
			context.waitForScreen(MandarinScreen.class);
			context.clickScreenButton(sand.chinese());
			context.takeScreenshot("hsk-entry");
			context.clickScreenButton("Grammar · HSK 1");
			context.waitForScreen(HskScreen.class);
			var content = texts(context);
			if (!content.containsAll(List.of("HSK 1", "挖", "HSK 6", "沙子", "HSK 5", "shā zi", sand.english())))
				throw new AssertionError(content);
			context.takeScreenshot("hsk-sand");
			back(context);
			open(context, pickup.chinese(), "Grammar · HSK 3");
			if (!texts(context).contains("木头") || texts(context).contains("橡木原木")) throw new AssertionError(texts(context));
			context.takeScreenshot("hsk-wood");
			back(context);
			open(context, craft.chinese(), "Grammar · HSK 1");
			if (!texts(context).containsAll(List.of("把", "石镐", "Game vocabulary"))) throw new AssertionError(texts(context));
			context.takeScreenshot("hsk-craft");
			back(context);
			open(context, clock.chinese(), "Grammar · HSK 1");
			context.clickScreenButton(">");
			if (!texts(context).contains("分")) throw new AssertionError(texts(context));
			context.takeScreenshot("hsk-last");
			context.clickScreenButton("<");
			if (!texts(context).contains("现在")) throw new AssertionError(texts(context));
			back(context);
			context.runOnClient(c -> {
				prefs.togglePinyin();
				prefs.toggleEnglish();
			});
			open(context, name.chinese(), "Game vocabulary");
			if (texts(context).stream().anyMatch(t -> t.contains("Grammar") || t.contains("Pinyin")
					|| t.contains("gǎo") || t.contains(name.english()))) throw new AssertionError(texts(context));
			context.takeScreenshot("hsk-word");
			back(context);
			open(context, sand.chinese(), "Grammar · HSK 1");
			if (texts(context).contains("Pinyin") || texts(context).contains("shā zi") || texts(context).contains(sand.english()))
				throw new AssertionError(texts(context));
			back(context);
			context.clickScreenButton("Back");
			context.waitForScreen(LearningScreen.class);
			context.runOnClient(c -> {
				if (!before.equals(mod.history.find(ActionLog.Filter.ALL, ""))) throw new AssertionError("Changed History");
				mod.remember(other);
				mod.selectLevel(BEGINNER);
				prefs.togglePinyin();
				prefs.toggleEnglish();
				mod.remember(apple);
				mod.remember(previousBark);
				mod.remember(bark);
			});
			context.clickScreenButton("History");
			context.waitForScreen(MandarinScreen.class);
			open(context, bark.chinese(), "Grammar · HSK 1");
			if (!texts(context).containsAll(List.of("去掉", "qù diào", "Everyday word"))) throw new AssertionError(texts(context));
			context.takeScreenshot("hsk-remove-bark");
			back(context);
			open(context, previousBark.chinese(), "Grammar · HSK 2");
			if (!texts(context).containsAll(List.of("剥", "bō", "Unlisted"))) throw new AssertionError(texts(context));
			context.takeScreenshot("hsk-bark");
			back(context);
			open(context, apple.chinese(), "Word · HSK 1");
			if (!texts(context).contains("HSK 1")) throw new AssertionError(texts(context));
			context.takeScreenshot("hsk-apple");
			back(context);
			context.clickScreenButton(other.chinese());
			if (LearningGameTest.buttons(context).stream().anyMatch(t -> t.contains("HSK")))
				throw new AssertionError("Regraded an intermediate reading");
			context.clickScreenButton("Back");
			context.clickScreenButton("Back");
			context.waitForScreen(LearningScreen.class);
			context.runOnClient(c -> {
				if (prefs.pinyin() != pinyin) prefs.togglePinyin();
				if (prefs.english() != english) prefs.toggleEnglish();
				mod.selectLevel(oldLevel);
			});
			context.clickScreenButton("Done");
			System.out.println("Verified Beginner History HSK labels, saved level, word paging and hidden captions");
		}
	}
}
