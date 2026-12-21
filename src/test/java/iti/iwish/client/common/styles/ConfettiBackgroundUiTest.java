package iti.iwish.client.common.styles;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import static org.junit.jupiter.api.Assertions.*;

/** Run separately with a display: ./mvnw -Dtest=ConfettiBackgroundUiTest -Diwish.confettiUiTest=true test */
@EnabledIfSystemProperty(named = "iwish.confettiUiTest", matches = "true")
class ConfettiBackgroundUiTest {
    @Test void motionStopsWhenPausedHiddenAndDetached() throws Exception {
        Platform.startup(() -> {});
        Platform.setImplicitExit(false);
        Stage[] stage = new Stage[1];
        Canvas[] canvas = new Canvas[1];
        try {
            onFx(() -> {
                stage[0] = new Stage();
                BorderPane wrapper = (BorderPane) ConfettiBackground.wrap(new Pane());
                canvas[0] = (Canvas) ((StackPane) wrapper.getCenter()).getChildren().get(0);
                Scene scene = new Scene(wrapper, 500, 400);
                AppTheme.apply(scene);
                stage[0].setScene(scene);
                stage[0].show();
            });
            int first = pixels(canvas[0]);
            Thread.sleep(250);
            int moved = pixels(canvas[0]);
            assertNotEquals(first, moved, "visible confetti should drift");

            onFx(() -> ((Button) stage[0].getScene().lookup(".confetti-toggle")).fire());
            int paused = pixels(canvas[0]);
            Thread.sleep(250);
            assertEquals(paused, pixels(canvas[0]), "pause should freeze the canvas");

            onFx(() -> {
                ((Button) stage[0].getScene().lookup(".confetti-toggle")).fire();
                stage[0].hide();
            });
            int hidden = pixels(canvas[0]);
            Thread.sleep(250);
            assertEquals(hidden, pixels(canvas[0]), "hidden window should stop the timer");

            onFx(() -> {
                stage[0].show();
                stage[0].getScene().setRoot(new StackPane());
            });
            int detached = pixels(canvas[0]);
            Thread.sleep(250);
            assertEquals(detached, pixels(canvas[0]), "detached canvas should remain frozen");
        } finally {
            onFx(() -> { if (stage[0] != null) stage[0].close(); });
            Platform.exit();
        }
    }

    private static int pixels(Canvas canvas) throws Exception {
        CompletableFuture<Integer> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                WritableImage image = canvas.snapshot(null, null);
                int hash = 1;
                for (int y = 0; y < (int) image.getHeight(); y += 4) {
                    for (int x = 0; x < (int) image.getWidth(); x += 4) {
                        hash = 31 * hash + image.getPixelReader().getArgb(x, y);
                    }
                }
                result.complete(hash);
            } catch (Throwable error) { result.completeExceptionally(error); }
        });
        return result.get(10, TimeUnit.SECONDS);
    }

    private static void onFx(Runnable action) throws Exception {
        CompletableFuture<Void> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try { action.run(); result.complete(null); }
            catch (Throwable error) { result.completeExceptionally(error); }
        });
        result.get(10, TimeUnit.SECONDS);
    }
}
