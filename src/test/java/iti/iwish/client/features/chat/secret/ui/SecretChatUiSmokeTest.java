package iti.iwish.client.features.chat.secret.ui;

import iti.iwish.client.common.components.StateView;
import iti.iwish.client.common.styles.AppTheme;
import iti.iwish.client.features.chat.shared.model.ChatUser;
import iti.iwish.client.features.chat.shared.model.Message;
import iti.iwish.client.features.chat.shared.ui.MessageComposer;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named = "iwish.chatUiTest", matches = "true")
class SecretChatUiSmokeTest {
    @Test
    void loadsRetriesSendsAndOpensLongHistoryAtTheNewestMessage() throws Exception {
        CompletableFuture<Void> started = new CompletableFuture<>();
        try {
            Platform.startup(() -> started.complete(null));
        } catch (IllegalStateException alreadyRunning) {
            started.complete(null);
        }
        started.get(15, TimeUnit.SECONDS);

        Stage[] stage = new Stage[1];
        SecretChatController[] controller = new SecretChatController[1];
        onFx(() -> {
            FXMLLoader loader = new FXMLLoader(SecretChatController.class.getResource("secret-chat.fxml"));
            loader.setControllerFactory(type -> controller[0] = new SecretChatController());
            Scene scene = new Scene(loader.load(), 1280, 800);
            AppTheme.apply(scene);
            stage[0] = new Stage();
            stage[0].setScene(scene);
            stage[0].show();
        });
        try {
            waitFor(() -> bubbles(stage[0]) == 3, "first history loaded");
            snapshot(stage[0], "target/secret-chat.png");
            onFx(() -> {
                assertEquals("Film camera for Maya Adel", header(stage[0]).itemText());
                MessageComposer composer = (MessageComposer) stage[0].getScene().lookup(".composer-area");
                composer.setText("Ordering it tonight");
                ((Button) stage[0].getScene().lookup(".send-button")).fire();
                assertEquals(4, bubbles(stage[0]));
                row(stage[0], "11").fire();
                assertTrue(stage[0].getScene().lookup(".composer-area").isDisabled(), "No sending while loading");
                assertEquals("Loading messages…", state(stage[0]).titleText());
            });
            waitFor(() -> state(stage[0]).isShowingError(), "failed history shows an error");
            snapshot(stage[0], "target/secret-chat-error.png");
            onFx(() -> ((Button) state(stage[0]).lookup(".button")).fire());
            waitFor(() -> bubbles(stage[0]) == 1, "retry loads the history");

            onFx(() -> {
                row(stage[0], "10").fire();
                row(stage[0], "12").fire();
            });
            Thread.sleep(1200);
            onFx(() -> {
                assertEquals("Sketchbook set for Sara Hany", header(stage[0]).itemText());
                assertEquals(0, bubbles(stage[0]), "A late reply for another chat is ignored");
                controller[0].show(SecretChatSamples.chats(), id -> CompletableFuture.completedFuture(longHistory(id)));
            });
            waitFor(() -> bubbles(stage[0]) == 300, "long history shown");
            onFx(() -> assertEquals("Film camera for Maya Adel", header(stage[0]).itemText(), "A new list opens its first chat"));
            waitFor(() -> {
                ScrollPane thread = (ScrollPane) stage[0].getScene().lookup(".message-thread");
                return thread.getVvalue() >= thread.getVmax() - 0.01;
            }, "long history opens at the newest message");
            snapshot(stage[0], "target/secret-chat-long.png");
        } finally {
            onFx(() -> stage[0].close());
        }
    }

    private static List<Message> longHistory(String chatId) {
        ChatUser friend = new ChatUser("3", "omar", "Omar Nabil");
        Instant start = Instant.now().minus(Duration.ofDays(10));
        return IntStream.rangeClosed(1, 300)
                .mapToObj(i -> new Message(String.valueOf(i), chatId, friend, "Message " + i,
                        start.plus(Duration.ofMinutes(45L * i))))
                .toList();
    }

    private static SecretChatHeader header(Stage stage) {
        return (SecretChatHeader) stage.getScene().lookup(".chat-header");
    }

    private static StateView state(Stage stage) {
        return (StateView) stage.getScene().lookup(".chat-panel").lookup(".state-view");
    }

    private static SecretChatRow row(Stage stage, String id) {
        return stage.getScene().getRoot().lookupAll(".conversation-row").stream()
                .map(node -> (SecretChatRow) node)
                .filter(row -> row.chat().id().equals(id)).findFirst().orElseThrow();
    }

    private static void waitFor(BooleanSupplier condition, String what) throws Exception {
        for (int attempt = 0; attempt < 100; attempt++) {
            boolean[] met = new boolean[1];
            onFx(() -> met[0] = condition.getAsBoolean());
            if (met[0]) return;
            Thread.sleep(100);
        }
        fail("Timed out waiting for " + what);
    }

    private static int bubbles(Stage stage) {
        return stage.getScene().getRoot().lookupAll(".message-row").size();
    }

    private static void snapshot(Stage stage, String path) throws Exception {
        Thread.sleep(500);
        onFx(() -> {
            var image = stage.getScene().snapshot(null);
            BufferedImage png = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < png.getHeight(); y++) {
                for (int x = 0; x < png.getWidth(); x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
            Files.createDirectories(Path.of("target"));
            ImageIO.write(png, "png", Path.of(path).toFile());
        });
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
