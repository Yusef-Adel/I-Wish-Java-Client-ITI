package iti.iwish.client.features.chat.shared.data;

import com.sun.net.httpserver.HttpServer;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.auth.SessionUser;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.http.ApiException;
import iti.iwish.client.features.chat.shared.model.ChatPage;
import iti.iwish.client.features.chat.shared.model.ChatUser;
import iti.iwish.client.features.chat.shared.model.Conversation;
import iti.iwish.client.features.chat.shared.model.Message;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Contract mapping without JavaFX: a local JDK HttpServer plays the chat server. */
class ChatApiTest {
    private HttpServer server;
    private ApiClient http;
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final AtomicReference<String> requestBody = new AtomicReference<>();
    private final AtomicReference<String> query = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String responseBody = "{}";

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/", exchange -> {
            try (exchange) {
                authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                query.set(exchange.getRequestURI().getRawQuery());
                requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        http = new ApiClient();
    }

    @AfterEach
    void stop() {
        http.close();
        server.stop(0);
    }

    private static final String TOKEN = "a".repeat(43);
    private ClientSession session;

    /** A signed-in session for the fixture server, or a signed-out one when token is null. */
    private ChatApi api(String token) {
        String origin = "http://127.0.0.1:" + server.getAddress().getPort();
        session = new ClientSession(origin);
        if (token != null) {
            session.establish(origin, token, Instant.now().plus(Duration.ofHours(1)), new SessionUser("1", "you", "you@example.test", "You"));
        }
        return new ChatApi(http, session);
    }

    @Test
    void listsBothKindsWithBearerAndCursor() throws Exception {
        responseBody = """
                {"items":[{"id":"15","kind":"DIRECT","friend":{"id":"3","username":"omar","displayName":"Omar"}},
                          {"id":"16","kind":"SECRET","wishItemId":"12"}],"nextAfterId":"16","extra":true}""";
        ChatPage<Conversation> page = api(TOKEN).conversations("9").get(5, TimeUnit.SECONDS);
        assertEquals(2, page.items().size());
        assertEquals(Conversation.direct("15", new ChatUser("3", "omar", "Omar")), page.items().get(0));
        assertEquals(Conversation.secret("16", "12"), page.items().get(1));
        assertEquals("Gift item #12", page.items().get(1).title());
        assertEquals("16", page.nextAfterId());
        assertEquals("Bearer " + TOKEN, authorization.get());
        assertEquals("afterId=9", query.get());
    }

    @Test
    void mapsMessagesAndSendsContractBody() throws Exception {
        responseBody = """
                {"id":"19","conversationId":"15","sender":{"id":"2","username":"sara","displayName":"Sara"},
                 "body":"Shall we get this one?","createdAt":"2026-12-07T19:00:00Z"}""";
        status = 201;
        Message sent = api(TOKEN).send("15", "client-1", "  Shall we get this one?  ").get(5, TimeUnit.SECONDS);
        assertEquals("19", sent.id());
        assertEquals("Sara", sent.sender().displayName());
        assertEquals("2026-12-07T19:00:00Z", sent.createdAt().toString());
        assertEquals("{\"clientMessageId\":\"client-1\",\"body\":\"Shall we get this one?\"}", requestBody.get());
    }

    @Test
    void surfacesContractErrorsAndHidesUnexpectedBodies() {
        status = 409;
        responseBody = "{\"error\":{\"code\":\"IDEMPOTENCY_CONFLICT\",\"message\":\"Different text for that ID.\"}}";
        ApiException conflict = failure(() -> api(TOKEN).send("15", "client-1", "hi").get(5, TimeUnit.SECONDS));
        assertEquals("IDEMPOTENCY_CONFLICT", conflict.code());
        assertEquals("Different text for that ID.", conflict.getMessage());

        status = 502;
        responseBody = "<html>proxy secret</html>";
        ApiException unexpected = failure(() -> api(TOKEN).messages("15", null).get(5, TimeUnit.SECONDS));
        assertEquals("UNEXPECTED_RESPONSE", unexpected.code());
        assertFalse(unexpected.getMessage().contains("secret"));
    }

    @Test
    void validatesBeforeSending() {
        assertThrows(IllegalArgumentException.class, () -> ChatApi.normalizeBody("   "));
        assertThrows(IllegalArgumentException.class, () -> ChatApi.normalizeBody("\u00A0\u200B"), "nothing visible");
        assertThrows(IllegalArgumentException.class, () -> ChatApi.normalizeBody("x".repeat(2001)));
        assertEquals(2000, ChatApi.normalizeBody("😀".repeat(2000)).codePointCount(0, 4000));
        assertThrows(IllegalArgumentException.class, () -> api(TOKEN).messages("../1", null));
        assertThrows(IllegalArgumentException.class, () -> api(TOKEN).send("15", "bad id!", "hi"));
        ApiException signedOut = failure(() -> api(null).conversations(null).get(5, TimeUnit.SECONDS));
        assertEquals(401, signedOut.status());
        assertNull(authorization.get(), "No request should be sent without a session");
    }

    @Test
    void unauthorizedResponseSignsTheUserOut() {
        status = 401;
        responseBody = "{\"error\":{\"code\":\"UNAUTHENTICATED\",\"message\":\"Sign in again to continue.\"}}";
        ChatApi api = api(TOKEN);
        ExecutionException error = assertThrows(ExecutionException.class, () -> api.conversations(null).get(5, TimeUnit.SECONDS));
        // The session was cleared, so the app returns to login instead of showing a stale screen.
        assertTrue(session.snapshot().isEmpty());
        assertInstanceOf(java.util.concurrent.CancellationException.class, error.getCause());
    }

    private static ApiException failure(org.junit.jupiter.api.function.ThrowingSupplier<?> call) {
        ExecutionException error = assertThrows(ExecutionException.class, call::get);
        return assertInstanceOf(ApiException.class, error.getCause());
    }
}
