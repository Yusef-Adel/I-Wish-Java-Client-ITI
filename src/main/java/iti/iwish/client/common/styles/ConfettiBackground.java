package iti.iwish.client.common.styles;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javafx.animation.AnimationTimer;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.Window;

/** Quiet, decorative confetti behind selected screens. Motion choice lasts for this process only. */
public final class ConfettiBackground {
    private static boolean motionEnabled = !Boolean.getBoolean("iwish.reduceMotion");
    private static final Color[] COLORS = {
        Color.web("#FF6B4A"), Color.web("#7B4DFF"),
        Color.web("#FFC93C"), Color.web("#2FD6A3")
    };

    private ConfettiBackground() {}

    public static Parent wrap(Parent content) {
        Canvas canvas = new Canvas();
        canvas.setMouseTransparent(true);
        canvas.setManaged(false);
        content.getStyleClass().add("confetti-content");
        StackPane stack = new StackPane(canvas, content);
        stack.setMinSize(0, 0);
        if (content.getStyleClass().contains("surface")) stack.setPadding(new Insets(16));
        canvas.widthProperty().bind(stack.widthProperty());
        canvas.heightProperty().bind(stack.heightProperty());

        Button toggle = new Button(motionEnabled ? "Pause confetti" : "Play confetti");
        toggle.setAccessibleText("Toggle confetti animation");
        toggle.getStyleClass().add("confetti-toggle");
        HBox footer = new HBox(toggle);
        footer.setAlignment(Pos.CENTER_RIGHT);
        footer.setPadding(new Insets(4, 12, 4, 12));
        BorderPane wrapper = new BorderPane(stack);
        wrapper.getStyleClass().add("confetti-surface");
        wrapper.setBottom(footer);

        Particles particles = new Particles(canvas);
        canvas.widthProperty().addListener((value, oldWidth, newWidth) -> particles.draw());
        canvas.heightProperty().addListener((value, oldHeight, newHeight) -> particles.draw());

        ChangeListener<Boolean> visibility = (value, oldState, newState) -> updateTimer(wrapper, particles);
        ChangeListener<Window> windowChange = (value, oldWindow, newWindow) -> {
            if (oldWindow != null) {
                oldWindow.showingProperty().removeListener(visibility);
                if (oldWindow instanceof Stage stage) stage.iconifiedProperty().removeListener(visibility);
            }
            if (newWindow != null) {
                newWindow.showingProperty().addListener(visibility);
                if (newWindow instanceof Stage stage) stage.iconifiedProperty().addListener(visibility);
            }
            updateTimer(wrapper, particles);
        };
        wrapper.sceneProperty().addListener((value, oldScene, newScene) -> {
            particles.stop();
            if (oldScene != null) {
                oldScene.windowProperty().removeListener(windowChange);
                windowChange.changed(oldScene.windowProperty(), oldScene.getWindow(), null);
            }
            if (newScene != null) {
                newScene.windowProperty().addListener(windowChange);
                windowChange.changed(newScene.windowProperty(), null, newScene.getWindow());
            }
        });
        toggle.setOnAction(event -> {
            motionEnabled = !motionEnabled;
            toggle.setText(motionEnabled ? "Pause confetti" : "Play confetti");
            updateTimer(wrapper, particles);
        });
        particles.draw();
        return wrapper;
    }

    private static void updateTimer(BorderPane wrapper, Particles particles) {
        Scene scene = wrapper.getScene();
        Window window = scene == null ? null : scene.getWindow();
        if (motionEnabled && window != null && window.isShowing()
                && (!(window instanceof Stage stage) || !stage.isIconified())) {
            particles.start();
        } else {
            particles.stop();
        }
    }

    private static final class Particles extends AnimationTimer {
        private final Canvas canvas;
        private final Random random = new Random();
        private final List<Particle> particles = new ArrayList<>();
        private boolean running;
        private long last;

        private Particles(Canvas canvas) {
            this.canvas = canvas;
            for (int i = 0; i < 42; i++) {
                particles.add(new Particle(random.nextDouble(), random.nextDouble(),
                    0.025 + random.nextDouble() * 0.035, 4 + random.nextDouble() * 7,
                    random.nextDouble() * 360, random.nextInt(COLORS.length)));
            }
        }

        @Override public void start() {
            if (running) return;
            running = true;
            last = 0;
            super.start();
        }

        @Override public void stop() {
            if (!running) return;
            running = false;
            last = 0;
            super.stop();
        }

        @Override public void handle(long now) {
            double width = canvas.getWidth(), height = canvas.getHeight();
            if (width <= 0 || height <= 0) { last = now; return; }
            double dt = last == 0 ? 0 : Math.min(0.05, (now - last) / 1_000_000_000.0);
            last = now;
            for (Particle particle : particles) {
                particle.y += particle.speed * dt;
                particle.x += Math.sin(Math.toRadians(particle.angle)) * dt * 0.012;
                particle.angle += dt * 24;
                if (particle.y > 1.04) { particle.y = -0.04; particle.x = random.nextDouble(); }
            }
            draw();
        }

        private void draw() {
            double width = canvas.getWidth(), height = canvas.getHeight();
            if (width <= 0 || height <= 0) return;
            GraphicsContext gc = canvas.getGraphicsContext2D();
            gc.clearRect(0, 0, width, height);
            for (Particle particle : particles) {
                gc.save();
                gc.translate(particle.x * width, particle.y * height);
                gc.rotate(particle.angle);
                gc.setGlobalAlpha(0.23);
                gc.setFill(COLORS[particle.color]);
                gc.fillRect(-particle.size / 2, -particle.size / 3,
                    particle.size, particle.size * 0.66);
                gc.restore();
            }
        }
    }

    private static final class Particle {
        private double x, y, angle;
        private final double speed, size;
        private final int color;

        private Particle(double x, double y, double speed, double size, double angle, int color) {
            this.x = x;
            this.y = y;
            this.speed = speed;
            this.size = size;
            this.angle = angle;
            this.color = color;
        }
    }
}
