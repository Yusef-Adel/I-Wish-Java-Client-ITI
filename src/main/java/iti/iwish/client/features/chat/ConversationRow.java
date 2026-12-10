package iti.iwish.client.features.chat;

import iti.iwish.client.common.components.Avatar;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * One friend in the conversation list. A ToggleButton so selection and keyboard focus are native.
 * The design's last-message preview, time and unread count need contract fields that don't exist yet,
 * so the second line shows the friend's @username.
 */
public class ConversationRow extends ToggleButton {
    private final Conversation conversation;

    public ConversationRow(Conversation conversation) {
        this.conversation = conversation;
        getStyleClass().setAll("conversation-row");
        setMaxWidth(Double.MAX_VALUE);

        Avatar avatar = new Avatar(40);
        avatar.setPerson(conversation.friend().displayName(), conversation.friend().username());
        Label name = new Label(conversation.friend().displayName());
        name.getStyleClass().add("conversation-name");
        Label username = new Label("@" + conversation.friend().username());
        username.getStyleClass().add("conversation-detail");
        VBox text = new VBox(2, name, username);
        text.setMinWidth(0);
        HBox graphic = new HBox(8, avatar, text);
        graphic.setAlignment(Pos.CENTER_LEFT);
        setGraphic(graphic);
        setAccessibleText("Conversation with " + conversation.friend().displayName()
                + ", @" + conversation.friend().username());
    }

    public Conversation conversation() {
        return conversation;
    }

    boolean matches(String query) {
        String q = query.strip().toLowerCase(java.util.Locale.ROOT);
        return q.isEmpty() || conversation.friend().displayName().toLowerCase(java.util.Locale.ROOT).contains(q)
                || conversation.friend().username().toLowerCase(java.util.Locale.ROOT).contains(q.replaceFirst("^@", ""));
    }
}
