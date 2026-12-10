package iti.iwish.client.features.chat;

import iti.iwish.client.common.components.Avatar;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * One message. Sent: lilac bubble on the right. Received: small sender avatar, then a white bubble.
 * The time sits under the bubble, as in the design.
 */
public class MessageBubble extends HBox {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    private final Message message;

    public MessageBubble(Message message, boolean mine, ZoneId zone) {
        this.message = message;
        getStyleClass().add("message-row");
        setSpacing(8);
        setAlignment(mine ? Pos.BOTTOM_RIGHT : Pos.BOTTOM_LEFT);

        Label body = new Label(message.body());
        body.setWrapText(true);
        body.getStyleClass().add("message-body");

        VBox bubble = new VBox(body);
        bubble.getStyleClass().add(mine ? "message-sent" : "message-received");

        Label time = new Label(TIME.format(message.createdAt().atZone(zone)));
        time.getStyleClass().add("message-time");

        VBox column = new VBox(2, bubble, time);
        column.setAlignment(mine ? Pos.TOP_RIGHT : Pos.TOP_LEFT);
        column.setMaxWidth(448);
        column.setAccessibleText((mine ? "You" : message.sender().displayName()) + " at " + time.getText()
                + ": " + message.body());

        if (mine) {
            getChildren().add(column);
        } else {
            Avatar sender = new Avatar(28);
            sender.setPerson(message.sender().displayName(), message.sender().username());
            // Keep the avatar level with the bubble's bottom, not the time under it.
            VBox avatarColumn = new VBox(sender);
            avatarColumn.getStyleClass().add("message-avatar");
            getChildren().addAll(avatarColumn, column);
        }
    }

    public Message message() {
        return message;
    }
}
