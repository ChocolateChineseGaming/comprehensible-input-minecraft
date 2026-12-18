package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.ActionLog;
import com.plortinus.comprehensibleinput.AnkiCard;
import com.plortinus.comprehensibleinput.LearningLevel;
import com.plortinus.comprehensibleinput.NarrationPace;
import com.plortinus.comprehensibleinput.PackagedSpeech;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.ArrayList;
import java.util.Arrays;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.sounds.SoundEventListener;

/** Exercise both audio paths in the same game sound mixer. No Anki server is contacted. */
public final class NarrationAudioGameTest implements FabricClientGameTest {
	private void volume(ClientGameTestContext context, ComprehensibleInputClient mod, int percent) {
		context.runOnClient(c -> {
			var widgets = Screens.getWidgets(c.gui.screen());
			var slider = widgets.stream().filter(AbstractSliderButton.class::isInstance)
					.map(AbstractSliderButton.class::cast).findFirst().orElseThrow();
			if (widgets.stream().anyMatch(w -> w != slider && w.getX() < slider.getRight()
					&& w.getRight() > slider.getX() && w.getY() < slider.getBottom() && w.getBottom() > slider.getY()))
				throw new AssertionError("Voice volume overlaps a control");
			double x = slider.getX() + 4 + (slider.getWidth() - 8) * percent / 100.0;
			var mouse = new MouseButtonEvent(x, slider.getY() + 10, new MouseButtonInfo(0, 0));
			slider.onClick(mouse, false);
			slider.onRelease(mouse);
			if (mod.learning.voiceVolume() != percent || !slider.getMessage().getString().endsWith(percent + "%"))
				throw new AssertionError("Volume was " + slider.getMessage());
		});
	}

