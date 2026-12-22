package iti.iwish.client.features.chat.direct.ui;

import iti.iwish.client.common.components.Avatar;
import iti.iwish.client.common.components.FxmlComponent;
import iti.iwish.client.features.chat.shared.model.Conversation;
import java.util.Locale;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;

public class ConversationRow extends ToggleButton {
    private final Conversation conversation;
    @FXML private Avatar avatar;
    @FXML private Label name;
    @FXML private Label username;

    public ConversationRow(Conversation conversation) {
        this.conversation = conversation;
        FxmlComponent.load(this, "conversation-row.fxml");
        getStyleClass().setAll("conversation-row");

        avatar.setPerson(conversation.friend().displayName(), conversation.friend().username());
        name.setText(conversation.friend().displayName());
        username.setText("@" + conversation.friend().username());
        setAccessibleText("Conversation with " + conversation.friend().displayName()
                + ", @" + conversation.friend().username());
    }

    /** Greys the row out once the two users are no longer friends; it stays so the old chat can be read. */
    public void setEnded(boolean ended) {
        getStyleClass().remove("conversation-ended");
        if (ended) getStyleClass().add("conversation-ended");
        username.setText(ended ? "No longer friends" : "@" + conversation.friend().username());
    }

    public boolean isEnded() {
        return getStyleClass().contains("conversation-ended");
    }

    public Conversation conversation() {
        return conversation;
    }

    boolean matches(String query) {
        String q = query.strip().toLowerCase(Locale.ROOT);
        return q.isEmpty() || conversation.friend().displayName().toLowerCase(Locale.ROOT).contains(q)
                || conversation.friend().username().toLowerCase(Locale.ROOT).contains(q.replaceFirst("^@", ""));
    }
}
