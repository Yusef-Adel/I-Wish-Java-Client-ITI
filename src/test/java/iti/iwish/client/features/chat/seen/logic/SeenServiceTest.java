package iti.iwish.client.features.chat.seen.logic;

import com.sun.net.httpserver.HttpServer;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.auth.SessionUser;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.features.chat.seen.data.SeenApi;
import iti.iwish.client.features.chat.shared.data.ChatApi;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SeenServiceTest {
    private static final String OMAR = "{\"id\":\"3\",\"username\":\"omar\",\"displayName\":\"Omar\"}";
    private HttpServer server;
    private ApiClient http;
    private ChatApi chatApi;
    private final AtomicInteger requests = new AtomicInteger();
    private final AtomicReference<String> lastPath = new AtomicReference<>();
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String response = "{}";

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/", exchange -> {
            try (exchange) {
                requests.incrementAndGet();
                lastPath.set(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath());
                lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                if (status == 204) {
                    exchange.sendResponseHeaders(204, -1);
                    return;
                }
                byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        http = new ApiClient();
        String origin = "http://127.0.0.1:" + server.getAddress().getPort();
        ClientSession session = new ClientSession(origin);
        session.establish(origin, "a".repeat(43), Instant.now().plus(Duration.ofHours(1)),
                new SessionUser("1", "you", "you@example.test", "You"));
        chatApi = new ChatApi(http, session);
    }

    @AfterEach
    void stop() {
        http.close();
        server.stop(0);
    }

    @Test
    void asksAboutOneMessageAndStopsOnceSeen() throws Exception {
        SeenService seen = new SeenService(new SeenApi(chatApi));
        response = "{\"seenBy\":[],\"notSeenBy\":[" + OMAR + "]}";
        assertFalse(seen.checkMyLastMessage("15", "19").get(5, TimeUnit.SECONDS));
        assertEquals("GET /api/conversations/15/messages/19/seen", lastPath.get());

        response = "{\"seenBy\":[" + OMAR + "],\"notSeenBy\":[]}";
        assertTrue(seen.checkMyLastMessage("15", "19").get(5, TimeUnit.SECONDS));
        assertTrue(seen.isSeen("19"));
        assertNull(seen.checkMyLastMessage("15", "19"), "no more requests once seen");
        assertEquals(2, requests.get());

        seen.reset();
        assertFalse(seen.isSeen("19"));
    }

    @Test
    void anErrorCountsAsNotSeenYet() throws Exception {
        SeenService seen = new SeenService(new SeenApi(chatApi));
        status = 403;
        response = "{\"error\":{\"code\":\"FORBIDDEN\",\"message\":\"Only the sender.\"}}";
        assertFalse(seen.checkMyLastMessage("15", "19").get(5, TimeUnit.SECONDS));
        assertFalse(seen.isSeen("19"));
    }

    @Test
    void markReadPostsTheContractBodyAndExpects204() throws Exception {
        status = 204;
        chatApi.markRead("15", "19").get(5, TimeUnit.SECONDS);
        assertEquals("POST /api/conversations/15/read", lastPath.get());
        assertEquals("{\"lastReadMessageId\":\"19\"}", lastBody.get());
        assertThrows(IllegalArgumentException.class, () -> chatApi.markRead("15", "x"));
    }
}
