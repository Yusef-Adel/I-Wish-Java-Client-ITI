package iti.iwish.client.features.chat;

import iti.iwish.client.common.components.Icon;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Message bar from the design: smiley button (opens quick emojis), a rounded one-line field and a round
 * coral send button. Enter sends. The text stays until the owner calls {@link #clear()} after a confirmed save.
 */
public class MessageComposer extends VBox {
    private final TextField input = new TextField();
    private final Button sendButton = new Button();
    private final Button emojiButton = new Button();
    private final QuickEmojiBar emojis = new QuickEmojiBar();
    private final Label counter = new Label();
    private final Label feedback = new Label();
    private Consumer<String> onSend = text -> {};
    private boolean sending;

    public MessageComposer() {
        getStyleClass().add("composer-area");
        setSpacing(8);

        emojiButton.setGraphic(Icon.smile(20));
        emojiButton.getStyleClass().setAll("button", "composer-icon-button");
        emojiButton.setAccessibleText("Insert emoji");
        emojiButton.setTooltip(new Tooltip("Emoji"));
        emojiButton.setOnAction(event -> {
            emojis.setOpen(!emojis.isOpen());
            input.requestFocus();
        });
        emojis.setOnPick(this::insert);

        input.setPromptText("Write a message");
        input.setAccessibleText("Write a message");
        input.getStyleClass().add("composer-input");
        input.setOnAction(event -> submit());
        input.textProperty().addListener((observable, oldValue, value) -> refresh());
        HBox.setHgrow(input, Priority.ALWAYS);

        HBox field = new HBox(4, emojiButton, input);
        field.getStyleClass().add("composer-field");
        field.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(field, Priority.ALWAYS);

        sendButton.setGraphic(Icon.send(20));
        sendButton.getStyleClass().setAll("button", "send-button");
        sendButton.setAccessibleText("Send message");
        sendButton.setTooltip(new Tooltip("Send"));
        sendButton.setOnAction(event -> submit());

        HBox bar = new HBox(8, field, sendButton);
        bar.setAlignment(Pos.CENTER);

        counter.getStyleClass().add("composer-counter");
        feedback.getStyleClass().add("error-text");
        feedback.setWrapText(true);
        feedback.setMaxWidth(Double.MAX_VALUE);
        HBox meta = new HBox(12, feedback, counter);
        HBox.setHgrow(feedback, Priority.ALWAYS);
        meta.setAlignment(Pos.CENTER_RIGHT);
        meta.managedProperty().bind(feedback.textProperty().isNotEmpty().or(counter.visibleProperty()));
        meta.visibleProperty().bind(meta.managedProperty());

        getChildren().addAll(emojis, bar, meta);
        refresh();
    }

    public void setOnSend(Consumer<String> handler) {
        onSend = handler == null ? text -> {} : handler;
    }

    /** While sending, keep the text but block a second submit. */
    public void setSending(boolean value) {
        sending = value;
        input.setEditable(!value);
        refresh();
    }

    public void clear() {
        input.clear();
        feedback.setText("");
        emojis.setOpen(false);
    }

    public void showError(String message) {
        feedback.setText(message);
    }

    public void focusInput() {
        input.requestFocus();
    }

    public String text() {
        return input.getText();
    }

    public void setText(String text) {
        input.setText(text);
    }

    TextField inputControl() { return input; }
    Button sendControl() { return sendButton; }
    Button emojiControl() { return emojiButton; }
    QuickEmojiBar emojiBar() { return emojis; }

    private void insert(String emoji) {
        if (!input.isEditable()) return;
        input.insertText(input.getCaretPosition(), emoji);
        input.requestFocus();
    }

    private void submit() {
        if (sendButton.isDisabled()) return;
        try {
            String body = ChatApi.normalizeBody(input.getText());
            feedback.setText("");
            onSend.accept(body);
        } catch (IllegalArgumentException invalid) {
            feedback.setText(invalid.getMessage());
        }
    }

    private void refresh() {
        String text = input.getText() == null ? "" : input.getText().strip();
        int length = text.codePointCount(0, text.length());
        boolean tooLong = length > ChatApi.MAX_BODY_CODE_POINTS;
        counter.setText(length + " / " + ChatApi.MAX_BODY_CODE_POINTS);
        counter.setVisible(length > ChatApi.MAX_BODY_CODE_POINTS - 200);
        counter.setManaged(counter.isVisible());
        counter.getStyleClass().remove("over-limit");
        if (tooLong) counter.getStyleClass().add("over-limit");
        sendButton.setDisable(sending || length == 0 || tooLong);
        sendButton.setAccessibleText(sending ? "Sending message" : "Send message");
    }
}
