package iti.iwish.client.features.connection;

import com.sun.net.httpserver.HttpServer;
import iti.iwish.client.common.http.ApiClient;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConnectionApiTest {
    @Test
    void mapsHealthAndUnexpectedResponsesWithoutJavaFx() throws Exception {
        AtomicReference<String> body = new AtomicReference<>("{\"status\":\"ok\"}");
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/health", exchange -> {
            try (exchange) {
                byte[] bytes = body.get().getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        try (ApiClient http = new ApiClient()) {
            ConnectionApi api = new ConnectionApi(http);
            String origin = "http://127.0.0.1:" + server.getAddress().getPort();
            assertTrue(api.check(origin).get(5, TimeUnit.SECONDS).connected());
            body.set("<html>Another application</html>");
            assertFalse(api.check(origin).get(5, TimeUnit.SECONDS).connected());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void mapsReadyAndMalformedDatabaseResponses() throws Exception {
        AtomicReference<String> body = new AtomicReference<>("{\"status\":\"ready\",\"schemaVersion\":1}");
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/ready", exchange -> {
            try (exchange) {
                byte[] bytes = body.get().getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        try (ApiClient http = new ApiClient()) {
            ConnectionApi api = new ConnectionApi(http);
            String origin = "http://127.0.0.1:" + server.getAddress().getPort();
            assertTrue(api.checkDatabase(origin).get(5, TimeUnit.SECONDS).connected());
            for (String malformed : new String[]{"<html>proxy</html>", "null", "{}", "{\"status\":[],\"schemaVersion\":1}"}) {
                body.set(malformed);
                assertFalse(api.checkDatabase(origin).get(5, TimeUnit.SECONDS).connected());
            }
        } finally { server.stop(0); }
    }

    @Test
    void rejectsInvalidServerOriginsBeforeSending() {
        try (ApiClient http = new ApiClient()) {
            ConnectionApi api = new ConnectionApi(http);
            for (String origin : new String[]{"not-a-url", "ftp://localhost:9000",
                    "http://user:password@localhost:9000", "http://localhost:9000/path"}) {
                assertThrows(IllegalArgumentException.class, () -> api.check(origin));
            }
        }
    }
}
