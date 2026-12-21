package iti.iwish.client.features.friends;

import com.sun.net.httpserver.HttpServer;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.auth.SessionUser;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.http.ApiException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FriendsApiTest {
    @Test void mapsCountdownForFriendsAndSearchAndToleratesMissingOrNull() throws Exception {
        var body = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/", exchange -> {
            byte[] bytes = body.get().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        try (var http = new ApiClient()) {
            String origin = "http://127.0.0.1:" + server.getAddress().getPort();
            var session = new ClientSession(origin);
            session.establish(origin, "a".repeat(43), Instant.now().plusSeconds(600),
                    new SessionUser("1", "sara", "sara@example.test", "Sara"));
            var api = new FriendsApi(http, session);

            body.set("{\"items\":[{\"id\":\"9\",\"friend\":{\"id\":\"2\",\"username\":\"omar\",\"displayName\":\"Omar\",\"daysUntilBirthday\":366}},{\"id\":\"10\",\"friend\":{\"id\":\"3\",\"username\":\"noor\",\"displayName\":\"Noor\",\"birthDate\":\"2000-01-01\"}}],\"nextAfterId\":null,\"totalCount\":2}");
            var friends = api.listFriends(0, 20, "").get(5, TimeUnit.SECONDS).items();
            assertEquals(366, friends.get(0).friend().daysUntilBirthday());
            assertNull(friends.get(1).friend().daysUntilBirthday());

            body.set("[{\"user\":{\"id\":\"4\",\"username\":\"lee\",\"displayName\":\"Lee\",\"daysUntilBirthday\":null},\"relationshipStatus\":\"NONE\"},{\"user\":{\"id\":\"5\",\"username\":\"may\",\"displayName\":\"May\"},\"relationshipStatus\":\"NONE\"}]");
            var users = api.searchUsers("m").get(5, TimeUnit.SECONDS);
            assertNull(users.get(0).user().daysUntilBirthday());
            assertNull(users.get(1).user().daysUntilBirthday());
        } finally {
            server.stop(0);
        }
    }

    @Test void rejectsMalformedCountdownInBothFriendAndSearchResponses() throws Exception {
        var body = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/", exchange -> {
            byte[] bytes = body.get().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        try (var http = new ApiClient()) {
            String origin = "http://127.0.0.1:" + server.getAddress().getPort();
            var session = new ClientSession(origin);
            session.establish(origin, "b".repeat(43), Instant.now().plusSeconds(600),
                    new SessionUser("1", "sara", "sara@example.test", "Sara"));
            var api = new FriendsApi(http, session);
            for (String invalid : new String[]{"\"3\"", "1.5", "-1", "367"}) {
                body.set("{\"items\":[{\"id\":\"9\",\"friend\":{\"id\":\"2\",\"username\":\"omar\",\"displayName\":\"Omar\",\"daysUntilBirthday\":" + invalid + "}}],\"nextAfterId\":null,\"totalCount\":1}");
                var friendsFailure = assertThrows(ExecutionException.class,
                        () -> api.listFriends(0, 20, "").get(5, TimeUnit.SECONDS));
                assertInstanceOf(ApiException.class, friendsFailure.getCause());
                assertEquals("UNEXPECTED_RESPONSE", ((ApiException) friendsFailure.getCause()).code());

                body.set("[{\"user\":{\"id\":\"2\",\"username\":\"omar\",\"displayName\":\"Omar\",\"daysUntilBirthday\":" + invalid + "},\"relationshipStatus\":\"NONE\"}]");
                var searchFailure = assertThrows(ExecutionException.class,
                        () -> api.searchUsers("omar").get(5, TimeUnit.SECONDS));
                assertInstanceOf(ApiException.class, searchFailure.getCause());
                assertEquals("UNEXPECTED_RESPONSE", ((ApiException) searchFailure.getCause()).code());
            }
        } finally {
            server.stop(0);
        }
    }
}
