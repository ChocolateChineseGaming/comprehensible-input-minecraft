package com.plortinus.comprehensibleinput;

import com.google.gson.Gson;
import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static com.plortinus.comprehensibleinput.Action.*;

public final class VoicePack {
	private record Selection(String blocks, String items, String craft, String entities, String craftStacks, String counted) {}
	private final Map<String, Sentence> lines = new LinkedHashMap<>();
	private final Vocabulary vocabulary;

	public VoicePack(SentenceLibrary library, Vocabulary vocabulary) {
		this.vocabulary = vocabulary;
		library.actions().values().forEach(group -> group.forEach(this::add));
		String path = "/assets/comprehensible-input/language/survival.json";
		Selection selection;
		try (var reader = new InputStreamReader(Objects.requireNonNull(VoicePack.class.getResourceAsStream(path)), StandardCharsets.UTF_8)) {
			selection = new Gson().fromJson(reader, Selection.class);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		for (var key : selection.blocks.split(" ")) {
			String block = "block/minecraft:" + key;
			for (Action action : List.of(BREAK_BLOCK, PLACE, OPEN, LOOK)) variants(new Event(action, block, 1));
		}
		for (var key : selection.items.split(" ")) {
			String item = "item/minecraft:" + key;
			for (Action action : List.of(PICKUP, HOLD, DROP, EAT, FINISH_EATING)) variants(new Event(action, item, 1));
			variants(new Event(PICKUP, item, 2));
		}
		for (var key : selection.craft.split(" ")) variants(new Event(CRAFT, "item/minecraft:" + key, 1));
		// All outputs above one share the same spoken wording for a craft event.
		for (var key : selection.craftStacks.split(" ")) variants(new Event(CRAFT, "item/minecraft:" + key, 2));
		for (var key : selection.counted.split(" ")) {
			for (int n = 1; n <= 3; n++) variants(new Event(HAVE, "item/minecraft:" + key, n));
		}
		for (var key : selection.entities.split(" ")) variants(new Event(LOOK, "entity/minecraft:" + key, 1));
		vocabulary.gearEvents().forEach(this::variants);
		for (int hour = 0; hour < 24; hour++) add(new Environment(hour * 60, null, null, null).clock());
	}

	private void variants(Event event) {
		if (!vocabulary.keys().contains(event.object())) throw new IllegalArgumentException("Unknown pack object " + event.object());
		if (!vocabulary.supports(event)) return;
		for (int i = 0; i < vocabulary.variantCount(event); i++) add(vocabulary.render(event, i));
	}

	private void add(Sentence sentence) {
		lines.putIfAbsent(sentence.chinese(), sentence);
	}

	public int size() { return lines.size(); }

	public List<Sentence> lines(boolean bundledCore) {
		return lines.values().stream().filter(line -> !bundledCore || line.action().generated).toList();
	}
}
