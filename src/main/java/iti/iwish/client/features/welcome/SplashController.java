package iti.iwish.client.features.welcome;

import javafx.animation.*;
import javafx.application.Platform;
import javafx.beans.property.DoubleProperty;
import javafx.fxml.FXML;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.SVGPath;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Scale;
import javafx.util.Duration;

public final class SplashController implements AutoCloseable {
    @FXML private StackPane root, boxStage, card, floater;
    @FXML private Pane confetti;
    @FXML private Group tilt, sparkles, rim, lid;
    @FXML private SVGPath arc;
    @FXML private Ellipse shadow;

    // Timing curves and keyframes copied from the web version's CSS.
    private static final Interpolator ENTER = bezier(0.22, 1, 0.36, 1);
    private static final Interpolator RETRACT = bezier(0.4, 0, 0.8, 0.6);
    private static final Interpolator LID = bezier(0.34, 1.45, 0.64, 1);
    private static final Interpolator STANDARD = bezier(0.4, 0, 0.2, 1);
    private static final Interpolator EASE_OUT = bezier(0, 0, 0.2, 1);
    private static final Interpolator CARD_OUT_FADE = bezier(0.42, 0, 1, 1);

    /** {percent, x, y} from splashStageFlipDesktop. */
    private static final double[][] MOVE = {
        {6,-4,-6},{15,-22,-22},{25,-42,-9},{30,-49,0},{33,-51,1.5},{39,-57,-8},{48,-74,-23},{58,-93,-9},
        {63,-99,0},{66,-101,1.5},{72,-109,-10},{81,-126,-24},{89,-141,-8},{94,-147,0},{97,-148,-1},{100,-148,0}};
    /** {percent, angle} from splashBoxRotateThreeEdges. */
    private static final double[][] TURN = {
        {6,-14},{15,-45},{25,-76},{30,-90},{33,-92},{39,-108},{48,-135},{58,-166},
        {63,-180},{66,-182},{72,-204},{81,-248},{89,-308},{94,-343},{97,-339},{100,-340}};

    private final Runnable onFinish;
    private final Rotate hinge = new Rotate(0, 106, 170);
    private final Rotate spin = new Rotate(0, 180, 216);
    private final Scale pop = new Scale(0.5, 0.5, 180, 140);
    private Timeline schedule;
    private Timeline floating;
    private boolean done;

    public SplashController(Runnable onFinish) { this.onFinish = onFinish; }

