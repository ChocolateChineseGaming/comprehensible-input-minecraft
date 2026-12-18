package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.ActionLog;
import com.plortinus.comprehensibleinput.LearningLevel;
import com.plortinus.comprehensibleinput.NarrationPace;
import com.plortinus.comprehensibleinput.PackagedSpeech;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Drive actual client inputs. Commands only build the fixture or put supplies in reach. */
final class SurvivalSession implements AutoCloseable {
	static final BlockPos SITE = new BlockPos(0, 170, 3);
	final ClientGameTestContext context;
	final ComprehensibleInputClient mod;
	private final Consumer<String> command;
	private final LearningLevel level;
	private final NarrationPace pace;
	private record Reading(Action action, String text, String sound) {}
	private final List<Reading> sounds = new ArrayList<>();
	private final SoundEventListener listener;
	private SpeechSound lastPlayed;

	SurvivalSession(ClientGameTestContext context, Consumer<String> command) {
		this.context = context;
		this.command = command;
		mod = FabricLoader.getInstance().getEntrypoints("client", ClientModInitializer.class).stream()
				.filter(ComprehensibleInputClient.class::isInstance)
				.map(ComprehensibleInputClient.class::cast).findFirst().orElseThrow();
		level = context.computeOnClient(c -> mod.learning.level());
		pace = context.computeOnClient(c -> mod.learning.pace());
		listener = (sound, event, range, relative) -> {
			if (sound instanceof SpeechSound speech && mod.caption.current() != null) {
				lastPlayed = speech;
				var line = mod.caption.current();
				sounds.add(new Reading(line.action(), line.chinese(), sound.getIdentifier().getPath()));
				System.out.println("Survival played " + line.action() + " " + line.chinese());
			}
		};
		run("gamemode survival @a");
		run("fill -6 169 -6 6 169 6 stone");
		run("fill -5 170 -5 5 175 6 air");
		run("tp @p 0.5 170 0.5 0 15");
		context.waitFor(c -> !mod.refreshing() && !c.player.isCreative() && c.player.onGround()
				&& c.level.getBlockState(SITE.below()).is(Blocks.STONE));
		context.runOnClient(c -> {
			mod.selectLevel(LearningLevel.BEGINNER);
			mod.selectPace(NarrationPace.DEFAULT);
			c.getSoundManager().addListener(listener);
		});
	}

	void run(String cmd) { command.accept(cmd); }

	void site(String block) {
		run("setblock 0 170 3 " + block);
		context.getInput().lookAt(SITE);
		context.waitTicks(6);
	}

	void open(String block) {
		site(block);
		useBlock(Direction.NORTH);
	}

	void useBlock(Direction side) {
		useBlock(side, InteractionHand.MAIN_HAND);
	}

	void useBlock(Direction side, InteractionHand hand) {
		context.runOnClient(c -> c.gameMode.useItemOn(c.player, hand,
				new BlockHitResult(Vec3.atCenterOf(SITE).relative(side, .45), side, SITE, false)));
	}

	void held(String item) {
		run("item replace entity @p weapon.mainhand with " + item);
		context.waitTicks(5);
	}

	void use() {
		context.runOnClient(c -> c.gameMode.useItem(c.player, InteractionHand.MAIN_HAND));
	}

	void click(int slot, ContainerInput input) {
		context.runOnClient(c -> c.gameMode.handleContainerInput(c.player.containerMenu.containerId,
				slot, 0, input, c.player));
		context.waitTicks(4);
	}

	void closeMenu() {
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(c -> c.gui.screen() == null);
		context.waitTicks(3);
	}

	long count(Action action) {
		return context.computeOnClient(c -> mod.history.find(ActionLog.Filter.ALL, "").stream()
				.filter(e -> e.card().sentence().action() == action).count());
	}

	long plays(Action action) {
		return context.computeOnClient(c -> sounds.stream().filter(s -> s.action() == action).count());
	}

	void unchanged(Action action, long before) {
		if (count(action) != before) throw new AssertionError("Unexpected " + action);
	}

	void idle() {
		context.waitFor(c -> !mod.caption.reading(), 180);
		context.waitTicks(3);
	}

	void expect(Action action, String text) {
		System.out.println("Expecting " + action + " " + text);
		context.waitFor(c -> mod.caption.current() != null && mod.caption.current().action() == action
				&& !sounds.isEmpty() && sounds.getLast().action == action && sounds.getLast().text.equals(text), 140);
		context.runOnClient(c -> {
			var card = mod.currentOrLatest();
			var last = sounds.getLast();
			if (!card.sentence().chinese().equals(text) || !last.text.equals(text) || last.action != action)
				throw new AssertionError(card + " / " + last);
			if (Voice.PORTABLE) {
				var id = PackagedSpeech.recording(PackagedSpeech.PUBLIC_NARRATOR, text, mod.learning.level().speechRate);
				if (id == null || !id.equals(card.suffix()) || !id.equals(last.sound))
					throw new AssertionError("Missing or wrong recording " + card + " / " + last);
			}
		});
		context.waitTicks(3);
		context.takeScreenshot("survival-" + action.key());
	}

	// A world or dimension change stops the mixer without a narration handoff.
	void finishSpeech() {
		context.waitFor(c -> lastPlayed == null || !c.getSoundManager().isActive(lastPlayed), 120);
	}

	void expectSoundWithoutCard(Action action) {
		context.runOnClient(c -> {
			if (mod.caption.visible()) throw new AssertionError("Stale caption after " + action);
			if (Voice.PORTABLE && (lastPlayed == null || sounds.getLast().action != action
					|| !c.getSoundManager().isActive(lastPlayed)))
				throw new AssertionError("Cut off " + action);
		});
	}

	@Override public void close() {
		finishSpeech();
		context.runOnClient(c -> {
			c.getSoundManager().removeListener(listener);
			mod.selectLevel(level);
			mod.selectPace(pace);
		});
	}
}
