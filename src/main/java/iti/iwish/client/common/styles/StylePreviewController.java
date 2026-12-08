package iti.iwish.client.common.styles;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

public final class StylePreviewController {
    @FXML private Button previewDialog;
    @FXML private Label wishNoteLabel;
    @FXML private Label amountLabel;
    @FXML private TextField wishNote;
    @FXML private TextField amountInput;

    @FXML
    private void initialize() {
        wishNoteLabel.setLabelFor(wishNote);
        amountLabel.setLabelFor(amountInput);
    }

    @FXML
    private void showDialog() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(previewDialog.getScene().getWindow());
        dialog.setTitle("i-Wish dialog specimen");
        Label title = new Label("Remove this wish?");
        title.getStyleClass().add("section-title");
        Label copy = new Label("A confirmation dialog keeps the action and its consequence together.");
        copy.setWrapText(true);
        dialog.getDialogPane().setContent(new VBox(16, title, copy));
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, ButtonType.OK);
        ((Button) dialog.getDialogPane().lookupButton(ButtonType.OK)).setText("Confirm");
        dialog.getDialogPane().lookupButton(ButtonType.OK).getStyleClass().add("primary");
        AppTheme.apply(dialog.getDialogPane());
        dialog.showAndWait();
    }
}
