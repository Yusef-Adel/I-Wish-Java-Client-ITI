package iti.iwish.client.features.home;

import com.sun.net.httpserver.HttpServer;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.auth.SessionUser;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.http.ApiException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HomeApiTest {
    @Test void readsDashboardWithEncodedQueryAndSession() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var query = new AtomicReference<String>(); var auth = new AtomicReference<String>();
        server.createContext("/api/me/home", exchange -> {
            query.set(exchange.getRequestURI().getRawQuery());
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            String body = """
                    {"displayName":"Sara","wishCount":2,"upcomingBirthdayCount":1,"giftsInProgressCount":1,
                    "birthdays":[{"id":"3","displayName":"Omar","daysUntil":5}],
                    "giftsInProgress":[{"wishItemId":"7","name":"Camera","recipientId":"3","recipientName":"Omar","imageUrl":null,"fundedAmount":"25.00","targetAmount":"100.00","currency":"EGP"}],
                    "recentActivity":[{"kind":"GIFT_RECEIVED","text":"Your gift is ready","createdAt":"2026-12-21T12:00:00Z","giftId":"9"}],
                    "searchResults":[{"kind":"FRIEND","id":"3","label":"Omar","detail":"omar"}]}
                    """;
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length); exchange.getResponseBody().write(bytes); exchange.close();
        });
        server.start();
        try (var http = new ApiClient()) {
            String origin = "http://127.0.0.1:" + server.getAddress().getPort();
            var session = new ClientSession(origin); var api = new HomeApi(http, session);
            assertThrows(ApiException.class, () -> api.get(""));
            session.establish(origin, "a".repeat(43), Instant.now().plusSeconds(600),
                    new SessionUser("1", "sara", "sara@example.test", "Sara"));
            Home home = api.get("  Omar & friends  ").get(5, TimeUnit.SECONDS);
            assertEquals("q=Omar+%26+friends", query.get());
            assertEquals("Bearer " + "a".repeat(43), auth.get());
            assertEquals(2, home.wishCount());
            assertEquals("25.00", home.giftsInProgress().get(0).fundedAmount());
            assertEquals("9", home.recentActivity().get(0).giftId());
            assertThrows(IllegalArgumentException.class, () -> api.get("x".repeat(81)));
        } finally { server.stop(0); }
    }
}
