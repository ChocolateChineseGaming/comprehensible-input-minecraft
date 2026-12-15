package com.plortinus.comprehensibleinput.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.Environment;
import java.util.EnumMap;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

final class EnvironmentKeys {
	private enum Reading {
		CLOCK, WEATHER, HEALTH, FOOD, DAYPART;

		Action action(Environment now) {
			return switch (this) {
				case CLOCK -> now.period() == null ? null : Action.CLOCK;
				case WEATHER -> now.weather();
				case HEALTH -> now.health();
				case FOOD -> now.food();
				case DAYPART -> now.period();
			};
		}

		String key() { return name().toLowerCase(java.util.Locale.ROOT); }
	}

	private static final Reading[] ORDER = Reading.values();
	private final EnumMap<Reading, KeyMapping> direct = new EnumMap<>(Reading.class);
	private KeyMapping cycle;
	private KeyMapping learning;
	private KeyMapping repeat;
	private int next;
	private int remaining;

	void register() {
		var category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("comprehensible-input", "mandarin"));
		learning = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.comprehensible-input.learning",
				InputConstants.KEY_K, category));
		repeat = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.comprehensible-input.repeat",
				InputConstants.KEY_Y, category));
		cycle = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.comprehensible-input.cycle",
				InputConstants.KEY_J, category));
		for (var reading : ORDER) {
			direct.put(reading, KeyMappingHelper.registerKeyMapping(new KeyMapping("key.comprehensible-input." + reading.key(),
					InputConstants.UNKNOWN.getValue(), category)));
		}
	}

	private static boolean pressed(KeyMapping key) {
		boolean clicked = false;
		while (key.consumeClick()) clicked = true;
		return clicked;
	}

	void reset() {
		next = remaining = 0;
		pressed(cycle);
		pressed(learning);
		pressed(repeat);
		direct.values().forEach(EnvironmentKeys::pressed);
	}

	Component repeatKey() { return repeat.getTranslatedKeyMessage(); }
	Component cycleKey() { return cycle.getTranslatedKeyMessage(); }

	private int available(Environment now, int start) {
		for (int offset = 0; offset < ORDER.length; offset++) {
			int index = (start + offset) % ORDER.length;
			if (ORDER[index].action(now) != null) return index;
		}
		return -1;
	}

	boolean handle(Minecraft client, ComprehensibleInputClient mod) {
		if (pressed(learning)) {
			client.gui.setScreen(new LearningScreen(mod, null));
			return true;
		}
		if (pressed(repeat)) {
			if (!mod.repeatReading()) client.player.sendOverlayMessage(Component.translatable("comprehensible-input.noRecent"));
			return true;
		}
		if (remaining > 0 && --remaining == 0) next = 0;
		boolean cycling = pressed(cycle);
		Reading chosen = null;
		for (var reading : ORDER) if (pressed(direct.get(reading))) chosen = reading;
		if (!cycling && chosen == null) return false;

		var now = EnvironmentNarrator.read(client);
		int index = chosen == null ? available(now, next) : chosen.ordinal();
		Action action = index < 0 ? null : ORDER[index].action(now);
		if (action == null) {
			client.player.sendOverlayMessage(Component.translatable("comprehensible-input.unavailable"));
			return false;
		}
		mod.requestReading(action == Action.CLOCK ? mod.remember(now.clock()) : mod.remember(action));
		if (cycling) {
			next = available(now, index + 1);
			remaining = 160;
			if (next != index) client.player.sendOverlayMessage(Component.translatable("comprehensible-input.nextReading",
					cycle.getTranslatedKeyMessage(), Component.translatable("comprehensible-input." + ORDER[next].key())));
		}
		return true;
	}
}
