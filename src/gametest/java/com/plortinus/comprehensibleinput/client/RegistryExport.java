package com.plortinus.comprehensibleinput.client;

import com.google.gson.Gson;
import com.plortinus.comprehensibleinput.Action;
import com.plortinus.comprehensibleinput.Vocabulary;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

// Build input for tools/generate_vocabulary.py, generated only in the isolated client test.
final class RegistryExport {
	static void write() {
		var rows = new TreeMap<String, Map<String, String>>();
		BuiltInRegistries.BLOCK.forEach(block -> rows.put("block/" + BuiltInRegistries.BLOCK.getKey(block),
				Map.of("translation", block.getDescriptionId())));
		BuiltInRegistries.ITEM.forEach(item -> rows.put("item/" + BuiltInRegistries.ITEM.getKey(item),
				Map.of("translation", item.getDescriptionId(), "use", item.getDefaultInstance().getUseAnimation().name(),
						"block", item instanceof BlockItem b ? BuiltInRegistries.BLOCK.getKey(b.getBlock()).toString() : "")));
		BuiltInRegistries.ENTITY_TYPE.forEach(type -> rows.put("entity/" + BuiltInRegistries.ENTITY_TYPE.getKey(type),
				Map.of("translation", type.getDescriptionId(), "group", type.getCategory().getName())));
		try { Files.writeString(Path.of("objects-registry.json"), new Gson().toJson(rows)); } catch (IOException e) { throw new java.io.UncheckedIOException(e); }
		rows.keySet().removeIf(key -> !key.contains("/minecraft:"));
		var vocabulary = new Vocabulary();
		if (!rows.keySet().equals(vocabulary.keys())) {
			throw new AssertionError("Registry changed. Run tools/generate_vocabulary.py and rebuild.");
		}
		BuiltInRegistries.BLOCK.forEach(block -> {
			var id = BuiltInRegistries.BLOCK.getKey(block);
			if (!id.getNamespace().equals("minecraft")) return;
			boolean handOperated = block instanceof DoorBlock door && door.type().canOpenByHand()
					|| block instanceof TrapDoorBlock && block != Blocks.IRON_TRAPDOOR || block instanceof FenceGateBlock;
			for (var action : new Action[]{Action.OPEN_DOOR, Action.CLOSE_DOOR}) {
				if (handOperated != vocabulary.supports(new Vocabulary.Event(action, "block/" + id, 1)))
					throw new AssertionError("Door classification mismatch for " + id);
			}
		});
		Blocks.COPPER_CHEST.zipUnwaxedWaxed((bare, waxed) -> {
			for (var chest : java.util.List.of(bare, waxed)) {
				var id = BuiltInRegistries.BLOCK.getKey(chest);
				if (!vocabulary.supports(new Vocabulary.Event(Action.OPEN, "block/" + id, 1)))
					throw new AssertionError("Missing copper chest " + id);
			}
		});
		BuiltInRegistries.ENTITY_TYPE.forEach(type -> {
			var id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
			if (id.getNamespace().equals("minecraft") && DefaultAttributes.hasSupplier(type)
					!= vocabulary.supports(new Vocabulary.Event(Action.ATTACK, "entity/" + id, 1))) {
				throw new AssertionError("Attack target list mismatch for " + id);
			}
		});
	}
}
