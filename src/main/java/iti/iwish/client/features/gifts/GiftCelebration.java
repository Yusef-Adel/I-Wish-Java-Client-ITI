package iti.iwish.client.features.gifts;

import java.util.Random;
import javafx.animation.AnimationTimer;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/** A short, pointer-transparent celebration owned by one gift view. */
public final class GiftCelebration implements AutoCloseable {
    private static final Color[] COLORS = {
        Color.web("#FFC93C"), Color.web("#FF6B4A"),
        Color.web("#7B4DFF"), Color.web("#2FD6A3")
    };
    private final Canvas canvas;
    private AnimationTimer timer;

    public GiftCelebration(Canvas canvas) {
        this.canvas = canvas;
        canvas.setMouseTransparent(true);
    }

    public boolean isPlaying() { return timer != null; }

    public void play(Runnable done) {
        close();
        if (Boolean.getBoolean("iwish.reduceMotion")) { done.run(); return; }
        Random random = new Random();
        int count = 72;
        double[] vx = new double[count], vy = new double[count], size = new double[count], spin = new double[count];
        for (int i = 0; i < count; i++) {
            vx[i] = (random.nextDouble() - 0.5) * 520;
            vy[i] = -80 - random.nextDouble() * 280;
            size[i] = 4 + random.nextDouble() * 7;
            spin[i] = (random.nextDouble() - 0.5) * 600;
        }
        timer = new AnimationTimer() {
            long start;
            @Override public void handle(long now) {
                if (start == 0) start = now;
                double elapsed = (now - start) / 1_000_000_000.0;
                if (elapsed >= 2.2) { close(); done.run(); return; }
                GraphicsContext g = canvas.getGraphicsContext2D();
                double w = canvas.getWidth(), h = canvas.getHeight();
                g.clearRect(0, 0, w, h);
                for (int i = 0; i < count; i++) {
                    g.save();
                    g.translate(w / 2 + vx[i] * elapsed, h * 0.50 + vy[i] * elapsed + 135 * elapsed * elapsed);
                    g.rotate(spin[i] * elapsed);
                    g.setFill(COLORS[i % COLORS.length]);
                    g.setGlobalAlpha(Math.max(0, 1 - elapsed / 2.2));
                    g.fillRect(-size[i] / 2, -size[i] / 2, size[i], size[i] * 0.8);
                    g.restore();
                }
            }
        };
        timer.start();
    }

    @Override public void close() {
        if (timer != null) { timer.stop(); timer = null; }
        canvas.getGraphicsContext2D().clearRect(0, 0, canvas.getWidth(), canvas.getHeight());
    }
}
