package iti.iwish.client.common.http;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class MediaTransportTest {
    @TempDir Path temporary;

    @Test void uploadsRawMediaAndDownloadsAuthorizedBytesWithoutRedirects() throws Exception {
        byte[] video = new byte[]{0, 1, 2, 3, 4};
        Path source = temporary.resolve("source.mp4");
        Files.write(source, video);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/video", e -> {
            try (e) {
                if (!"Bearer test-token".equals(e.getRequestHeaders().getFirst("Authorization"))) {
                    e.sendResponseHeaders(401, -1);
                } else if (e.getRequestMethod().equals("PUT")) {
                    assertEquals("video/mp4", e.getRequestHeaders().getFirst("Content-Type"));
                    assertArrayEquals(video, e.getRequestBody().readAllBytes());
                    e.sendResponseHeaders(200, 2);
                    e.getResponseBody().write("{}".getBytes());
                } else {
                    e.getResponseHeaders().set("Content-Type", "video/mp4");
                    e.sendResponseHeaders(200, video.length);
                    e.getResponseBody().write(video);
                }
            }
        });
        server.createContext("/api/redirect", e -> {
            try (e) {
                e.getResponseHeaders().set("Location", "/api/video");
                e.sendResponseHeaders(302, -1);
            }
        });
        server.start();
        String origin = "http://127.0.0.1:" + server.getAddress().getPort();
        try (var api = new ApiClient()) {
            assertEquals(200, api.upload(origin, "/api/video", source, "test-token").get(5, TimeUnit.SECONDS).statusCode());
            Path target = temporary.resolve("download.mp4");
            assertEquals(target, api.download(origin, "/api/video", "test-token", target).get(5, TimeUnit.SECONDS).body());
            assertArrayEquals(video, Files.readAllBytes(target));
            assertThrows(ExecutionException.class, () -> api.download(origin, "/api/video", "test-token", target)
                    .get(5, TimeUnit.SECONDS));
            assertArrayEquals(video, Files.readAllBytes(target), "Existing files must not be overwritten or deleted");
            Path unauthorized = temporary.resolve("unauthorized.mp4");
            assertEquals(401, api.download(origin, "/api/video", null, unauthorized).get(5, TimeUnit.SECONDS).statusCode());
            assertFalse(Files.exists(unauthorized));
            Path redirected = temporary.resolve("redirect.mp4");
            assertEquals(302, api.download(origin, "/api/redirect", "test-token", redirected).get(5, TimeUnit.SECONDS).statusCode());
            assertFalse(Files.exists(redirected));
        } finally { server.stop(0); }
    }

    @Test void rejectsOversizeAndWrongContentAndCleansPartialFiles() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/wrong", e -> {
            try (e) {
                e.getResponseHeaders().set("Content-Type", "text/html");
                e.sendResponseHeaders(200, 2);
                e.getResponseBody().write("{}".getBytes());
            }
        });
        server.createContext("/api/large", e -> {
            try (e) {
                e.getResponseHeaders().set("Content-Type", "video/mp4");
                e.sendResponseHeaders(200, 0);
                byte[] block = new byte[8192];
                try {
                    for (long sent = 0; sent <= ApiClient.MAX_VIDEO_BYTES; sent += block.length) {
                        e.getResponseBody().write(block);
                    }
                } catch (IOException expectedCancellation) {
                    // The bounded subscriber cancels an oversized chunked stream.
                }
            }
        });
        server.start();
        String origin = "http://127.0.0.1:" + server.getAddress().getPort();
        try (var api = new ApiClient()) {
            for (String route : new String[]{"wrong", "large"}) {
                Path target = temporary.resolve(route + ".mp4");
                assertThrows(ExecutionException.class, () -> api.download(origin, "/api/" + route, "token", target)
                        .get(10, TimeUnit.SECONDS));
                assertFalse(Files.exists(target), "Failed downloads must leave no media file");
            }
            Path large = temporary.resolve("large-upload.mp4");
            try (var channel = Files.newByteChannel(large, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                channel.position(ApiClient.MAX_VIDEO_BYTES);
                channel.write(java.nio.ByteBuffer.wrap(new byte[]{0}));
            }
            assertThrows(IllegalArgumentException.class, () -> api.upload(origin, "/api/video", large, "token"));
            Path invalid = temporary.resolve("invalid.mp4");
            assertThrows(IllegalArgumentException.class, () -> api.download(origin, "https://other/api/video", "token", invalid));
            assertFalse(Files.exists(invalid));
        } finally { server.stop(0); }
    }
}
