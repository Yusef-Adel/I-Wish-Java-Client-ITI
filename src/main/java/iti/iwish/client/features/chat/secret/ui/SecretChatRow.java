package iti.iwish.client.features.chat.secret.ui;

import iti.iwish.client.common.components.Avatar;
import iti.iwish.client.common.components.FxmlComponent;
import iti.iwish.client.features.chat.secret.model.SecretChat;
import java.util.Locale;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;

public class SecretChatRow extends ToggleButton {
    private final SecretChat chat;
    @FXML private Avatar avatar;
    @FXML private Label item;
    @FXML private Label detail;

    public SecretChatRow(SecretChat chat) {
        this.chat = chat;
        FxmlComponent.load(this, "secret-chat-row.fxml");
        getStyleClass().setAll("conversation-row");
        avatar.setPerson(chat.title(), "gift");
        item.setText(chat.title());
        detail.setText("Secret gift chat");
        setAccessibleText("Secret chat about " + chat.title());
    }

    public SecretChat chat() {
        return chat;
    }

    boolean matches(String query) {
        String q = query.strip().toLowerCase(Locale.ROOT).replaceFirst("^#", "");
        return q.isEmpty() || chat.title().toLowerCase(Locale.ROOT).contains(q);
    }
}
