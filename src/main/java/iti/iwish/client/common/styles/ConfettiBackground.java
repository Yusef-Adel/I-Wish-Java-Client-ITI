package iti.iwish.client.common.styles;

import java.util.ArrayList;
import java.util.Comparator;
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
    private static final double MIN_DT = 1.0 / 240.0;
    private static final double MAX_DT = 1.0 / 30.0;
    private static final double INITIAL_DT = 1.0 / 60.0;

    private ConfettiBackground() {}

    public static Parent wrap(Parent content) {
        return wrap(content, true);
    }

    public static Parent wrap(Parent content, boolean showToggle) {
        Canvas canvas = new Canvas();
        canvas.setMouseTransparent(true);
        canvas.setManaged(false);
        canvas.setCache(false);
        content.getStyleClass().add("confetti-content");
        StackPane stack = new StackPane(canvas, content);
        stack.setMinSize(0, 0);
        if (content.getStyleClass().contains("surface")) stack.setPadding(new Insets(16));
        canvas.widthProperty().bind(stack.widthProperty());
        canvas.heightProperty().bind(stack.heightProperty());

        BorderPane wrapper = new BorderPane(stack);
        wrapper.getStyleClass().add("confetti-surface");

        Button toggle = new Button(motionEnabled ? "Pause confetti" : "Play confetti");
        toggle.setAccessibleText("Toggle confetti animation");
        toggle.getStyleClass().add("confetti-toggle");
        if (showToggle) {
            HBox footer = new HBox(toggle);
            footer.setAlignment(Pos.CENTER_RIGHT);
            footer.setPadding(new Insets(4, 12, 4, 12));
            wrapper.setBottom(footer);
        }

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
        private final Particle[] particles;
        private final int[] colorOffsets = new int[COLORS.length + 1];
        private boolean running;
        private long last;
        private double smoothedDt = INITIAL_DT;
        private double elapsed;

        private Particles(Canvas canvas) {
            this.canvas = canvas;
            List<Particle> generated = new ArrayList<>(42);
            for (int i = 0; i < 42; i++) {
                double depth = 0.65 + random.nextDouble() * 0.7;
                generated.add(new Particle(
                    random.nextDouble(),
                    random.nextDouble(),
                    (0.022 + random.nextDouble() * 0.026) * depth,
                    (5.0 + random.nextDouble() * 6.0) * depth,
                    random.nextDouble() * Math.PI * 2.0,
                    (random.nextBoolean() ? 1 : -1) * (0.35 + random.nextDouble() * 0.55),
                    random.nextDouble() * Math.PI * 2.0,
                    0.008 + random.nextDouble() * 0.014,
                    0.6 + random.nextDouble() * 0.7,
                    0.16 + 0.10 * Math.min(1.0, (depth - 0.65) / 0.7),
                    random.nextInt(COLORS.length)
                ));
            }
            // Group by color once so rendering changes fill paint only 4 times per frame.
            generated.sort(Comparator.comparingInt(p -> p.color));
            this.particles = generated.toArray(new Particle[0]);
            for (Particle p : this.particles) {
                colorOffsets[p.color + 1]++;
            }
            for (int c = 1; c < colorOffsets.length; c++) {
                colorOffsets[c] += colorOffsets[c - 1];
            }
        }

        @Override public void start() {
            if (running) return;
            running = true;
            last = 0;
            smoothedDt = INITIAL_DT;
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
            if (width <= 0 || height <= 0) {
                last = now;
                return;
            }
            if (last == 0) {
                last = now;
                return;
            }
            double rawDt = (now - last) / 1_000_000_000.0;
            last = now;
            if (rawDt <= 0) return;
            double clamped = Math.max(MIN_DT, Math.min(MAX_DT, rawDt));
            smoothedDt = smoothedDt * 0.78 + clamped * 0.22;
            elapsed += smoothedDt;

            for (Particle p : particles) {
                p.y += p.speed * smoothedDt;
                p.angle += p.spin * smoothedDt;
                if (p.y > 1.05) {
                    p.y = -0.05;
                    p.baseX = random.nextDouble();
                }
            }
            draw();
        }

        private void draw() {
            double width = canvas.getWidth(), height = canvas.getHeight();
            if (width <= 0 || height <= 0) return;
            GraphicsContext gc = canvas.getGraphicsContext2D();
            gc.setTransform(1, 0, 0, 1, 0, 0);
            gc.setGlobalAlpha(1.0);
            gc.clearRect(0, 0, width, height);

            for (int colorIndex = 0; colorIndex < COLORS.length; colorIndex++) {
                int start = colorOffsets[colorIndex];
                int end = colorOffsets[colorIndex + 1];
                if (start == end) continue;
                gc.setFill(COLORS[colorIndex]);
                for (int i = start; i < end; i++) {
                    Particle p = particles[i];
                    double px = (p.baseX + Math.sin(elapsed * p.swayFreq + p.phase) * p.swayAmp) * width;
                    double py = p.y * height;
                    double cos = Math.cos(p.angle);
                    double sin = Math.sin(p.angle);
                    double w = p.size;
                    double h = p.size * 0.56;
                    gc.setTransform(cos, sin, -sin, cos, px, py);
                    gc.setGlobalAlpha(p.alpha);
                    gc.fillRoundRect(-w * 0.5, -h * 0.5, w, h, h * 0.5, h * 0.5);
                }
            }
            gc.setTransform(1, 0, 0, 1, 0, 0);
            gc.setGlobalAlpha(1.0);
        }
    }

    private static final class Particle {
        private double baseX, y, angle;
        private final double speed, size, spin, phase, swayAmp, swayFreq, alpha;
        private final int color;

        private Particle(double baseX, double y, double speed, double size, double angle,
                double spin, double phase, double swayAmp, double swayFreq, double alpha, int color) {
            this.baseX = baseX;
            this.y = y;
            this.speed = speed;
            this.size = size;
            this.angle = angle;
            this.spin = spin;
            this.phase = phase;
            this.swayAmp = swayAmp;
            this.swayFreq = swayFreq;
            this.alpha = alpha;
            this.color = color;
        }
    }
}
