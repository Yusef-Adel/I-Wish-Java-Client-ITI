package iti.iwish.client.features.chat;

import iti.iwish.client.common.styles.AppTheme;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ToggleButton;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named = "iwish.uiTest", matches = "true")
class SecretChatUiSmokeTest {
    @Test
    void showsSwitchesAndSends() throws Exception {
        CompletableFuture<Void> started = new CompletableFuture<>();
        try {
            Platform.startup(() -> started.complete(null));
        } catch (IllegalStateException alreadyRunning) {
            started.complete(null);
        }
        started.get(15, TimeUnit.SECONDS);

        Stage[] stage = new Stage[1];
        onFx(() -> {
            Scene scene = new Scene(FXMLLoader.load(SecretChat.class.getResource("secret-chat-preview.fxml")), 1280, 800);
            AppTheme.apply(scene);
            stage[0] = new Stage();
            stage[0].setScene(scene);
            stage[0].show();
        });
        try {
            snapshot(stage[0], "target/secret-chat.png");
            onFx(() -> {
                SecretChatHeader header = (SecretChatHeader) stage[0].getScene().lookup(".chat-header");
                assertEquals("Film camera for Maya Adel", header.itemText());
                assertEquals(3, bubbles(stage[0]));
                MessageComposer composer = (MessageComposer) stage[0].getScene().lookup(".composer-area");
                composer.setText("Ordering it tonight");
                ((Button) stage[0].getScene().lookup(".send-button")).fire();
                assertEquals(4, bubbles(stage[0]));
                ((ToggleButton) stage[0].getScene().getRoot().lookupAll(".conversation-row").stream()
                        .map(node -> (SecretChatRow) node)
                        .filter(row -> row.chat().id().equals("12")).findFirst().orElseThrow()).fire();
                assertEquals("Sketchbook set for Sara Hany", header.itemText());
                assertEquals(0, bubbles(stage[0]));
            });
            snapshot(stage[0], "target/secret-chat-empty.png");
        } finally {
            onFx(() -> stage[0].close());
        }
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
