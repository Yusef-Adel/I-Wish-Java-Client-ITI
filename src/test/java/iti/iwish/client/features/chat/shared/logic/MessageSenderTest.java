package iti.iwish.client.features.chat.shared.logic;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.auth.SessionUser;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.features.chat.shared.data.ChatApi;
import iti.iwish.client.features.chat.shared.data.OutboxFile;
import iti.iwish.client.features.chat.shared.model.Message;
import iti.iwish.client.features.chat.shared.model.PendingMessage;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/** The outbox sender against a small fake server that saves by clientMessageId like the real one. */
class MessageSenderTest {
    @TempDir Path folder;
    private HttpServer server;
    private ApiClient http;
    private ClientSession session;
    private final List<String> savedBodies = new CopyOnWriteArrayList<>();
    private final Map<String, String> byClientId = new ConcurrentHashMap<>();
    private final AtomicInteger requests = new AtomicInteger();
    /** When set, every request answers this status instead of saving. */
    private volatile int forcedStatus;
    private final LinkedBlockingQueue<Runnable> uiThread = new LinkedBlockingQueue<>();

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/", this::handle);
        server.start();
        http = new ApiClient();
        String origin = "http://127.0.0.1:" + server.getAddress().getPort();
        session = new ClientSession(origin);
        session.establish(origin, "a".repeat(43), Instant.now().plus(Duration.ofHours(1)),
                new SessionUser("1", "you", "you@example.test", "You"));
    }

    @AfterEach
    void stop() {
        http.close();
        server.stop(0);
    }

    @Test
    void sendsInOrderOneAtATimeAndEmptiesTheOutbox() throws Exception {
        OutboxFile file = new OutboxFile(folder.resolve("outbox.json"));
        MessageSender sender = sender(file);
        Recorder recorder = new Recorder();
        sender.addListener(recorder);
        sender.enqueue("15", "one");
        sender.enqueue("15", "two");
        sender.enqueue("15", "three");

        sender.tick();
        sender.tick(); // ignored: one request at a time
        runUiUntil(() -> recorder.sent.size() == 3);

        assertEquals(List.of("one", "two", "three"), savedBodies);
        assertEquals(List.of("one", "two", "three"), recorder.sent);
        assertEquals(3, requests.get());
        assertTrue(file.load().isEmpty());
    }

    @Test
    void offlineKeepsTheMessageAndRetriesWithTheSameIdWithoutDuplicates() throws Exception {
        OutboxFile file = new OutboxFile(folder.resolve("outbox.json"));
        int port = server.getAddress().getPort();
        server.stop(0); // server down
        MessageSender sender = sender(file);
        PendingMessage pending = sender.enqueue("15", "while offline");
        sender.tick();
        runUiUntil(() -> !sender.isSending());
        assertEquals(pending, sender.queue().head(), "still waiting after a network failure");
        assertEquals(1, file.load().size());

        // Server back on the same port; the first attempt is replayed twice to prove the ID is reused.
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/api/", this::handle);
        server.start();
        Recorder recorder = new Recorder();
        sender.addListener(recorder);
        sender.tick();
        runUiUntil(() -> recorder.sent.size() == 1);
        new ChatApi(http, session).send("15", pending.clientMessageId(), pending.body()).get(5, TimeUnit.SECONDS);
        assertEquals(List.of("while offline"), savedBodies);
        assertTrue(sender.queue().isEmpty());
    }

    @Test
    void refusedMessagesAreDroppedAndReportedAsNotSent() throws Exception {
        MessageSender sender = sender(new OutboxFile(folder.resolve("outbox.json")));
        Recorder recorder = new Recorder();
        sender.addListener(recorder);
        forcedStatus = 403;
        sender.enqueue("15", "after unfriend");
        sender.tick();
        runUiUntil(() -> recorder.failed.size() == 1);
        assertTrue(sender.queue().isEmpty());
        assertEquals("This conversation isn't available. You may no longer be friends.", recorder.reasons.get(0));
    }

    @Test
    void signOutStopsSendingAndKeepsTheOutbox() throws Exception {
        OutboxFile file = new OutboxFile(folder.resolve("outbox.json"));
        MessageSender sender = sender(file);
        sender.enqueue("15", "later");
        forcedStatus = 401;
        sender.tick();
        runUiUntil(() -> !sender.isSending());
        assertEquals(1, file.load().size(), "kept for the next sign-in");
        forcedStatus = 0;
        sender.tick();
        Thread.sleep(200);
        assertEquals(1, requests.get(), "a stopped sender sends nothing");
    }

    /** Saves by clientMessageId like the real server: 201 new, 200 the same message again. */
    private void handle(com.sun.net.httpserver.HttpExchange exchange) throws java.io.IOException {
        try (exchange) {
            requests.incrementAndGet();
            JsonObject body = JsonParser.parseString(new String(exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8)).getAsJsonObject();
            int status = forcedStatus;
            String json;
            if (status != 0) {
                json = "{\"error\":{\"code\":\"X\",\"message\":\"Refused.\"}}";
            } else {
                String clientId = body.get("clientMessageId").getAsString();
                String text = body.get("body").getAsString();
                boolean isNew = byClientId.putIfAbsent(clientId, text) == null;
                if (isNew) savedBodies.add(text);
                status = isNew ? 201 : 200;
                json = "{\"id\":\"" + (savedBodies.indexOf(text) + 1) + "\",\"conversationId\":\"15\","
                        + "\"sender\":{\"id\":\"1\",\"username\":\"you\",\"displayName\":\"You\"},"
                        + "\"body\":\"" + text + "\",\"createdAt\":\"2026-12-21T10:00:00Z\"}";
            }
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
    }

    private MessageSender sender(OutboxFile file) {
        return new MessageSender(new ChatApi(http, session), new OutgoingMessageQueue(file), uiThread::add);
    }

    /** Runs queued UI work on this test thread until the condition holds. */
    private void runUiUntil(java.util.function.BooleanSupplier done) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!done.getAsBoolean()) {
            Runnable work = uiThread.poll(100, TimeUnit.MILLISECONDS);
            if (work != null) work.run();
            if (System.nanoTime() > deadline) fail("Timed out");
        }
    }

    private static final class Recorder implements MessageSender.Listener {
        final List<String> sent = new CopyOnWriteArrayList<>();
        final List<String> failed = new CopyOnWriteArrayList<>();
        final List<String> reasons = new CopyOnWriteArrayList<>();

        @Override public void sent(PendingMessage pending, Message saved) { sent.add(saved.body()); }

        @Override public void failed(PendingMessage pending, Throwable error) {
            failed.add(pending.body());
            reasons.add(ChatErrors.message(error));
        }
    }
}
