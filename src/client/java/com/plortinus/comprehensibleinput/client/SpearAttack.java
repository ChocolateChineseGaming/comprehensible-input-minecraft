package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** One server jab or one tick of a braced spear, including every target along its path. */
public final class SpearAttack {
	private static final ScopedValue<SpearAttack> CURRENT = ScopedValue.newInstance();
	private final ServerPlayer player;
	private final String weapon;
	private final List<Event> results = new ArrayList<>();

	private SpearAttack(ServerPlayer player, ItemStack stack) {
		this.player = player;
		weapon = "item/" + BuiltInRegistries.ITEM.getKey(stack.getItem());
	}

	public static boolean spear(ItemStack stack) {
		if (!stack.is(ItemTags.SPEARS)) return false;
		var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
		return id.getNamespace().equals("minecraft") && id.getPath().endsWith("_spear");
	}

	public static void observe(LivingEntity user, EquipmentSlot slot, boolean jab, Runnable attack) {
		if (!(user instanceof ServerPlayer player) || player.isSpectator() || !spear(player.getItemBySlot(slot))) {
			attack.run();
			return;
		}
		var strike = new SpearAttack(player, player.getItemBySlot(slot));
		if (jab) strike.results.add(new Event(Action.SPEAR_JAB, strike.weapon, 1));
		ScopedValue.where(CURRENT, strike).run(attack);
		// Submit once, after vanilla has finished. The client must never see a jab
		// on one tick and its hit on the next, even when one sweep hits several mobs.
		if (!strike.results.isEmpty()) ObjectEvents.confirmedSpear(player, List.copyOf(strike.results));
	}

	public static boolean active(ServerPlayer player) {
		return CURRENT.isBound() && CURRENT.get().player == player;
	}

	public static void hit(ServerPlayer player, LivingEntity target) {
		if (active(player)) CURRENT.get().results.add(new Event(Action.SPEAR_HIT,
				"entity/" + BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()), 1, false, CURRENT.get().weapon));
	}

	public static void defeat(ServerPlayer player, Event defeat) {
		if (active(player)) CURRENT.get().results.add(defeat);
		else ObjectEvents.confirmed(player, defeat);
	}
}
