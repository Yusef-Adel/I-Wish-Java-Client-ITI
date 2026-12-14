package iti.iwish.client.common.components;

import javafx.beans.property.StringProperty;
import javafx.fxml.FXML;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;

public class SearchField extends HBox {
    @FXML private TextField input;

    public SearchField() {
        this("Search");
    }

    public SearchField(String prompt) {
        FxmlComponent.load(this, "search-field.fxml");
        setPrompt(prompt);
    }

    public final void setPrompt(String prompt) {
        input.setPromptText(prompt);
        input.setAccessibleText(prompt);
    }

    public String getPrompt() { return input.getPromptText(); }

    public StringProperty textProperty() { return input.textProperty(); }
    public String getText() { return input.getText(); }
    public void setText(String text) { input.setText(text); }

    @FXML
    private void focusInput() {
        input.requestFocus();
    }
}
