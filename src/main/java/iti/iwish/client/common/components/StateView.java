package iti.iwish.client.common.components;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.VBox;

/**
 * One place for the loading, empty and error-with-retry states every screen needs.
 * Call {@link #hide()} once real content is showing; hidden means not managed, so it takes no space.
 */
public class StateView extends VBox {
    private final ProgressIndicator spinner = new ProgressIndicator();
    private final Label title = new Label();
    private final Label detail = new Label();
    private final Button action = new Button();

    public StateView() {
        getStyleClass().add("state-view");
        getStylesheets().add(ComponentStyles.url());
        setAlignment(Pos.CENTER);
        setSpacing(12);
        spinner.setMaxSize(36, 36);
        title.getStyleClass().add("card-title");
        detail.getStyleClass().add("muted");
        for (Label label : new Label[]{title, detail}) {
            label.setWrapText(true);
            label.setMaxWidth(420);
            label.setAlignment(Pos.CENTER);
            label.setStyle("-fx-text-alignment: center;");
        }
        getChildren().addAll(spinner, title, detail, action);
        hide();
    }

    public void showLoading(String message) {
        show(true, message, null, null, null);
    }

    public void showEmpty(String heading, String explanation) {
        show(false, heading, explanation, null, null);
    }

    public void showEmpty(String heading, String explanation, String actionText, Runnable onAction) {
        show(false, heading, explanation, actionText, onAction);
    }

    /** Error copy should say what failed; the retry keeps the user on the same screen. */
    public void showError(String message, Runnable retry) {
        show(false, "Something went wrong", message, retry == null ? null : "Try again", retry);
        getStyleClass().add("state-error");
    }

    public void hide() {
        setVisible(false);
        setManaged(false);
    }

    public boolean isShowingError() {
        return isVisible() && getStyleClass().contains("state-error");
    }

    public String titleText() { return title.getText(); }
    public String detailText() { return detail.getText(); }

    private void show(boolean loading, String heading, String explanation, String actionText, Runnable onAction) {
        getStyleClass().remove("state-error");
        setVisible(true);
        setManaged(true);
        spinner.setVisible(loading);
        spinner.setManaged(loading);
        title.setText(heading);
        title.getStyleClass().setAll("label", loading ? "muted" : "card-title");
        detail.setText(explanation == null ? "" : explanation);
        detail.setVisible(explanation != null);
        detail.setManaged(explanation != null);
        boolean hasAction = actionText != null && onAction != null;
        action.setText(hasAction ? actionText : "");
        action.setOnAction(hasAction ? event -> onAction.run() : null);
        action.setVisible(hasAction);
        action.setManaged(hasAction);
        setAccessibleText(heading + (explanation == null ? "" : ". " + explanation));
    }
}
