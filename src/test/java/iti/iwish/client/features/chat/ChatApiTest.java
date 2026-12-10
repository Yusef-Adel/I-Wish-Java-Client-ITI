package iti.iwish.client.features.chat;

import com.sun.net.httpserver.HttpServer;
import iti.iwish.client.common.http.ApiClient;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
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

    private ChatApi api(String token) {
        return new ChatApi(http, () -> "http://127.0.0.1:" + server.getAddress().getPort(), () -> token);
    }

    @Test
    void listsOnlyDirectConversationsWithBearerAndCursor() throws Exception {
        responseBody = """
                {"items":[{"id":"15","kind":"DIRECT","friend":{"id":"3","username":"omar","displayName":"Omar"}},
                          {"id":"16","kind":"SECRET","wishItemId":"12"}],"nextAfterId":"16","extra":true}""";
        ChatPage<Conversation> page = api("abc").conversations("9").get(5, TimeUnit.SECONDS);
        assertEquals(1, page.items().size());
        assertEquals(new Conversation("15", new ChatUser("3", "omar", "Omar")), page.items().get(0));
        assertEquals("16", page.nextAfterId());
        assertEquals("Bearer abc", authorization.get());
        assertEquals("afterId=9", query.get());
    }

    @Test
    void mapsMessagesAndSendsContractBody() throws Exception {
        responseBody = """
                {"id":"19","conversationId":"15","sender":{"id":"2","username":"sara","displayName":"Sara"},
                 "body":"Shall we get this one?","createdAt":"2026-12-07T19:00:00Z"}""";
        status = 201;
        Message sent = api("abc").send("15", "client-1", "  Shall we get this one?  ").get(5, TimeUnit.SECONDS);
        assertEquals("19", sent.id());
        assertEquals("Sara", sent.sender().displayName());
        assertEquals("2026-12-07T19:00:00Z", sent.createdAt().toString());
        assertEquals("{\"clientMessageId\":\"client-1\",\"body\":\"Shall we get this one?\"}", requestBody.get());
    }

    @Test
    void surfacesContractErrorsAndHidesUnexpectedBodies() {
        status = 409;
        responseBody = "{\"error\":{\"code\":\"IDEMPOTENCY_CONFLICT\",\"message\":\"Different text for that ID.\"}}";
        ChatApiException conflict = failure(() -> api("abc").send("15", "client-1", "hi").get(5, TimeUnit.SECONDS));
        assertEquals("IDEMPOTENCY_CONFLICT", conflict.code());
        assertEquals("Different text for that ID.", conflict.getMessage());

        status = 502;
        responseBody = "<html>proxy secret</html>";
        ChatApiException unexpected = failure(() -> api("abc").messages("15", null).get(5, TimeUnit.SECONDS));
        assertEquals("UNEXPECTED_RESPONSE", unexpected.code());
        assertFalse(unexpected.getMessage().contains("secret"));
    }

    @Test
    void validatesBeforeSending() {
        assertThrows(IllegalArgumentException.class, () -> ChatApi.normalizeBody("   "));
        assertThrows(IllegalArgumentException.class, () -> ChatApi.normalizeBody("x".repeat(2001)));
        assertEquals(2000, ChatApi.normalizeBody("😀".repeat(2000)).codePointCount(0, 4000));
        assertThrows(IllegalArgumentException.class, () -> api("abc").messages("../1", null));
        assertThrows(IllegalArgumentException.class, () -> api("abc").send("15", "bad id!", "hi"));
        ChatApiException signedOut = failure(() -> api(null).conversations(null).get(5, TimeUnit.SECONDS));
        assertEquals(401, signedOut.status());
        assertNull(authorization.get(), "No request should be sent without a session");
    }

    private static ChatApiException failure(org.junit.jupiter.api.function.ThrowingSupplier<?> call) {
        ExecutionException error = assertThrows(ExecutionException.class, call::get);
        return assertInstanceOf(ChatApiException.class, error.getCause());
    }
}
