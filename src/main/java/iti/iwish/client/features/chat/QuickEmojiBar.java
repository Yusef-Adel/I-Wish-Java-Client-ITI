package iti.iwish.client.features.chat;

import java.util.List;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;

/** The row of quick gift emojis that the composer's smiley button opens. Inserts plain text. */
public class QuickEmojiBar extends HBox {
    static final List<String> EMOJIS = List.of("🎁", "🎉", "✨", "😊", "💛", "👏");
    private Consumer<String> onPick = emoji -> {};

    public QuickEmojiBar() {
        getStyleClass().add("quick-emoji-bar");
        setSpacing(6);
        setAlignment(Pos.CENTER_LEFT);
        for (String emoji : EMOJIS) {
            Button button = new Button(emoji);
            button.getStyleClass().setAll("button", "emoji-button");
            button.setAccessibleText("Insert " + emoji);
            button.setOnAction(event -> onPick.accept(emoji));
            getChildren().add(button);
        }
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
}
