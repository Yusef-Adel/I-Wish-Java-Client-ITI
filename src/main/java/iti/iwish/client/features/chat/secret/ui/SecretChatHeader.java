package iti.iwish.client.features.chat.secret.ui;

import iti.iwish.client.common.components.Avatar;
import iti.iwish.client.common.components.FxmlComponent;
import iti.iwish.client.features.chat.secret.model.SecretChat;
import iti.iwish.client.features.chat.shared.model.ChatUser;
import java.util.stream.Collectors;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;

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
        String owner = chat.owner().displayName();
        avatar.setPerson(owner, chat.owner().username());
        item.setText(chat.itemName() + " for " + owner);
        members.setText(chat.friends().stream().map(ChatUser::displayName).collect(Collectors.joining(", ", "You, ", "")));
        hiddenBadge.setText("Hidden from " + owner);
    }

    public String itemText() { return item.getText(); }
}
