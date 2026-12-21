package iti.iwish.client.features.chat.secret.ui;

import iti.iwish.client.common.components.Avatar;
import iti.iwish.client.common.components.FxmlComponent;
import iti.iwish.client.features.chat.secret.model.SecretChat;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;

/** Header of an open secret chat. The owner and member names are hidden until the API provides them (F05). */
public class SecretChatHeader extends HBox {
    @FXML private Avatar avatar;
    @FXML private Label item;
    @FXML private Label members;
    @FXML private Label hiddenBadge;

    public SecretChatHeader() {
        FxmlComponent.load(this, "secret-chat-header.fxml");
        setChat(null);
    }

    public void setChat(SecretChat chat) {
        setVisible(chat != null);
        setManaged(chat != null);
        if (chat == null) return;
        avatar.setPerson(chat.title(), "gift");
        item.setText(chat.title());
        members.setText("Secret gift chat");
        hiddenBadge.setText("Hidden from the owner");
        setAccessibleText("Secret chat about " + chat.title() + ", hidden from the owner");
    }

    public String itemText() { return item.getText(); }
}
