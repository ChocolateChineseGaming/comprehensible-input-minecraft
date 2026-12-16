package com.plortinus.comprehensibleinput.client;

import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;

import static com.plortinus.comprehensibleinput.Action.*;

public final class FishingGameTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksDownload();
			try (var game = new SurvivalSession(context, world.getServer()::runCommand)) {
				game.run("fill -6 165 1 6 169 23 stone");
				game.run("fill -5 166 2 5 169 22 water");
				game.run("tp @p 0.5 170 0.5 0 34");
				game.held("fishing_rod[enchantments={lure:3}]");
				// Listen to the same splash as the player. A genuine bite can still yield junk.
				var bites = new AtomicInteger();
				var splash = BuiltInRegistries.SOUND_EVENT.getKey(SoundEvents.FISHING_BOBBER_SPLASH);
				SoundEventListener listener = (sound, event, range, relative) -> {
					if (sound.getIdentifier().equals(splash)) bites.incrementAndGet();
				};
				context.runOnClient(c -> c.getSoundManager().addListener(listener));
				try {
					long caught = game.count(CATCH_FISH);
					for (int cast = 0; cast < 6 && game.count(CATCH_FISH) == caught; cast++) {
						int before = bites.get();
						game.use();
						context.waitFor(c -> c.player.fishing != null && c.player.fishing.isInWater(), 100);
						context.waitFor(c -> bites.get() > before, 900);
						game.unchanged(CATCH_FISH, caught);
						game.use();
						context.waitFor(c -> c.player.fishing == null);
						context.waitTicks(5);
					}
					game.expect(CATCH_FISH, "我钓到鱼了。");
					game.unchanged(CATCH_FISH, caught + 1);
				} finally {
					context.runOnClient(c -> c.getSoundManager().removeListener(listener));
				}
			}
		}
	}
}
