package iti.iwish.client.common.components;

import javafx.beans.property.StringProperty;
import javafx.geometry.Pos;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

/** Rounded search box with a magnifier, e.g. "Search chats" or "Search friends". Filtering is the screen's job. */
public class SearchField extends HBox {
    private final TextField input = new TextField();

    public SearchField() {
        this("Search");
    }

    public SearchField(String prompt) {
        getStyleClass().add("search-field");
        getStylesheets().add(ComponentStyles.url());
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(8);
        setPrompt(prompt);
        HBox.setHgrow(input, Priority.ALWAYS);
        getChildren().addAll(Icon.search(18), input);
        // Clicking the pill outside the text still focuses the field.
        setOnMouseClicked(event -> input.requestFocus());
    }

    public final void setPrompt(String prompt) {
        input.setPromptText(prompt);
        input.setAccessibleText(prompt);
    }

    public String getPrompt() { return input.getPromptText(); }

    public StringProperty textProperty() { return input.textProperty(); }
    public String getText() { return input.getText(); }
    public void setText(String text) { input.setText(text); }
}
