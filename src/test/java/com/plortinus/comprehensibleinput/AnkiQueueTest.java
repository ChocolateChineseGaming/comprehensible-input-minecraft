package com.plortinus.comprehensibleinput;

import com.google.gson.*;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class AnkiQueueTest {
	private static final Gson JSON = new Gson();
	private final List<String> calls = new CopyOnWriteArrayList<>();
	private final AnkiCard card = new AnkiCard(SentenceLibrary.load().actions().get(Action.CHOPPING).get(2), "Yun", "", null);
	@TempDir Path temp;
	private HttpServer server;
	private AnkiQueue queue;
	private volatile String profile = "Test";
	private volatile boolean lostResponse, offline, created;
	private volatile JsonObject fields;

	@BeforeEach
	void start() throws Exception {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/api/v1", exchange -> {
			try (exchange) {
				var request = JsonParser.parseString(new String(exchange.getRequestBody().readAllBytes())).getAsJsonObject();
				String method = request.get("method").getAsString();
				calls.add(method);
				if (offline) return;
				var params = request.getAsJsonObject("params");
				if (!Set.of("api.describe", "collection.get", "operations.get").contains(method)
						&& !params.get("session").getAsString().equals("pinned")) return;
				Object result = respond(method, params);
				if (lostResponse && method.equals("notes.create")) return;
				byte[] body = JSON.toJson(Map.of("jsonrpc", "2.0", "id", request.get("id"), "result", result)).getBytes();
				exchange.sendResponseHeaders(200, body.length);
				exchange.getResponseBody().write(body);
			}
		});
		server.start();
		restart();
	}

	private Object respond(String method, JsonObject params) {
		return switch (method) {
			case "api.describe" -> Map.of("methods", List.of("collection.get", "decks.list", "decks.create",
					"noteTypes.list", "noteTypes.get", "noteTypes.create", "notes.validate", "notes.create",
					"media.store", "operations.get").stream().map(m -> Map.of("name", m, "available", true)).toList());
			case "collection.get" -> Map.of("profile", profile, "session", "pinned");
			case "decks.list" -> List.of(Map.of("name", "Default", "kind", "normal", "id", "1"),
					Map.of("name", "Filtered", "kind", "filtered", "id", "2"));
			case "noteTypes.list" -> List.of(Map.of("name", AnkiConnect.MODEL, "id", "3"));
			case "noteTypes.get" -> Map.of("id", "3", "name", AnkiConnect.MODEL, "kind", "normal",
					"fields", List.of("SentenceKey", "Chinese", "Pinyin", "Annotated", "English", "Audio", "Action")
							.stream().map(f -> Map.of("name", f)).toList(), "templates", List.of(Map.of("name", "Recognition")));
			case "notes.validate" -> Map.of("valid", !created, "duplicateNoteIds", created ? List.of("4") : List.of());
			case "media.store" -> Map.of("operationId", "a");
			case "operations.get" -> Map.of("state", "succeeded", "result", Map.of("filename", "actual.ogg"));
			case "notes.create" -> {
				fields = params.getAsJsonObject("fields");
				created = true;
				yield Map.of("noteId", "4");
			}
			default -> throw new AssertionError(method);
		};
	}

	@AfterEach void stop() { server.stop(0); }

	private void restart() {
		queue = new AnkiQueue(temp.resolve("anki.json"), new AnkiConnect(server.getAddress().getPort()));
	}

	private void await(String expected) throws Exception {
		for (int i = 0; i < 600 && queue.busy(); i++) Thread.sleep(10);
		assertFalse(queue.busy());
		assertEquals(expected, queue.message(), calls.toString());
	}

	private void configure() throws Exception {
		assertTrue(calls.isEmpty());
		queue.inspect();
		await("connected");
		assertEquals(List.of("api.describe", "collection.get", "decks.list"), calls);
		var setup = queue.setup();
		assertEquals(2, setup.decks().size());
		queue.configure(setup, setup.decks().getLast());
		await("ready");
	}

	@Test void generatedCardCanBeSavedWithoutSystemSpeech() throws Exception {
		configure();
		var line = new Vocabulary().render(new Vocabulary.Event(Action.HAVE, "item/minecraft:apple", 3), 0);
		queue.enqueue(new AnkiCard(line, "", null, null), null);
		await("added");
		assertFalse(calls.contains("media.store"));
		assertEquals("", fields.get("Audio").getAsString());
		assertEquals("have", fields.get("Action").getAsString());
		assertEquals("我有三个苹果。", fields.get("Chinese").getAsString());
		assertTrue(fields.get("Annotated").getAsString().contains("三<rt>sān</rt>"));
	}

	@Test void exportUsesTheSavedSystemRecordingEvenWithoutAnInstalledVoice() throws Exception {
		var cache = new SpeechCache(temp.resolve("speech"));
		var line = new Vocabulary().render(new Vocabulary.Event(Action.PICKUP, "item/minecraft:diamond", 1), 0);
		cache.write("Test voice", line.chinese(), new byte[22050]);
		var speech = new OfflineSpeech(cache, (voice, text) -> { throw new AssertionError("Cache was bypassed"); });
		queue = new AnkiQueue(temp.resolve("anki.json"), new AnkiConnect(server.getAddress().getPort()), speech);
		configure();
		queue.enqueue(new AnkiCard(line, "Test voice", null, null), null);
		await("added");
		assertEquals(1, Collections.frequency(calls, "media.store"));
		assertEquals(line.chinese(), fields.get("Chinese").getAsString());
	}

	@Test void lostReplyDoesNotDuplicateNoteOrMedia() throws Exception {
		configure();
		lostResponse = true;
		queue.enqueue(card, null);
		await("offline");
		assertEquals("minecraft:zh:axe_log_2", fields.get("SentenceKey").getAsString());
		assertEquals("[sound:actual.ogg]", fields.get("Audio").getAsString());
		assertTrue(fields.get("Annotated").getAsString().contains("<ruby>砍<rt>kǎn</rt></ruby>"));
		restart();
		assertNotNull(queue.state().pending().getFirst().audio());
		queue.retry(queue.state().pending().getFirst());
		await("exists");
		assertEquals(1, Collections.frequency(calls, "notes.create"));
		assertEquals(1, Collections.frequency(calls, "media.store"));
		assertTrue(queue.state().pending().isEmpty());
	}

	@Test void offlineSaveSurvivesRestartAndNeverCrossesProfiles() throws Exception {
		configure();
		offline = true;
		queue.enqueue(card, null);
		await("offline");
		restart();
		var item = queue.state().pending().getFirst();
		offline = false;
		profile = "Other";
		queue.retry(item);
		await("profile");
		assertFalse(calls.contains("media.store"));
		profile = "Test";
		queue.retry(item);
		await("added");
		assertTrue(queue.saved(card.sentence().id()));
		restart();
		assertTrue(queue.state().pending().isEmpty());
	}

	@Test void disablingAndDiscardingNeverContactAnki() throws Exception {
		configure();
		offline = true;
		queue.enqueue(card, null);
		await("offline");
		calls.clear();
		queue.enable(false);
		await("disabled");
		restart();
		var item = queue.state().pending().getFirst();
		queue.retry(item);
		await("disabled");
		queue.discard(item);
		await("discarded");
		assertTrue(calls.isEmpty());
		assertTrue(queue.state().pending().isEmpty());
	}

	@Test void corruptedQueueIsPreserved() throws Exception {
		Files.writeString(temp.resolve("anki.json"), "invalid");
		restart();
		queue.inspect();
		await("disk");
		assertTrue(calls.isEmpty());
		assertEquals("invalid", Files.readString(temp.resolve("anki.json")));
	}
}
