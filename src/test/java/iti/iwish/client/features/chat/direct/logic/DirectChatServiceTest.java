package iti.iwish.client.features.chat.direct.logic;

import com.sun.net.httpserver.HttpServer;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.auth.SessionUser;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.features.chat.direct.data.DirectChatApi;
import iti.iwish.client.features.chat.shared.data.ChatApi;
import iti.iwish.client.features.chat.shared.model.ChatUser;
import iti.iwish.client.features.chat.shared.model.Conversation;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DirectChatServiceTest {
    @Test
    void doubleClickSendsOneRequestAndTheGuardIsReleasedAfterwards() throws Exception {
        AtomicInteger requests = new AtomicInteger();
        AtomicReference<String> body = new AtomicReference<>();
        CountDownLatch answer = new CountDownLatch(1);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/", exchange -> {
            try (exchange) {
                requests.incrementAndGet();
                body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                answer.await(5, TimeUnit.SECONDS);
                byte[] bytes = "{\"id\":\"15\",\"kind\":\"DIRECT\",\"friend\":{\"id\":\"3\",\"username\":\"omar\",\"displayName\":\"Omar\"}}"
                        .getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(201, bytes.length);
                exchange.getResponseBody().write(bytes);
            } catch (InterruptedException stop) {
                Thread.currentThread().interrupt();
            }
        });
        server.start();
        try (ApiClient http = new ApiClient()) {
            String origin = "http://127.0.0.1:" + server.getAddress().getPort();
            ClientSession session = new ClientSession(origin);
            session.establish(origin, "a".repeat(43), Instant.now().plus(Duration.ofHours(1)),
                    new SessionUser("1", "you", "you@example.test", "You"));
            DirectChatService service = new DirectChatService(new DirectChatApi(new ChatApi(http, session)));
            ChatUser omar = new ChatUser("3", "omar", "Omar");

            CompletableFuture<Conversation> first = service.open(omar);
            assertNotNull(first);
            assertNull(service.open(omar), "second tap while waiting is ignored");
            answer.countDown();
            assertEquals(Conversation.direct("15", omar), first.get(5, TimeUnit.SECONDS));
            assertEquals(1, requests.get());
            assertEquals("{\"friendUserId\":\"3\"}", body.get());
            assertFalse(service.isOpening());
            assertNotNull(service.open(omar), "free again after the answer");
        } finally {
            server.stop(0);
        }
    }
}