	@Override public void runTest(ClientGameTestContext context) {
		if (!Voice.PORTABLE) return;
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			var mod = FabricLoader.getInstance().getEntrypoints("client", ClientModInitializer.class).stream()
					.filter(ComprehensibleInputClient.class::isInstance)
					.map(ComprehensibleInputClient.class::cast).findFirst().orElseThrow();
			context.waitFor(c -> c.gui.screen() == null && !mod.refreshing() && c.player.onGround());
			var original = context.computeOnClient(c -> mod.learning.voiceVolume());
			var level = context.computeOnClient(c -> mod.learning.level());
			var pace = context.computeOnClient(c -> mod.learning.pace());
			var heard = new ArrayList<SpeechSound>();
			SoundEventListener listener = (sound, event, range, relative) -> {
				if (sound instanceof SpeechSound speech) heard.add(speech);
			};
			context.runOnClient(c -> {
				mod.selectLevel(LearningLevel.BEGINNER);
				mod.selectPace(NarrationPace.DEFAULT);
				c.getSoundManager().addListener(listener);
			});
			try {
				context.getInput().pressKey(InputConstants.KEY_K);
				context.waitForScreen(LearningScreen.class);
				context.clickScreenButton("Customize");
				volume(context, mod, 0);
				context.runOnClient(c -> {
					if (mod.play(c, mod.selectedVoice, mod.previewLine, new byte[0]) || !heard.isEmpty())
						throw new AssertionError("Muted narrator made a sound");
				});
				volume(context, mod, 37);
				context.takeScreenshot("volume-37");
				context.clickScreenButton("Test voice");
				context.waitFor(c -> heard.size() == 1, 80);
				context.runOnClient(c -> {
					var sound = heard.getFirst();
					if (Math.abs(sound.getVolume() - .37f) > .001f || sound.getPitch() != 1
							|| !sound.getIdentifier().getPath().startsWith("pack_"))
						throw new AssertionError("Packaged clip gain or pitch");
				});
				context.clickScreenButton("Back");
				context.clickScreenButton("Done");
				context.waitFor(c -> c.gui.screen() == null && !c.isPaused());
				var item = new Event(Action.HAVE, "item/minecraft:coal", 17);
				var line = mod.vocabulary.render(item, 0);
				var card = context.computeOnClient(c -> mod.remember(line));
				if (card.suffix() != null) throw new AssertionError("Test requires a line outside the pack");
				if (card.voice().isEmpty()) {
					if (Boolean.getBoolean("comprehensibleInput.requireLocalTts"))
						throw new AssertionError("Expected an installed Mandarin voice");
					context.runOnClient(c -> mod.requestReading(card));
					context.waitTicks(4);
					if (!context.computeOnClient(c -> mod.caption.visible() && heard.size() == 1))
						throw new AssertionError("Text-only fallback failed");
					return;
				}
				context.runOnClient(c -> {
					if (!mod.canSynthesize(new Voice(card)) || card.rate() != LearningLevel.BEGINNER.speechRate
							|| !mod.selectedVoice.name().equals(PackagedSpeech.PUBLIC_NARRATOR)
							|| mod.voices.size() != 1) throw new AssertionError("Unexpected local fallback " + card);
					var silent = new AnkiCard(line, "", null, null);
					if (!mod.forHistory(silent, null).equals(card) || !silent.voice().isEmpty())
						throw new AssertionError("Silent History fallback");
					if (mod.forHistory(silent, LearningLevel.INTERMEDIATE).rate() != LearningLevel.INTERMEDIATE.speechRate)
						throw new AssertionError("Legacy silent History lost its original level");
					mod.requestReading(card);
				});
				context.waitFor(c -> heard.size() == 2, 600);
				var cached = context.computeOnClient(c -> mod.prepare(new Voice(card), line));
				context.waitFor(c -> cached.isDone(), 100);
				context.runOnClient(c -> {
					var sound = heard.getLast();
					var clip = cached.join();
					if (!sound.getIdentifier().getPath().equals("system_voice") || clip == null || clip.length < 4410
							|| Math.abs(sound.getVolume() - .37f) > .001f || !mod.caption.current().equals(line))
						throw new AssertionError("Local TTS did not reach the mixer " + card);
					try (var audio = sound.getAudioStream(null, null, false).join()) {
						var pcm = audio.read(clip.length);
						var bytes = new byte[pcm.remaining()];
						pcm.get(bytes);
						if (!Arrays.equals(bytes, clip)) throw new AssertionError("Replay has different audio");
						if (!card.withAudio(clip).audio().filename().endsWith(".wav"))
							throw new AssertionError("Missing local audio for export");
					} catch (Exception ex) {
						throw new AssertionError("Unable to read or export local TTS", ex);
					}
					mod.requestReading(card);
				});
				context.waitFor(c -> heard.size() == 3, 10);
				context.runOnClient(c -> {
					mod.setVoiceVolume(0);
					mod.requestReading(card);
					if (!mod.caption.current().equals(line) || heard.size() != 3)
						throw new AssertionError("Muted TTS must keep the caption");
					System.out.println("Verified narration volume, cached local TTS and replay " + line.chinese()
							+ " " + card.voice() + " " + cached.join().length + " bytes");
					mod.setVoiceVolume(37);
					mod.selectLevel(LearningLevel.INTERMEDIATE);
				});
				// The dynamic quantity above exercises local TTS. This pickup now has a
				// Serena recording, which must win even with a system voice installed.
				var pickup = new Event(Action.PICKUP, "item/minecraft:name_tag", 1);
				var expected = context.computeOnClient(c -> mod.narration.event(pickup, LearningLevel.INTERMEDIATE,
						mod.vocabulary.render(pickup, 0)));
				var recording = PackagedSpeech.recording(PackagedSpeech.PUBLIC_NARRATOR, expected.chinese(),
						LearningLevel.INTERMEDIATE.speechRate);
				if (recording == null) throw new AssertionError("Missing pickup recording " + expected);
				world.getServer().runCommand("gamemode survival @a");
				var before = context.computeOnClient(c -> mod.history.find(ActionLog.Filter.ALL, expected.chinese()).size());
				world.getServer().runCommand("execute at @p run summon item ~3 ~1 ~ "
						+ "{Tags:['nearby_drop'],NoGravity:1b,Motion:[0.0d,0.0d,0.0d],Item:{id:'minecraft:name_tag',count:1}}");
				context.waitFor(c -> pickup.equals(ObjectEvents.nearbyDrop(c)), 60);
				context.waitTicks(45);
				context.runOnClient(c -> {
					if (heard.size() != 3 || expected.equals(mod.caption.current())
							|| mod.history.find(ActionLog.Filter.ALL, expected.chinese()).size() != before)
						throw new AssertionError("A nearby drop was narrated or logged before pickup");
					System.out.println("Verified proximity alone cannot announce a pickup");
				});
				world.getServer().runCommand("tp @e[type=item,tag=nearby_drop] @p");
				context.waitFor(c -> heard.size() == 4, 600);
				context.runOnClient(c -> {
					var sound = heard.getLast();
					var current = mod.currentOrLatest();
					var entry = mod.history.find(ActionLog.Filter.ALL, expected.chinese()).getFirst();
					if (!expected.chinese().contains("命名牌") || !expected.equals(mod.caption.current())
							|| !current.equals(entry.card()) || entry.status() != ActionLog.Status.SHOWN
							|| !pickup.equals(entry.observation().source()) || !recording.equals(current.suffix())
							|| !current.voice().equals(PackagedSpeech.PUBLIC_NARRATOR)
							|| current.rate() != LearningLevel.INTERMEDIATE.speechRate
							|| !sound.getIdentifier().getPath().equals(recording)
							|| Math.abs(sound.getVolume() - .37f) > .001f)
						throw new AssertionError("Automatic Serena pickup " + current);
					System.out.println("Verified automatic Intermediate pickup with Serena " + expected.chinese());
				});
				context.takeScreenshot("automatic-serena-pickup");
			} finally {
				context.runOnClient(c -> {
					c.getSoundManager().removeListener(listener);
					mod.setVoiceVolume(original);
					mod.selectLevel(level);
					mod.selectPace(pace);
				});
			}
		}
	}
}
