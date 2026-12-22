package iti.iwish.client.features.contributions;

import com.sun.net.httpserver.HttpServer;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.auth.SessionUser;
import iti.iwish.client.common.http.ApiClient;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ContributionsApiTest {
    @Test
    void loadsFriendWishlistItemsAndSendsIdempotentContribution() throws Exception {
        AtomicReference<String> receivedAuth = new AtomicReference<>();
        AtomicReference<String> receivedKey = new AtomicReference<>();
        AtomicReference<String> receivedBody = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/friends/6/wishlist/items", exchange -> {
            receivedAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            String json = """
                {"items":[{"id":"3","wishlistId":"2","catalogItem":{"id":"2","name":"Demo backpack","imageUrl":"features/catalog/backpack.png"},"note":"Everyday","priority":5,"targetAmount":"800.00","fundedAmount":"200.00","remainingAmount":"600.00","currency":"EGP","status":"ACTIVE"}],"nextAfterId":null}
                """;
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.createContext("/api/friends/6/wishlist", exchange -> {
            String json = "{\"id\":\"2\",\"ownerId\":\"6\",\"title\":\"Rokaya's Wishlist\"}";
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.createContext("/api/contributions", exchange -> {
            receivedKey.set(exchange.getRequestHeaders().getFirst("Idempotency-Key"));
            receivedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String json = "{\"id\":\"10\",\"allocations\":[{\"contributionId\":\"15\",\"wishItemId\":\"3\",\"amount\":\"600.00\"}],\"completedWishItemIds\":[\"3\"]}";
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(201, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();

        String token = "a".repeat(43);
        try (ApiClient http = new ApiClient()) {
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            ClientSession session = new ClientSession(base);
            session.establish(base, token, Instant.now().plusSeconds(3600),
                    new SessionUser("5", "demo_youssef_2", "demo_youssef_2@example.test", "Youssef"));
            ContributionsApi api = new ContributionsApi(http, session);

            var list = api.getFriendWishlist("6").get(5, TimeUnit.SECONDS);
            assertEquals("Rokaya's Wishlist", list.title());

            var page = api.listFriendWishItems("6", null).get(5, TimeUnit.SECONDS);
            assertEquals(1, page.items().size());
            assertEquals("600.00", page.items().getFirst().remainingAmount());
            assertEquals("Bearer " + token, receivedAuth.get());

            var receipt = api.contribute(
                    List.of(new Contribution.AllocationRequest("3", "600.00")),
                    "idem-key-001"
            ).get(5, TimeUnit.SECONDS);
            assertEquals("10", receipt.id());
            assertEquals(List.of("3"), receipt.completedWishItemIds());
            assertEquals("idem-key-001", receivedKey.get());
            assertTrue(receivedBody.get().contains("\"wishItemId\":\"3\""));
            assertTrue(receivedBody.get().contains("\"amount\":\"600.00\""));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsInvalidAllocationInputsBeforeHttpCall() {
        try (ApiClient http = new ApiClient()) {
            ClientSession session = new ClientSession("http://127.0.0.1:1");
            session.establish("http://127.0.0.1:1", "b".repeat(43), Instant.now().plusSeconds(3600),
                    new SessionUser("5", "u", "u@example.test", "U"));
            ContributionsApi api = new ContributionsApi(http, session);

            assertThrows(IllegalArgumentException.class,
                    () -> api.contribute(List.of(), "idem-1"));
            assertThrows(IllegalArgumentException.class,
                    () -> api.contribute(List.of(new Contribution.AllocationRequest("3", "10")), "idem-1"));
            assertThrows(IllegalArgumentException.class,
                    () -> api.contribute(List.of(new Contribution.AllocationRequest("0", "10.00")), "idem-1"));
            assertThrows(IllegalArgumentException.class,
                    () -> api.contribute(List.of(new Contribution.AllocationRequest("3", "10.00")), "bad key!"));
        }
    }
}
