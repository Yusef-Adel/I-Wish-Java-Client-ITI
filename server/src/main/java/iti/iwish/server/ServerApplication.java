package iti.iwish.server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ServerApplication {
    public static void main(String[] args) throws Exception {
        String host = System.getProperty("iwish.http.host",
                System.getenv().getOrDefault("IWISH_HTTP_HOST", "127.0.0.1"));
        int port = Integer.parseInt(System.getProperty("iwish.http.port",
                System.getenv().getOrDefault("IWISH_HTTP_PORT", "9000")));
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("HTTP port must be between 1 and 65535.");
        }
        HttpServer server = createServer(new InetSocketAddress(host, port));
        Runtime.getRuntime().addShutdownHook(new Thread(() -> stopServer(server)));
        server.start();
        System.out.println("i-Wish HTTP server listening on " + host + ":" + port);
        System.out.println("GET /api/health - press Ctrl+C to stop.");
        // Keep Maven exec:java attached while the HTTP server runs.
        new CountDownLatch(1).await();
    }

    public static HttpServer createServer(InetSocketAddress address) throws IOException {
        HttpServer server = HttpServer.create(address, 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", exchange -> {
            if (!exchange.getRequestURI().getPath().equals("/api/health")) {
                sendJson(exchange, 404, "{\"error\":\"Not found\"}");
            } else if (!exchange.getRequestMethod().equals("GET")) {
                exchange.getResponseHeaders().set("Allow", "GET");
                sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            } else {
                sendJson(exchange, 200, "{\"status\":\"ok\"}");
            }
        });
        return server;
    }

    private static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        try (exchange) {
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            boolean head = exchange.getRequestMethod().equals("HEAD");
            exchange.sendResponseHeaders(status, head ? -1 : bytes.length);
            if (!head) exchange.getResponseBody().write(bytes);
        }
    }

    public static void stopServer(HttpServer server) {
        server.stop(0);
        ((ExecutorService) server.getExecutor()).shutdownNow();
    }
}
