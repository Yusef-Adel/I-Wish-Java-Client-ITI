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
    private static final double DURATION = 2.2;
    private final Canvas canvas;
    private AnimationTimer timer;

    public GiftCelebration(Canvas canvas) {
        this.canvas = canvas;
        canvas.setMouseTransparent(true);
        canvas.setCache(false);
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
            size[i] = 4.8 + random.nextDouble() * 8.4;
            spin[i] = (random.nextDouble() - 0.5) * 10.5;
        }
        timer = new AnimationTimer() {
            long start;
            @Override public void handle(long now) {
                if (start == 0) start = now;
                double elapsed = (now - start) / 1_000_000_000.0;
                if (elapsed >= DURATION) { close(); done.run(); return; }
                GraphicsContext g = canvas.getGraphicsContext2D();
                double w = canvas.getWidth(), h = canvas.getHeight();
                if (w <= 0 || h <= 0) return;
                g.setTransform(1, 0, 0, 1, 0, 0);
                g.setGlobalAlpha(1.0);
                g.clearRect(0, 0, w, h);

                double fade = Math.max(0.0, 1.0 - elapsed / DURATION);
                g.setGlobalAlpha(fade * fade * (3.0 - 2.0 * fade));
                double cx = w * 0.5;
                double cy = h * 0.50;
                double gravityY = 135.0 * elapsed * elapsed;

                for (int colorIndex = 0; colorIndex < COLORS.length; colorIndex++) {
                    g.setFill(COLORS[colorIndex]);
                    for (int i = colorIndex; i < count; i += COLORS.length) {
                        double px = cx + vx[i] * elapsed;
                        double py = cy + vy[i] * elapsed + gravityY;
                        double angle = spin[i] * elapsed;
                        double cos = Math.cos(angle);
                        double sin = Math.sin(angle);
                        double sw = size[i];
                        double sh = sw * 0.68;
                        g.setTransform(cos, sin, -sin, cos, px, py);
                        g.fillRoundRect(-sw * 0.5, -sh * 0.5, sw, sh, sh * 0.4, sh * 0.4);
                    }
                }
                g.setTransform(1, 0, 0, 1, 0, 0);
                g.setGlobalAlpha(1.0);
            }
        };
        timer.start();
    }

    @Override public void close() {
        if (timer != null) { timer.stop(); timer = null; }
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.setTransform(1, 0, 0, 1, 0, 0);
        g.setGlobalAlpha(1.0);
        g.clearRect(0, 0, canvas.getWidth(), canvas.getHeight());
    }
}
