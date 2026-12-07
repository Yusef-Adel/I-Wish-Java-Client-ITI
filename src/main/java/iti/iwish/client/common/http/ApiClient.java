package iti.iwish.client.common.http;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

/** Shared HTTP configuration; feature API classes own their endpoints. */
public class ApiClient implements AutoCloseable {
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3)).build();

    public CompletableFuture<HttpResponse<String>> get(String serverUrl, String path) {
        return request(serverUrl, path, "GET", null, null, null);
    }

    /** Pass the session token explicitly for its server origin; never persist it or put it in a URL. */
    public CompletableFuture<HttpResponse<String>> request(String serverUrl, String path, String method,
            String json, String bearerToken, String idempotencyKey) {
        URI base = URI.create(serverUrl.trim());
        if (!("http".equalsIgnoreCase(base.getScheme()) || "https".equalsIgnoreCase(base.getScheme())) || base.getHost() == null
                || base.getUserInfo() != null || base.getQuery() != null
                || base.getFragment() != null
                || !(base.getPath().isEmpty() || base.getPath().equals("/"))) {
            throw new IllegalArgumentException("Enter a server address such as http://localhost:9000");
        }
        URI relative = URI.create(path);
        if (!path.startsWith("/api/") || relative.isAbsolute() || relative.getRawAuthority() != null
                || relative.getFragment() != null || path.contains("..") || path.contains("%")) {
            throw new IllegalArgumentException("Use a server-relative /api/ path with unescaped segments.");
        }
        HttpRequest.Builder request = HttpRequest.newBuilder(base.resolve(relative))
                .timeout(Duration.ofSeconds(10)).header("Accept", "application/json");
        if (bearerToken != null) request.header("Authorization", "Bearer " + bearerToken);
        if (idempotencyKey != null) request.header("Idempotency-Key", idempotencyKey);
        if (json != null) request.header("Content-Type", "application/json; charset=utf-8");
        request.method(method, json == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
        return http.sendAsync(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    @Override
    public void close() {
        http.shutdownNow();
    }
}
