package iti.iwish.client.common.http;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ApiClientTest {
    @Test void sendsJsonAndExplicitSessionHeaders() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/test", e -> {
            String result = e.getRequestMethod() + "|" + e.getRequestHeaders().getFirst("Authorization")
                    + "|" + e.getRequestHeaders().getFirst("Idempotency-Key") + "|"
                    + new String(e.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] body = result.getBytes(StandardCharsets.UTF_8);
            e.sendResponseHeaders(201, body.length);
            e.getResponseBody().write(body);
            e.close();
        });
        server.start();
        try (var api = new ApiClient()) {
            String url = "http://127.0.0.1:" + server.getAddress().getPort();
            var response = api.request(url, "/api/test", "POST", "{\"text\":\"مرحبا\"}", "test-token", "retry-1")
                    .get(5, TimeUnit.SECONDS);
            assertEquals(201, response.statusCode());
            assertEquals("POST|Bearer test-token|retry-1|{\"text\":\"مرحبا\"}", response.body());
            assertTrue(api.get(url, "/api/test").get(5, TimeUnit.SECONDS).body().startsWith("GET|null|null|"));
            for (String path : new String[]{"https://other/api/", "//other/api/", "/api/../private", "/api/%2e%2e/private"}) {
                assertThrows(IllegalArgumentException.class, () -> api.get(url, path));
            }
        } finally { server.stop(0); }
    }
}
