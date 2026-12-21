package iti.iwish.client.features.chat.shared.ui;

import iti.iwish.client.common.components.FxmlComponent;
import java.util.function.Consumer;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;

public class QuickEmojiBar extends HBox {
    private Consumer<String> onPick = emoji -> {};

    public QuickEmojiBar() {
        FxmlComponent.load(this, "quick-emoji-bar.fxml");
        setOpen(false);
    }

    public void setOnPick(Consumer<String> handler) {
        onPick = handler == null ? emoji -> {} : handler;
    }

    public boolean isOpen() {
        return isVisible();
    }

    public void setOpen(boolean open) {
        setVisible(open);
        setManaged(open);
    }

    @FXML
    private void pick(ActionEvent event) {
        onPick.accept(((Button) event.getSource()).getText());
    }
}
