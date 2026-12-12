package com.plortinus.comprehensibleinput;

import com.google.gson.*;
import java.io.IOException;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

public final class AnkiConnect {
	public static final String DECK = "Minecraft::Mandarin";
	public static final String MODEL = "Minecraft Mandarin v1";
	private static final List<String> FIELDS = List.of("SentenceKey", "Chinese", "Pinyin", "Annotated", "English", "Audio", "Action");
	private static final Gson JSON = new Gson();
	private static final String CSS = """
			.card { font-family: system-ui, sans-serif; text-align:center; font-size:21px; padding:24px; }
			.zh { font-size:40px; line-height:2; margin-bottom:12px; }
			ruby { margin:0 .12em; } rt { font-size:18px; color:#915600; }
			.nightMode rt { color:#ffda8b; }
			""";
	public record Deck(String id, String name) {}
	public record Setup(String profile, List<Deck> decks) {}
	public record Target(String profile, Deck deck, String modelId) {}
	public static final class Problem extends IOException {
		public final String code;
		public Problem(String code) { super(code); this.code = code; }
	}

	private final URI endpoint;
	private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
			.proxy(HttpClient.Builder.NO_PROXY).connectTimeout(Duration.ofSeconds(2)).build();
	private String session;
	private int sequence;

	public AnkiConnect() { this(8765); }

	AnkiConnect(int port) {
		endpoint = URI.create("http://127.0.0.1:" + port + "/api/v1");
	}

