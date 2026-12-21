package iti.iwish.client.common.styles;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.SequentialTransition;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

/** Startup splash screen matching the i-Wish brand palette and smooth confetti canvas. */
public final class SplashScreen implements AutoCloseable {
    private static final Duration INTRO_DURATION = Duration.millis(520);
    private static final Duration HOLD_DURATION = Duration.millis(1100);
    private static final Duration OUTRO_DURATION = Duration.millis(320);

    private final Parent root;
    private SequentialTransition sequence;
    private boolean finished;

    public SplashScreen(Runnable onComplete) {
        VBox card = new VBox(16);
        card.setAlignment(Pos.CENTER);
        card.getStyleClass().add("splash-card");
        card.setMaxWidth(420);

        StackPane emblem = buildGiftEmblem();

        Label wordmark = new Label("i-Wish");
        wordmark.getStyleClass().addAll("display", "splash-title");

        Label tagline = new Label("Group gifting, made joyful.");
        tagline.getStyleClass().addAll("body-large", "muted", "splash-tagline");

        ProgressBar progress = new ProgressBar(ProgressBar.INDETERMINATE_PROGRESS);
        progress.getStyleClass().add("splash-progress");
        progress.setPrefWidth(220);
        progress.setMaxWidth(220);

        Label hint = new Label("Click anywhere to continue");
        hint.getStyleClass().addAll("muted", "splash-hint");

        card.getChildren().addAll(emblem, wordmark, tagline, progress, hint);

        StackPane content = new StackPane(card);
        content.getStyleClass().add("splash-content");
        content.setAlignment(Pos.CENTER);

        this.root = ConfettiBackground.wrap(content, false);
        this.root.getStyleClass().add("splash-surface");
        this.root.setOnMouseClicked(event -> finish(onComplete));

        if (Boolean.getBoolean("iwish.reduceMotion")) {
            PauseTransition wait = new PauseTransition(Duration.millis(250));
            wait.setOnFinished(event -> finish(onComplete));
            this.sequence = new SequentialTransition(wait);
            this.sequence.play();
            return;
        }

        card.setOpacity(0.0);
        card.setScaleX(0.92);
        card.setScaleY(0.92);
        emblem.setScaleX(0.75);
        emblem.setScaleY(0.75);

        FadeTransition fadeIn = new FadeTransition(INTRO_DURATION, card);
        fadeIn.setFromValue(0.0);
        fadeIn.setToValue(1.0);
        fadeIn.setInterpolator(Interpolator.EASE_OUT);

        ScaleTransition cardPop = new ScaleTransition(INTRO_DURATION, card);
        cardPop.setFromX(0.92);
        cardPop.setFromY(0.92);
        cardPop.setToX(1.0);
        cardPop.setToY(1.0);
        cardPop.setInterpolator(Interpolator.SPLINE(0.22, 1.0, 0.36, 1.0));

        ScaleTransition emblemPop = new ScaleTransition(Duration.millis(420), emblem);
        emblemPop.setFromX(0.75);
        emblemPop.setFromY(0.75);
        emblemPop.setToX(1.06);
        emblemPop.setToY(1.06);
        emblemPop.setInterpolator(Interpolator.SPLINE(0.22, 1.0, 0.36, 1.0));

        ScaleTransition emblemSettle = new ScaleTransition(Duration.millis(200), emblem);
        emblemSettle.setFromX(1.06);
        emblemSettle.setFromY(1.06);
        emblemSettle.setToX(1.0);
        emblemSettle.setToY(1.0);
        emblemSettle.setInterpolator(Interpolator.EASE_OUT);

        ParallelTransition intro = new ParallelTransition(fadeIn, cardPop,
                new SequentialTransition(emblemPop, emblemSettle));
        PauseTransition hold = new PauseTransition(HOLD_DURATION);
        FadeTransition fadeOut = new FadeTransition(OUTRO_DURATION, card);
        fadeOut.setFromValue(1.0);
        fadeOut.setToValue(0.0);
        fadeOut.setInterpolator(Interpolator.EASE_IN);

        this.sequence = new SequentialTransition(intro, hold, fadeOut);
        this.sequence.setOnFinished(event -> finish(onComplete));
        this.sequence.play();
    }

    public Parent view() {
        return root;
    }

    private void finish(Runnable onComplete) {
        if (finished) return;
        finished = true;
        close();
        onComplete.run();
    }

    private static StackPane buildGiftEmblem() {
        Region glow = new Region();
        glow.getStyleClass().add("splash-emblem-glow");
        glow.setMinSize(96, 96);
        glow.setPrefSize(96, 96);
        glow.setMaxSize(96, 96);

        Pane gift = new Pane();
        gift.setMinSize(60, 62);
        gift.setPrefSize(60, 62);
        gift.setMaxSize(60, 62);

        Rectangle box = new Rectangle(6, 26, 48, 34);
        box.setArcWidth(14);
        box.setArcHeight(14);
        box.setFill(Color.web("#FF6B4A"));

        Rectangle lid = new Rectangle(2, 16, 56, 15);
        lid.setArcWidth(10);
        lid.setArcHeight(10);
        lid.setFill(Color.web("#7B4DFF"));

        Rectangle ribbonV = new Rectangle(25, 16, 10, 44);
        ribbonV.setArcWidth(4);
        ribbonV.setArcHeight(4);
        ribbonV.setFill(Color.web("#FFC93C"));

        Circle bowLeft = new Circle(22, 11, 7);
        bowLeft.setFill(Color.TRANSPARENT);
        bowLeft.setStroke(Color.web("#FFC93C"));
        bowLeft.setStrokeWidth(4.5);

        Circle bowRight = new Circle(38, 11, 7);
        bowRight.setFill(Color.TRANSPARENT);
        bowRight.setStroke(Color.web("#FFC93C"));
        bowRight.setStrokeWidth(4.5);

        Circle knot = new Circle(30, 14, 4.5);
        knot.setFill(Color.web("#2FD6A3"));

        gift.getChildren().addAll(box, ribbonV, lid, bowLeft, bowRight, knot);

        StackPane emblem = new StackPane(glow, gift);
        emblem.setAlignment(Pos.CENTER);
        emblem.setMinSize(96, 96);
        emblem.setPrefSize(96, 96);
        emblem.setMaxSize(96, 96);
        return emblem;
    }

    @Override
    public void close() {
        if (sequence != null) {
            sequence.stop();
            sequence = null;
        }
    }
}
