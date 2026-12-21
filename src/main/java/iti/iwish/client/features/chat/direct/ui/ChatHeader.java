package iti.iwish.client.features.chat.direct.ui;

import iti.iwish.client.common.components.Avatar;
import iti.iwish.client.common.components.FxmlComponent;
import iti.iwish.client.features.chat.shared.model.Conversation;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;

public class ChatHeader extends HBox {
    @FXML private Avatar avatar;
    @FXML private Label name;

    public ChatHeader() {
        FxmlComponent.load(this, "chat-header.fxml");
        setConversation(null);
    }

    public void setConversation(Conversation conversation) {
        boolean shown = conversation != null;
        setVisible(shown);
        setManaged(shown);
        if (!shown) {
            name.setText("");
            return;
        }
        avatar.setPerson(conversation.friend().displayName(), conversation.friend().username());
        name.setText(conversation.friend().displayName());
        setAccessibleText("Chatting with " + conversation.friend().displayName() + ", @" + conversation.friend().username());
    }

    public String nameText() { return name.getText(); }
}
