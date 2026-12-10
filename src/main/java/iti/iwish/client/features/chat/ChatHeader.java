package iti.iwish.client.features.chat;

import iti.iwish.client.common.components.Avatar;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;

/** Top of the open conversation: avatar and the friend's name, as in the design. */
public class ChatHeader extends HBox {
    private final Avatar avatar = new Avatar(40);
    private final Label name = new Label();

    public ChatHeader() {
        getStyleClass().add("chat-header");
        setSpacing(8);
        setAlignment(Pos.CENTER_LEFT);
        name.getStyleClass().add("card-title");
        getChildren().addAll(avatar, name);
        setConversation(null);
    }

    public void setConversation(Conversation conversation) {
        boolean shown = conversation != null;
        setVisible(shown);
        setManaged(shown);
        if (!shown) return;
        avatar.setPerson(conversation.friend().displayName(), conversation.friend().username());
        name.setText(conversation.friend().displayName());
        setAccessibleText("Chatting with " + conversation.friend().displayName() + ", @" + conversation.friend().username());
    }

    public String nameText() { return name.getText(); }
}
