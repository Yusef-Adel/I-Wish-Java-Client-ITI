package iti.iwish.client.common.components;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.VBox;

public class StateView extends VBox {
    @FXML private ProgressIndicator spinner;
    @FXML private Label title;
    @FXML private Label detail;
    @FXML private Button action;

    public StateView() {
        FxmlComponent.load(this, "state-view.fxml");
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
