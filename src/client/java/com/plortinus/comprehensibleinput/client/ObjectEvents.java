package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.LearningLevel;
import com.plortinus.comprehensibleinput.Vocabulary;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

// Each confirmed occurrence owns its context, even when two packets carry identical items.
public final class ObjectEvents {
	private record Pending(Event event, Event weapon) {
		Event resolve(Vocabulary vocabulary) {
			if (event.action() == Action.ATTACK) return vocabulary.attack(weapon, event);
			return vocabulary.supports(event) ? event : null;
		}
	}
	private static final ArrayDeque<Pending> pending = new ArrayDeque<>();
	// Most facts need no object. Keep the actual stack's identity when it changes the words.
	private static final LinkedHashMap<Action, Event> facts = new LinkedHashMap<>();
	private static final List<Event> related = new ArrayList<>();
	private static LocalPlayer jumper;
	private static double takeoff;

	public static void jump(LocalPlayer player) {
		jumper = player;
		takeoff = player.getY();
	}

	// Consumed on this tick only. A blocked jump, a fall or a held key cannot count as a takeoff.
	static boolean pollJump(LocalPlayer player) {
		boolean jumped = player != null && jumper == player && player.getY() > takeoff && !player.onGround();
		jumper = null;
		return jumped;
	}

	public static void submit(Event event) {
		if (event != null) pending.addLast(new Pending(event, null));
	}

	public static void attack(Event weapon, Event target) {
		if (target != null) pending.addLast(new Pending(target, weapon));
	}

	// The integrated server can confirm results that a remote client can only predict.
	public static void confirmed(ServerPlayer player, Event event) {
		if (event != null) local(player, () -> submit(event));
	}

	public static void fact(Action action) {
		if (action != null) facts.putLast(action, null);
	}

	public static void confirmed(ServerPlayer player, Action action) {
		confirmedFact(player, action, null);
	}

	public static void confirmedFact(ServerPlayer player, Action action, Event source) {
		if (action != null) local(player, () -> {
			var previous = facts.putLast(action, source);
			if (previous != null) related.add(previous);
		});
	}

	static void confirmedSpear(ServerPlayer player, List<Event> results) {
		local(player, () -> {
			// A single thrust may also kill, or reach several different targets.
			// Keep every result in history without queueing a string of captions.
			var primary = results.stream().filter(e -> e.action() == Action.SPEAR_HIT)
					.findFirst().orElse(results.getFirst());
			for (var result : results) {
				if (result == primary && result.action() == Action.DEFEAT) submit(result);
				else if (result == primary && !facts.containsKey(result.action())) facts.putLast(result.action(), result);
				else related.add(result);
			}
		});
	}

	static Map<Action, Event> takeFacts(Consumer<Event> historyOnly) {
		related.forEach(historyOnly);
		related.clear();
		if (facts.isEmpty()) return Map.of();
		var result = new LinkedHashMap<>(facts);
		facts.clear();
		return result;
	}

	static void removedBlock(ServerPlayer player, BlockState before, Supplier<LearningLevel> level) {
		String object = "block/" + BuiltInRegistries.BLOCK.getKey(before.getBlock());
		Action plant = Vocabulary.removedPlant(object, before.getBlock() instanceof CropBlock crop && crop.isMaxAge(before));
		if (plant != null) {
			// Read client settings on the client thread. Grass and crop prompts stay beginner-only.
			local(player, () -> {
				var current = level.get();
				if (current == LearningLevel.BEGINNER || current == LearningLevel.INTERMEDIATE && plant == Action.PICK_FLOWER)
					submit(new Event(plant, object, 1));
			});
		} else {
			var action = Vocabulary.finishedBlock(object);
			if (action != null) confirmed(player, new Event(action, object, 1));
		}
	}

	private static void local(ServerPlayer player, Runnable accepted) {
		if (player.isSpectator()) return;
		var server = player.level().getServer();
		var uuid = player.getUUID();
		var client = Minecraft.getInstance();
		client.execute(() -> {
			if (client.getSingleplayerServer() == server && client.player != null
					&& client.player.isAlive() && client.player.getUUID().equals(uuid)) accepted.run();
		});
	}

	static Event takeMenu() {
		for (var it = pending.iterator(); it.hasNext();) {
			var event = it.next().event();
			if (!event.action().inMenu()) continue;
			it.remove();
			return event;
		}
		return null;
	}

	// A paused screen or a manual lookup must not accumulate a speech backlog.
	static void keepLatest(Vocabulary vocabulary, Consumer<Event> historyOnly) {
		while (pending.size() > 1) {
			var earlier = pending.removeFirst().resolve(vocabulary);
			if (earlier != null) historyOnly.accept(earlier);
		}
	}

	static void clear() {
		clearFacts();
		pending.clear();
	}

	static void clearFacts() {
		facts.clear();
		related.clear();
	}

	static List<Event> poll(Vocabulary vocabulary, boolean follow, Consumer<Event> historyOnly) {
		if (pending.isEmpty()) return List.of();
		var events = new ArrayList<Event>(pending.size());
		int primary = -1, pickup = -1;
		boolean dropped = false;
		while (!pending.isEmpty()) {
			var event = pending.removeFirst().resolve(vocabulary);
			if (event == null) continue;
			// Only the first drop in a burst can be spoken. In Follow mode keep one
			// incidental pickup as a fallback if the direct action is already known.
			if (follow && event.action() == Action.PICKUP) pickup = events.size();
			else if (event.action() != Action.DROP || !dropped) primary = events.size();
			if (event.action() == Action.DROP) dropped = true;
			events.add(event);
		}
		for (int i = 0; i < events.size(); i++)
			if (i != primary && i != pickup) historyOnly.accept(events.get(i));
		if (primary < 0) return pickup < 0 ? List.of() : List.of(events.get(pickup));
		return pickup < 0 ? List.of(events.get(primary)) : List.of(events.get(primary), events.get(pickup));
	}

