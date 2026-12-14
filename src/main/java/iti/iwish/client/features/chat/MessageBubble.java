package iti.iwish.client.features.chat;

import iti.iwish.client.common.components.Avatar;
import iti.iwish.client.common.components.FxmlComponent;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

public class MessageBubble extends HBox {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    private final Message message;
    @FXML private VBox avatarColumn;
    @FXML private Avatar senderAvatar;
    @FXML private VBox column;
    @FXML private VBox bubble;
    @FXML private Label body;
    @FXML private Label time;
    @FXML private Label senderName;

    public MessageBubble(Message message, boolean mine, ZoneId zone) {
        this.message = message;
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

    void showSenderName() {
        if (getChildren().contains(avatarColumn)) {
            senderName.setText(message.sender().displayName());
            senderName.setVisible(true);
            senderName.setManaged(true);
        }
    }

    public Message message() {
        return message;
    }
}