    @FXML private void initialize() {
        lid.getTransforms().add(hinge);
        tilt.getTransforms().add(spin);
        sparkles.getTransforms().add(pop);
        sparkles.setTranslateY(32);
        card.setTranslateX(-128);
        card.setTranslateY(-6);
        card.setScaleX(0.22);
        card.setScaleY(0.22);
        root.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER || e.getCode() == KeyCode.SPACE || e.getCode() == KeyCode.ESCAPE) skip();
        });
        floating = new Timeline(new KeyFrame(Duration.seconds(2),
                new KeyValue(floater.translateYProperty(), -6, bezier(0.42, 0, 0.58, 1))));
        floating.setAutoReverse(true);
        floating.setCycleCount(Animation.INDEFINITE);
        floating.play();
        schedule = new Timeline(
                at(30, () -> tween(500, EASE_OUT, boxStage.opacityProperty(), 1)),
                at(560, this::roll), at(2280, this::open), at(2760, this::cardIn),
                at(4180, this::cardOut), at(4660, this::closeLid), at(5000, this::settle),
                at(5440, () -> tween(400, EASE_OUT, root.opacityProperty(), 0)), at(5840, this::finish));
        schedule.play();
        Platform.runLater(root::requestFocus);
    }

    private KeyFrame at(int ms, Runnable step) {
        return new KeyFrame(Duration.millis(ms), e -> step.run());
    }

    private void roll() {
        Timeline roll = new Timeline();
        for (double[] k : MOVE) {
            roll.getKeyFrames().add(new KeyFrame(Duration.millis(17 * k[0]),
                    new KeyValue(boxStage.translateXProperty(), k[1]),
                    new KeyValue(boxStage.translateYProperty(), k[2])));
        }
        for (double[] k : TURN) {
            roll.getKeyFrames().add(new KeyFrame(Duration.millis(17 * k[0]),
                    new KeyValue(spin.angleProperty(), k[1])));
        }
        roll.play();
    }

    private void open() {
        swing(-19, -10, -32);
        tween(300, STANDARD, rim.opacityProperty(), 1);
        tween(500, STANDARD, arc.opacityProperty(), 0.75);
        tween(500, STANDARD, shadow.opacityProperty(), 1);
        tween(500, STANDARD, confetti.opacityProperty(), 1);
        sparkle(1, 0, 1);
    }

    private void sparkle(double opacity, double y, double size) {
        tween(500, EASE_OUT, sparkles.opacityProperty(), opacity);
        tween(500, EASE_OUT, sparkles.translateYProperty(), y);
        tween(500, EASE_OUT, pop.xProperty(), size);
        tween(500, EASE_OUT, pop.yProperty(), size);
    }

    private void cardIn() {
        moveCard(520, ENTER, 118, 0, 1);
        tween(380, EASE_OUT, card.opacityProperty(), 1);
    }

    private void cardOut() {
        sparkle(0, 32, 0.5);
        moveCard(460, RETRACT, -128, -6, 0.18);
        tween(340, CARD_OUT_FADE, card.opacityProperty(), 0);
    }

    private void moveCard(int ms, Interpolator curve, double x, double y, double size) {
        tween(ms, curve, card.translateXProperty(), x);
        tween(ms, curve, card.translateYProperty(), y);
        tween(ms, curve, card.scaleXProperty(), size);
        tween(ms, curve, card.scaleYProperty(), size);
    }

    private void closeLid() {
        swing(0, 0, 0);
        tween(300, STANDARD, rim.opacityProperty(), 0);
        tween(500, STANDARD, confetti.opacityProperty(), 0);
    }

    private void settle() {
        tween(480, ENTER, boxStage.translateXProperty(), 0);
        tween(480, ENTER, spin.angleProperty(), -360);
        tween(500, STANDARD, arc.opacityProperty(), 0);
        tween(500, STANDARD, shadow.opacityProperty(), 0);
    }

    @FXML private void skip() {
        if (done) return;
        schedule.stop();
        schedule = new Timeline(at(180, this::finish));
        schedule.play();
        tween(180, EASE_OUT, root.opacityProperty(), 0);
    }

    private void finish() {
        if (done) return;
        done = true;
        floating.stop();
        onFinish.run();
    }

    private void swing(double angle, double x, double y) {
        tween(480, LID, hinge.angleProperty(), angle);
        tween(480, LID, lid.translateXProperty(), x);
        tween(480, LID, lid.translateYProperty(), y);
    }

    private static void tween(int ms, Interpolator curve, DoubleProperty property, double to) {
        new Timeline(new KeyFrame(Duration.millis(ms), new KeyValue(property, to, curve))).play();
    }

    /** CSS cubic-bezier(). JavaFX SPLINE rejects values above 1, which the lid bounce needs. */
    private static Interpolator bezier(double x1, double y1, double x2, double y2) {
        return new Interpolator() {
            @Override protected double curve(double time) {
                double low = 0, high = 1;
                for (int i = 0; i < 24; i++) {
                    double mid = (low + high) / 2;
                    if (point(mid, x1, x2) < time) low = mid; else high = mid;
                }
                return point(low, y1, y2);
            }
        };
    }

    private static double point(double t, double a, double b) {
        return 3 * (1 - t) * (1 - t) * t * a + 3 * (1 - t) * t * t * b + t * t * t;
    }

    @Override public void close() {
        done = true;
        schedule.stop();
        floating.stop();
    }
}
