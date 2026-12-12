package com.plortinus.comprehensibleinput.client;

import com.google.gson.Gson;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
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
		if (!rows.keySet().equals(new com.plortinus.comprehensibleinput.Vocabulary().keys())) {
			throw new AssertionError("Registry changed. Run tools/generate_vocabulary.py and rebuild.");
		}
	}
}
