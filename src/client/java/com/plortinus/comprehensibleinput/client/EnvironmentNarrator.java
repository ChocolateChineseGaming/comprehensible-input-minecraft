package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.Environment;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.LoggerFactory;

final class EnvironmentNarrator {
	private static final Path MUTED = FabricLoader.getInstance().getConfigDir()
			.resolve("comprehensible-input/environment-muted.txt");
	private final Environment.Tracker tracker = new Environment.Tracker();
	private Level level;
	private int ticks;
	private boolean automatic = !Files.exists(MUTED);

	boolean automatic() { return automatic; }

	boolean toggle() {
		try {
			if (automatic) {
				Files.createDirectories(MUTED.getParent());
				Files.writeString(MUTED, "muted");
			} else Files.deleteIfExists(MUTED);
			automatic = !automatic;
			reset();
			return true;
		} catch (IOException e) {
			LoggerFactory.getLogger(EnvironmentNarrator.class).warn("Unable to save narration preference", e);
			return false;
		}
	}

	void reset() {
		level = null;
		tracker.reset();
		ticks = 0;
	}

	Action tick(Minecraft client, boolean available) {
		if (!automatic) return null;
		if (level != client.level) {
			reset();
			level = client.level;
		}
		if (ticks++ % 20 != 0) return null;
		return tracker.observe(read(client), available);
	}

	static Environment read(Minecraft client) {
		var player = client.player;
		var world = client.level;
		boolean survival = player.isAlive() && !player.isCreative() && !player.isSpectator();
		int minute = -1;
		Action weather = null;
		if (world.dimension().equals(Level.OVERWORLD)) {
			if (!world.dimensionType().hasFixedTime()) minute = Environment.minuteOfDay(world.getOverworldClockTime());
			var pos = player.blockPosition();
			if (world.canHaveWeather() && world.isLoaded(pos)) {
				// Sample outside in the same column, including when the player is under a roof.
				var surface = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, pos);
				var outside = pos.getY() > surface.getY() ? pos : surface;
				weather = switch (world.precipitationAt(outside)) {
					case NONE -> Action.WEATHER_DRY;
					case RAIN -> world.isThundering() ? Action.WEATHER_STORM : Action.WEATHER_RAIN;
					case SNOW -> Action.WEATHER_SNOW;
				};
			}
		}
		return new Environment(minute, weather,
				survival ? Environment.health(player.getHealth(), player.getMaxHealth()) : null,
				survival ? Environment.food(player.getFoodData().getFoodLevel()) : null);
	}
}
