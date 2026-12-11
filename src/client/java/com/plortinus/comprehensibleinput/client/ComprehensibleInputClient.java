package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.ChoppingSession;
import com.plortinus.comprehensibleinput.SystemVoices;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.slf4j.LoggerFactory;

public class ComprehensibleInputClient implements ClientModInitializer {
	static final Component CHOPPING = Component.literal("我在砍树。");
	List<Voice> voices = Voice.FALLBACK;
	Voice selectedVoice;
	private final Map<Voice, CompletableFuture<byte[]>> clips = new HashMap<>();
	private CompletableFuture<List<Voice>> discovery;
	private KeyMapping voiceKey;
	private SoundInstance voice;
	private final ChoppingSession session = new ChoppingSession();
	private LocalPlayer previousPlayer;

	@Override
	public void onInitializeClient() {
		refresh();
		voiceKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.comprehensible-input.voice", InputConstants.KEY_V, KeyMapping.Category.MISC));
		ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
	}

	void refresh() {
		discovery = Voice.discover();
	}

	boolean refreshing() {
		return discovery != null;
	}

	private void onTick(Minecraft client) {
		if (refreshing() && discovery.isDone()) {
			List<Voice> installed = discovery.join();
			discovery = null;
			voices = installed.isEmpty() ? Voice.FALLBACK : installed;
			clips.keySet().retainAll(voices);
			clips.values().removeIf(f -> f.isDone() && f.getNow(null) == null);
			if (selectedVoice == null || !voices.contains(selectedVoice)) {
				selectedVoice = Voice.load(voices);
			}
			prepare(selectedVoice);
		}
		while (voiceKey.consumeClick()) {
			if (client.player != null && client.gui.screen() == null && client.gui.overlay() == null) {
				client.gui.setScreen(new VoiceScreen(this));
			}
		}
		if (client.player != previousPlayer) {
			session.reset();
			previousPlayer = client.player;
		}
		if (client.player == null || client.level == null || client.gameMode == null
				|| client.isPaused() || client.gui.screen() != null || client.gui.overlay() != null) {
			session.reset();
			return;
		}

		boolean chopping = client.options.keyAttack.isDown() && client.gameMode.isDestroying()
				&& client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
				&& client.level.getBlockState(hit.getBlockPos()).is(BlockTags.OVERWORLD_NATURAL_LOGS);
		if (session.tick(chopping)) {
			client.gui.hud.setOverlayMessage(CHOPPING, false);
			if (selectedVoice != null && (voice == null || !client.getSoundManager().isActive(voice))) {
				// Never queue gameplay speech behind a slow synthesis request.
				byte[] clip = prepare(selectedVoice).getNow(null);
				if (clip != null) play(client, selectedVoice, clip);
			}
		}
	}

	CompletableFuture<byte[]> prepare(Voice choice) {
		return clips.computeIfAbsent(choice, v -> {
			if (v.bundledSound() != null) return CompletableFuture.completedFuture(new byte[0]);
			return CompletableFuture.supplyAsync(() -> {
				try {
					return SystemVoices.render(v.name(), CHOPPING.getString());
				} catch (Exception e) {
					LoggerFactory.getLogger(Voice.class).warn("Unable to prepare {}", v.name(), e);
					return null;
				}
			});
		});
	}

	void play(Minecraft client, Voice choice, byte[] clip) {
		var sounds = client.getSoundManager();
		if (voice != null) sounds.stop(voice);
		voice = new SpeechSound(choice, clip);
		sounds.play(voice);
	}
}
