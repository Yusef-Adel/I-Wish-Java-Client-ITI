package iti.iwish.client.features.chat.shared.ui;

import iti.iwish.client.common.components.FxmlComponent;
import iti.iwish.client.features.chat.shared.data.ChatApi;
import java.util.function.Consumer;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

public class MessageComposer extends VBox {
    @FXML private TextField input;
    @FXML private Button sendButton;
    @FXML private Button emojiButton;
    @FXML private QuickEmojiBar emojis;
    @FXML private HBox meta;
    @FXML private Label counter;
    @FXML private Label feedback;
    private Consumer<String> onSend = text -> {};
    private boolean sending;

    public MessageComposer() {
        FxmlComponent.load(this, "message-composer.fxml");
        emojis.setOnPick(this::insert);
        input.textProperty().addListener((observable, oldValue, value) -> refresh());
        meta.managedProperty().bind(feedback.textProperty().isNotEmpty().or(counter.visibleProperty()));
        meta.visibleProperty().bind(meta.managedProperty());
        refresh();
    }

    public void setOnSend(Consumer<String> handler) {
        onSend = handler == null ? text -> {} : handler;
    }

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

    public TextField inputControl() { return input; }
    public Button sendControl() { return sendButton; }
    public Button emojiControl() { return emojiButton; }
    public QuickEmojiBar emojiBar() { return emojis; }

    @FXML
    private void toggleEmojis() {
        emojis.setOpen(!emojis.isOpen());
        input.requestFocus();
    }

    private void insert(String emoji) {
        if (!input.isEditable()) return;
        input.insertText(input.getCaretPosition(), emoji);
        input.requestFocus();
    }

    @FXML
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