	// Candidate for local voice preparation only. A pickup is still confirmed
	// exclusively by PickupMixin and may involve a different number of items.
	static Event nearbyDrop(Minecraft client) {
		var player = client.player;
		ItemEntity closest = null;
		double distance = 36;
		for (var drop : client.level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(6, 2, 6))) {
			double d = player.distanceToSqr(drop);
			if (drop.isAlive() && d < distance) {
				closest = drop;
				distance = d;
			}
		}
		if (closest == null) return null;
		var stack = closest.getItem();
		return item(Action.PICKUP, stack, stack.getCount());
	}

	public static Event item(Action action, ItemStack stack, int count) {
		if (stack.isEmpty() || count < 1) return null;
		boolean water = false;
		if (stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION)) {
			var contents = stack.get(DataComponents.POTION_CONTENTS);
			if (contents == null || contents.potion().isEmpty()) return null;
			water = contents.is(Potions.WATER);
		}
		return new Event(action, "item/" + BuiltInRegistries.ITEM.getKey(stack.getItem()), count, water);
	}

	public static Event crafted(ItemStack output, CraftingContainer grid) {
		var event = item(Action.CRAFT, output, output.getCount());
		if (event == null || event.count() != 1 || !output.is(ItemTags.PICKAXES)) return event;
		var material = switch (event.object()) {
			case "item/minecraft:wooden_pickaxe" -> ItemTags.WOODEN_TOOL_MATERIALS;
			case "item/minecraft:stone_pickaxe" -> ItemTags.STONE_TOOL_MATERIALS;
			case "item/minecraft:copper_pickaxe" -> ItemTags.COPPER_TOOL_MATERIALS;
			case "item/minecraft:iron_pickaxe" -> ItemTags.IRON_TOOL_MATERIALS;
			case "item/minecraft:golden_pickaxe" -> ItemTags.GOLD_TOOL_MATERIALS;
			case "item/minecraft:diamond_pickaxe" -> ItemTags.DIAMOND_TOOL_MATERIALS;
			default -> null;
		};
		if (material == null) return event;
		int head = 0, handle = 0;
		for (var input : grid.getItems()) {
			if (input.isEmpty()) continue;
			if (input.is(Items.STICK)) handle++;
			else if (input.is(material)) head++;
			else return event;
		}
		// Mention the material only when the grid confirms both head and handle.
		return head == 3 && handle == 2 ? event.withCraftMaterial() : event;
	}

	static Event inventory(Inventory inventory, ItemStack held) {
		var selected = item(Action.HAVE, held, 1);
		if (selected == null) return null;
		int count = 0;
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			var stack = inventory.getItem(i);
			if (stack.is(held.getItem()) && selected.equals(item(Action.HAVE, stack, 1))) count += stack.getCount();
		}
		return item(Action.HAVE, held, count);
	}

	public static Event block(Action action, BlockState state) {
		if (state.isAir()) return null;
		// Breaking a cluster removes every candle together. One hit on turtle eggs
		// removes just one egg, and a candle cake is a separate block.
		int count = action == Action.BREAK_BLOCK && state.getBlock() instanceof CandleBlock
				? state.getValue(CandleBlock.CANDLES) : 1;
		return new Event(action, "block/" + BuiltInRegistries.BLOCK.getKey(state.getBlock()), count);
	}

	static Event pointedObject(Minecraft client) {
		// Vanilla picking skips loose item entities. Trace only up to the nearest
		// solid hit or living target so an item behind it cannot win.
		var eye = client.player.getEyePosition();
		double reach = client.player.blockInteractionRange();
		var hit = client.hitResult;
		if (hit != null && hit.getType() != HitResult.Type.MISS)
			reach = Math.min(reach, eye.distanceTo(hit.getLocation()));
		var end = eye.add(client.player.getLookAngle().scale(reach));
		ItemEntity nearest = null;
		double distance = reach * reach;
		for (var drop : client.level.getEntitiesOfClass(ItemEntity.class,
				new net.minecraft.world.phys.AABB(eye, end).inflate(.2))) {
			if (!drop.isAlive() || drop.isInvisible()) continue;
			var point = drop.getBoundingBox().inflate(.04).clip(eye, end);
			if (point.isPresent() && point.get().distanceToSqr(eye) < distance) {
				distance = point.get().distanceToSqr(eye);
				nearest = drop;
			}
		}
		return nearest == null ? target(client) : item(Action.LOOK, nearest.getItem(), 1);
	}

	private static Event target(Minecraft client) {
		if (client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
			return block(Action.LOOK, client.level.getBlockState(hit.getBlockPos()));
		}
		if (client.hitResult instanceof EntityHitResult hit) {
			if (hit.getEntity() instanceof ItemEntity item) return item(Action.LOOK, item.getItem(), item.getItem().getCount());
			return new Event(Action.LOOK, "entity/" + BuiltInRegistries.ENTITY_TYPE.getKey(hit.getEntity().getType()), 1);
		}
		return null;
	}
}
