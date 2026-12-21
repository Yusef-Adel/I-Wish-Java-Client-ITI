package iti.iwish.client.common.http;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;

/** Shared HTTP configuration; feature API classes own their endpoints. */
public class ApiClient implements AutoCloseable {
    public static final long MAX_VIDEO_BYTES = 20L * 1024 * 1024;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();

    public CompletableFuture<HttpResponse<String>> get(String serverUrl, String path) {
        return request(serverUrl, path, "GET", null, null, null);
    }

    /** Pass the session token explicitly for its server origin; never persist it or put it in a URL. */
    public CompletableFuture<HttpResponse<String>> request(String serverUrl, String path, String method,
            String json, String bearerToken, String idempotencyKey) {
        HttpRequest.Builder request = requestBuilder(serverUrl, path, bearerToken, Duration.ofSeconds(10))
                .header("Accept", "application/json");
        if (idempotencyKey != null) request.header("Idempotency-Key", idempotencyKey);
        if (json != null) request.header("Content-Type", "application/json; charset=utf-8");
        request.method(method, json == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
        return http.sendAsync(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    public CompletableFuture<HttpResponse<String>> upload(String serverUrl, String path, Path mp4,
            String bearerToken) {
        HttpRequest.Builder request = requestBuilder(serverUrl, path, bearerToken, Duration.ofSeconds(60))
                .header("Accept", "application/json").header("Content-Type", "video/mp4");
        try {
            long size = Files.size(mp4);
            if (!Files.isRegularFile(mp4) || size < 1 || size > MAX_VIDEO_BYTES) {
                throw new IllegalArgumentException("Choose an MP4 file between 1 byte and 20 MiB.");
            }
            return http.sendAsync(request.PUT(HttpRequest.BodyPublishers.ofFile(mp4)).build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException error) {
            return CompletableFuture.failedFuture(error);
        }
    }

    /** Destination must be a unique absent temporary path owned by the caller; never overwrite a file. */
    public CompletableFuture<HttpResponse<Path>> download(String serverUrl, String path, String bearerToken,
            Path destination) {
        HttpRequest request = requestBuilder(serverUrl, path, bearerToken, Duration.ofSeconds(60))
                .header("Accept", "video/mp4").GET().build();
        try {
            Files.createFile(destination);
        } catch (IOException error) {
            return CompletableFuture.failedFuture(error);
        }
        CompletableFuture<HttpResponse<Path>> result;
        try {
            result = http.sendAsync(request, info -> {
                if (info.statusCode() != 200) return HttpResponse.BodySubscribers.replacing(null);
                String type = info.headers().firstValue("Content-Type").orElse("").split(";", 2)[0].trim();
                long length = info.headers().firstValueAsLong("Content-Length").orElse(-1);
                if (!type.equalsIgnoreCase("video/mp4") || length > MAX_VIDEO_BYTES) {
                    throw new IllegalArgumentException("Server returned invalid or oversized video content.");
                }
                return new LimitedVideoSubscriber(destination);
            });
        } catch (RuntimeException error) {
            result = CompletableFuture.failedFuture(error);
        }
        return result.whenComplete((response, error) -> {
            if (error != null || response.statusCode() != 200) {
                try { Files.deleteIfExists(destination); }
                catch (IOException cleanup) {
                    if (error != null) error.addSuppressed(cleanup);
                    else throw new CompletionException(cleanup);
                }
            }
        });
    }

    private HttpRequest.Builder requestBuilder(String serverUrl, String path, String bearerToken, Duration timeout) {
        URI base = URI.create(serverUrl.trim());
        if (!("http".equalsIgnoreCase(base.getScheme()) || "https".equalsIgnoreCase(base.getScheme()))
                || base.getHost() == null || base.getUserInfo() != null || base.getQuery() != null
                || base.getFragment() != null
                || !(base.getPath().isEmpty() || base.getPath().equals("/"))) {
            throw new IllegalArgumentException("Enter a server address such as http://localhost:9000");
        }
        URI relative = URI.create(path);
        if (!path.startsWith("/api/") || relative.isAbsolute() || relative.getRawAuthority() != null
                || relative.getFragment() != null || relative.getRawPath().contains("..")
                || relative.getRawPath().contains("%") || path.contains("\\")) {
            throw new IllegalArgumentException("Use a server-relative /api/ path with unescaped segments.");
        }
        HttpRequest.Builder request = HttpRequest.newBuilder(base.resolve(relative)).timeout(timeout);
        if (bearerToken != null) request.header("Authorization", "Bearer " + bearerToken);
        return request;
    }

    private static final class LimitedVideoSubscriber implements HttpResponse.BodySubscriber<Path> {
        private final HttpResponse.BodySubscriber<Path> delegate;
        private Flow.Subscription subscription;
        private long received;
        private boolean failed;

        private LimitedVideoSubscriber(Path destination) {
            delegate = HttpResponse.BodySubscribers.ofFile(destination,
                    StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
        }

        @Override public CompletionStage<Path> getBody() { return delegate.getBody(); }
        @Override public void onSubscribe(Flow.Subscription subscription) {
            this.subscription = subscription;
            delegate.onSubscribe(subscription);
        }
        @Override public void onNext(List<ByteBuffer> buffers) {
            if (failed) return;
            for (ByteBuffer buffer : buffers) received += buffer.remaining();
            if (received > MAX_VIDEO_BYTES) {
                failed = true;
                subscription.cancel();
                delegate.onError(new IOException("Video exceeds the 20 MiB limit."));
            } else delegate.onNext(buffers);
        }
        @Override public void onError(Throwable error) { if (!failed) delegate.onError(error); }
        @Override public void onComplete() { if (!failed) delegate.onComplete(); }
    }

    @Override public void close() { http.shutdownNow(); }
}
