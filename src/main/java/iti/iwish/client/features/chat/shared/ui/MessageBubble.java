package iti.iwish.client.features.chat.shared.ui;

import iti.iwish.client.common.components.Avatar;
import iti.iwish.client.common.components.FxmlComponent;
import iti.iwish.client.features.chat.shared.model.Message;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

public class MessageBubble extends HBox {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    private final Message message;
    private final boolean mine;
    private Node status;
    @FXML private VBox avatarColumn;
    @FXML private Avatar senderAvatar;
    @FXML private VBox column;
    @FXML private VBox bubble;
    @FXML private Label body;
    @FXML private Label time;
    @FXML private Label senderName;

    public MessageBubble(Message message, boolean mine, ZoneId zone) {
        this.message = message;
        this.mine = mine;
        FxmlComponent.load(this, "message-bubble.fxml");

        body.setText(message.body());
        time.setText(TIME.format(message.createdAt().atZone(zone)));
        column.setAccessibleText((mine ? "You" : message.sender().displayName()) + " at " + time.getText()
                + ": " + message.body());

        if (mine) {
            setAlignment(Pos.BOTTOM_RIGHT);
            column.setAlignment(Pos.TOP_RIGHT);
            bubble.getStyleClass().setAll("message-sent");
            getChildren().remove(avatarColumn);
        } else {
            senderAvatar.setPerson(message.sender().displayName(), message.sender().username());
        }
    }

    /** Shows the sender's name above a received bubble (used in group chats). */
    public void showSenderName() {
        if (mine) return;
        senderName.setText(message.sender().displayName());
        senderName.setVisible(true);
        senderName.setManaged(true);
    }

    /** Puts a small status line (e.g. "Sending…", "Seen") under the bubble; null removes it. */
    public void setStatus(Node node) {
        if (status != null) column.getChildren().remove(status);
        status = node;
        if (node != null) column.getChildren().add(node);
    }

    public Node status() {
        return status;
    }

    public boolean isMine() {
        return mine;
    }

    public Message message() {
        return message;
    }
}
