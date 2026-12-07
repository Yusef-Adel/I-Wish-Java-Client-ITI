package iti.iwish.client.features.connection;

import iti.iwish.client.ClientApplication;

import com.sun.net.httpserver.HttpServer;
import java.awt.image.BufferedImage;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named = "iwish.uiTest", matches = "true")
class ConnectionUiSmokeTest {
    @Test
    void loadsFxmlAndHandlesOnlineOfflineAndInvalidAddresses() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/health", exchange -> {
            try (exchange) {
                byte[] body = "{\"status\":\"ok\"}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        System.setProperty("iwish.server.url", "http://127.0.0.1:" + server.getAddress().getPort());
        Platform.startup(() -> {});
        ClientApplication app = new ClientApplication();
        Stage[] stage = new Stage[1];
        CountDownLatch connected = new CountDownLatch(1);
        CountDownLatch offline = new CountDownLatch(1);
        try {
            onFx(() -> {
                stage[0] = new Stage();
                app.start(stage[0]);
                Label status = (Label) stage[0].getScene().lookup("#status");
                status.textProperty().addListener((observable, oldValue, value) -> {
                    if (value.startsWith("Connected")) connected.countDown();
                    if (value.startsWith("Cannot reach")) offline.countDown();
                });
            });
            assertTrue(connected.await(15, TimeUnit.SECONDS), "Client should connect over HTTP");
            onFx(() -> {
                assertTrue(stage[0].isShowing());
                var image = stage[0].getScene().snapshot(null);
                BufferedImage png = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
                for (int y = 0; y < png.getHeight(); y++) {
                    for (int x = 0; x < png.getWidth(); x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
                }
                Files.createDirectories(Path.of("target"));
                ImageIO.write(png, "png", Path.of("target/ui-smoke.png").toFile());
            });
            server.stop(0);
            onFx(() -> ((Button) stage[0].getScene().lookup("#checkButton")).fire());
            assertTrue(offline.await(15, TimeUnit.SECONDS), "Offline server should produce useful feedback");
            onFx(() -> {
                ((TextField) stage[0].getScene().lookup("#serverUrl")).setText("not-a-url");
                ((Button) stage[0].getScene().lookup("#checkButton")).fire();
                assertTrue(((Label) stage[0].getScene().lookup("#status")).getText().startsWith("Enter a server address"));
            });
        } finally {
            onFx(() -> { app.stop(); if (stage[0] != null) stage[0].close(); });
            Platform.exit();
            server.stop(0);
            System.clearProperty("iwish.server.url");
        }
    }

    private static void onFx(FxAction action) throws Exception {
        CompletableFuture<Void> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try { action.run(); result.complete(null); }
            catch (Throwable error) { result.completeExceptionally(error); }
        });
        result.get(15, TimeUnit.SECONDS);
    }

    @FunctionalInterface
    private interface FxAction { void run() throws Exception; }
}
