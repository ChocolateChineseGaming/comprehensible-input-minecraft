package com.plortinus.comprehensibleinput.client;

import com.mojang.authlib.GameProfile;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.ActionLog;
import com.plortinus.comprehensibleinput.LearningLevel;
import com.plortinus.comprehensibleinput.NarrationPace;
import com.plortinus.comprehensibleinput.PackagedSpeech;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;

import static com.plortinus.comprehensibleinput.Action.*;

/** Drive the actual passenger packets, paddle animation, captions and sound events together. */
public final class TravelGameTest implements FabricClientGameTest {
	// Simulate a second client in the driver's seat between ticks of this isolated world.
	// Paddle flags are synchronized to passengers as well, so they cannot identify the rower.
	private static void checkPassenger(Minecraft client) {
		var boat = (AbstractBoat) client.player.getVehicle();
		var start = boat.position();
		var driver = new RemotePlayer(client.level, new GameProfile(UUID.randomUUID(), "BoatDriver"));
		driver.setId(Integer.MAX_VALUE); // A real server assigns this in the spawn packet.
		var detector = new ActionDetector();
		try {
			boat.ejectPassengers();
			if (!driver.startRiding(boat, true, false) || !client.player.startRiding(boat, true, false)
					|| boat.getControllingPassenger() != driver)
				throw new AssertionError("Could not put local player in the passenger seat");
			boat.setPaddleState(true, true);
			boat.positionRider(client.player);
			if (detector.detect(client) != null || detector.detect(client) != null)
				throw new AssertionError("Stationary passenger reported a moving boat");
			boat.setPos(start.add(.2, 0, 0));
			boat.positionRider(client.player);
			if (detector.detect(client) != RIDE_BOAT)
				throw new AssertionError("Moving passenger counted as the rower");
			System.out.println("Verified passenger motion with a different player at the paddles");
		} finally {
			boat.ejectPassengers();
			boat.setPaddleState(false, false);
			boat.setPos(start);
			client.player.startRiding(boat, true, false);
			boat.positionRider(client.player);
		}
	}

	private void expect(ClientGameTestContext context, ComprehensibleInputClient mod, List<String> heard,
			Action action, String text) {
		context.waitFor(c -> mod.caption.current() != null && mod.caption.current().action() == action, 120);
		context.runOnClient(c -> {
			var card = mod.currentOrLatest();
			if (!card.sentence().chinese().equals(text)) throw new AssertionError(card);
			if (Voice.PORTABLE) {
				var id = PackagedSpeech.recording(PackagedSpeech.PUBLIC_NARRATOR, text, mod.learning.level().speechRate);
				if (id == null || !id.equals(card.suffix()) || !heard.contains(id)) throw new AssertionError(text + heard);
			}
			System.out.println("Verified travel " + action + " " + text);
		});
		context.takeScreenshot("travel-" + action.key());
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
				mod.selectLevel(LearningLevel.BEGINNER);
				mod.selectPace(NarrationPace.DEFAULT);
				c.getSoundManager().addListener(listener);
			});
			try {
				server.runCommand("execute at @p run summon minecraft:oak_boat ~ ~ ~");
				server.runCommand("ride @p mount @e[type=minecraft:oak_boat,limit=1]");
				context.waitFor(c -> c.player.getVehicle() instanceof AbstractBoat);
				expect(context, mod, heard, BOARD_BOAT, "我上船了。");
				context.waitTicks(10);
				context.runOnClient(c -> {
					if (new ActionDetector().detect(c) != null) throw new AssertionError("Idle driver was rowing");
					var joining = new VehicleTracker();
					if (joining.tick(c.player, true, true) != null || joining.tick(c.player, true, false) != null)
						throw new AssertionError("Already seated at join");
					c.options.keyUp.setDown(true);
				});
				context.waitFor(c -> c.player.getVehicle() instanceof AbstractBoat boat && boat.getPaddleState(0), 40);
				expect(context, mod, heard, ROW_BOAT, "我在划船。");
				context.runOnClient(c -> c.options.keyUp.setDown(false));
				context.waitFor(c -> c.player.getVehicle() instanceof AbstractBoat boat && !boat.getPaddleState(0));
				context.runOnClient(c -> {
					if (mod.history.find(ActionLog.Filter.ALL, "").stream().anyMatch(e ->
							e.card().sentence().action() == RIDE_BOAT)) throw new AssertionError("Driver counted as passenger");
					checkPassenger(c);
				});
				server.runCommand("ride @p dismount");
				expect(context, mod, heard, LEAVE_BOAT, "我下船了。");
				server.runCommand("execute at @p run summon horse ~ ~ ~ {NoAI:1b,Tame:1b}");
				server.runCommand("ride @p mount @e[type=horse,limit=1]");
				expect(context, mod, heard, MOUNT_HORSE, "我上马了。");
				server.runCommand("ride @p dismount");
				expect(context, mod, heard, DISMOUNT_HORSE, "我下马了。");
				server.runCommand("execute at @p run summon camel ~ ~ ~ {NoAI:1b}");
				server.runCommand("ride @p mount @e[type=camel,limit=1]");
				expect(context, mod, heard, MOUNT_CAMEL, "我骑上了骆驼。");
				server.runCommand("ride @p dismount");
				expect(context, mod, heard, DISMOUNT_CAMEL, "我从骆驼上下来了。");
				context.runOnClient(c -> {
					if (Voice.PORTABLE && heard.size() != 7) throw new AssertionError("Duplicate travel sounds " + heard);
					mod.selectLevel(LearningLevel.INTERMEDIATE);
					mod.selectPace(NarrationPace.DEFAULT.withGap(LearningLevel.INTERMEDIATE, 12));
				});
				server.runCommand("ride @p mount @e[type=horse,limit=1]");
				context.waitFor(c -> mod.caption.current() != null && mod.caption.current().action() == MOUNT_HORSE);
				server.runCommand("ride @p dismount");
				context.waitFor(c -> !mod.history.find(ActionLog.Filter.QUIET, "我从马上下来了").isEmpty(), 20);
				context.runOnClient(c -> {
					if (mod.caption.visible()) throw new AssertionError("Quiet dismount left the mount card on screen");
					if (mod.currentOrLatest().sentence().action() != DISMOUNT_HORSE)
						throw new AssertionError("The dismount should be available on Y");
					System.out.println("Verified quiet dismount retires the old card and preserves replay");
					mod.selectPace(NarrationPace.DEFAULT.withMode(NarrationPace.Mode.ON_DEMAND));
				});
				server.runCommand("execute at @p run summon minecraft:oak_chest_boat ~ ~ ~");
				server.runCommand("ride @p mount @e[type=minecraft:oak_chest_boat,limit=1]");
				context.waitFor(c -> !mod.history.find(ActionLog.Filter.QUIET, "我坐上了船").isEmpty());
				context.runOnClient(c -> {
					if (mod.caption.visible()) throw new AssertionError("On-demand boarding spoke");
				});
			} finally {
				context.runOnClient(c -> {
					c.options.keyUp.setDown(false);
					c.getSoundManager().removeListener(listener);
					mod.selectPace(pace);
					mod.selectLevel(level);
				});
			}
		}
	}
}