	private JsonElement call(String method, Map<String, ?> args) throws IOException, InterruptedException {
		var params = JSON.toJsonTree(args).getAsJsonObject();
		if (session != null && !method.equals("operations.get")) params.addProperty("session", session);
		int id = ++sequence;
		String body = JSON.toJson(Map.of("jsonrpc", "2.0", "id", id, "method", method, "params", params));
		var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(5))
				.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
		String key = System.getenv("ANKICONNECT_API_KEY");
		if (key != null && !key.isBlank() && endpoint.getPort() == 8765) request.header("Authorization", "Bearer " + key);
		var response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
		if (response.statusCode() == 401 || response.statusCode() == 403) throw new Problem("auth");
		if (response.statusCode() != 200) throw new Problem("unsupported");
		var reply = JsonParser.parseString(response.body()).getAsJsonObject();
		if (!reply.has("jsonrpc") || !reply.has("id") || reply.get("id").getAsInt() != id) throw new Problem("unsupported");
		if (reply.has("error")) throw new Problem("rejected");
		return reply.get("result");
	}

	private JsonObject object(String method, Map<String, ?> params) throws IOException, InterruptedException {
		return call(method, params).getAsJsonObject();
	}

	private String connect() throws IOException, InterruptedException {
		session = null;
		var collection = object("collection.get", Map.of());
		session = collection.get("session").getAsString();
		return collection.get("profile").getAsString();
	}

	private List<Deck> decks() throws IOException, InterruptedException {
		var decks = new ArrayList<Deck>();
		for (var item : call("decks.list", Map.of()).getAsJsonArray()) {
			if (item.getAsJsonObject().get("kind").getAsString().equals("normal")) decks.add(JSON.fromJson(item, Deck.class));
		}
		return decks;
	}

	public Setup inspect() throws IOException, InterruptedException {
		session = null;
		var required = new HashSet<>(List.of("collection.get", "decks.list", "decks.create", "noteTypes.list",
				"noteTypes.get", "noteTypes.create", "notes.validate", "notes.create", "media.store", "operations.get"));
		for (var item : object("api.describe", Map.of()).getAsJsonArray("methods")) {
			var m = item.getAsJsonObject();
			if (m.get("available").getAsBoolean()) required.remove(m.get("name").getAsString());
		}
		if (!required.isEmpty()) throw new Problem("unsupported");
		String profile = connect();
		var choices = decks();
		if (choices.stream().noneMatch(d -> d.name.equals(DECK))) choices.addFirst(new Deck(null, DECK));
		return new Setup(profile, List.copyOf(choices));
	}

	private JsonObject model(String id) throws IOException, InterruptedException {
		return object("noteTypes.get", Map.of("noteType", Map.of("id", id)));
	}

	private void checkModel(JsonObject type) throws Problem {
		var fields = new ArrayList<String>();
		for (var f : type.getAsJsonArray("fields")) fields.add(f.getAsJsonObject().get("name").getAsString());
		var templates = type.getAsJsonArray("templates");
		if (!FIELDS.equals(fields) || !type.get("name").getAsString().equals(MODEL)
				|| !type.get("kind").getAsString().equals("normal") || templates.size() != 1
				|| templates.get(0).getAsJsonObject().has("deck")
				&& !templates.get(0).getAsJsonObject().get("deck").isJsonNull()) throw new Problem("schema");
	}

	public Target configure(String profile, Deck deck) throws IOException, InterruptedException {
		if (!connect().equals(profile)) throw new Problem("profile");
		var current = decks();
		if (deck.id != null && !current.contains(deck)) throw new Problem("destination");
		JsonObject type = null;
		for (var item : call("noteTypes.list", Map.of()).getAsJsonArray()) {
			var summary = item.getAsJsonObject();
			if (MODEL.equals(summary.get("name").getAsString())) type = model(summary.get("id").getAsString());
		}
		if (type == null) {
			var template = Map.of("name", "Recognition",
					"questionHtml", "<div class='zh' lang='zh-Hans'>{{Chinese}}</div>{{Audio}}",
					"answerHtml", "<div class='zh' lang='zh-Hans'>{{Annotated}}</div><div>{{English}}</div>{{Audio}}");
			type = object("noteTypes.create", Map.of("name", MODEL, "css", CSS, "sortField", "Chinese",
					"fields", FIELDS.stream().map(name -> Map.of("name", name)).toList(), "templates", List.of(template)));
		}
		checkModel(type);
		if (deck.id == null) {
			deck = JSON.fromJson(object("decks.create", Map.of("name", DECK)), Deck.class);
		}
		return new Target(profile, deck, type.get("id").getAsString());
	}

	private String store(AnkiCard.Audio audio) throws IOException, InterruptedException {
		var op = object("media.store", Map.of("filename", audio.filename(), "source", Map.of("data", audio.base64())));
		long limit = System.nanoTime() + Duration.ofSeconds(10).toNanos();
		while (System.nanoTime() < limit) {
			var result = object("operations.get", Map.of("operationId", op.get("operationId")));
			switch (result.get("state").getAsString()) {
				case "succeeded" -> {
					String name = result.getAsJsonObject("result").get("filename").getAsString();
					if (!name.matches("[a-zA-Z0-9._ -]+")) throw new Problem("audio");
					return name;
				}
				case "queued", "running" -> Thread.sleep(100);
				default -> throw new Problem("audio");
			}
		}
		throw new Problem("offline");
	}

	// Anki compares the first field across the entire note type, including cards moved to another deck.
	public boolean export(Target target, AnkiCard card) throws IOException, InterruptedException {
		if (!connect().equals(target.profile)) throw new Problem("profile");
		if (!decks().contains(target.deck)) throw new Problem("destination");
		checkModel(model(target.modelId));
		var fields = card.fields();
		var note = Map.of("noteType", Map.of("id", target.modelId), "deck", Map.of("id", target.deck.id),
				"fields", fields, "tags", List.of("minecraft", "lang::zh", "action::" + card.sentence().action().key()),
				"duplicates", Map.of("allow", false, "scope", "collection"));
		var validation = object("notes.validate", Map.of("note", note));
		int matches = validation.getAsJsonArray("duplicateNoteIds").size();
		if (matches == 1) return false;
		if (matches > 1 || !validation.get("valid").getAsBoolean()) throw new Problem("conflict");
		if (card.audio() != null) fields.put("Audio", "[sound:" + store(card.audio()) + "]");
		else if (!card.voice().isEmpty()) throw new Problem("audio");
		if (!object("notes.create", note).has("noteId")) throw new Problem("rejected");
		return true;
	}
}
