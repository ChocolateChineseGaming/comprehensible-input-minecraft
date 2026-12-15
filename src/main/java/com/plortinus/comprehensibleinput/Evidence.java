package com.plortinus.comprehensibleinput;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class Evidence {
	private record Rule(String trigger, List<String> targets, List<String> tools) {}
	private record Match(Action action, Set<String> tools) {}
	private static final Map<String, Match> RULES = load();

	private static Map<String, Match> load() {
		var stream = Evidence.class.getResourceAsStream("/assets/comprehensible-input/language/evidence.json");
		var type = new TypeToken<Map<String, Rule>>() {};
		var matches = new HashMap<String, Match>();
		try (var reader = new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8)) {
			new Gson().fromJson(reader, type).forEach((name, rule) -> {
				var action = Action.valueOf(name.toUpperCase(Locale.ROOT));
				if (!Set.of("break", "eat", "drink", "water", "potion").contains(rule.trigger)
						|| action.generated || rule.targets.isEmpty()) throw new IllegalArgumentException(name);
				var tools = new HashSet<String>();
				if (rule.tools != null) rule.tools.forEach(tool -> tools.add("minecraft:" + tool));
				if (action == Action.CHOPPING && tools.isEmpty()) throw new IllegalArgumentException(name);
				var match = new Match(action, Set.copyOf(tools));
				for (String target : rule.targets) {
					String key = rule.trigger + "/minecraft:" + target;
					if (matches.put(key, match) != null) throw new IllegalArgumentException("Ambiguous rule " + key);
				}
			});
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		return Map.copyOf(matches);
	}

	public static Action match(String trigger, String target, String tool) {
		var rule = RULES.get(trigger + "/" + target);
		if (rule == null || (!rule.tools.isEmpty() && (tool == null || !rule.tools.contains(tool)))) return null;
		return rule.action;
	}
}
