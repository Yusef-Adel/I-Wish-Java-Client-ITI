package iti.iwish.client.features.chat.seen.ui;

import javafx.scene.control.Label;

/** "Sent" or "Seen" under my newest message in a direct chat. */
public class SeenLabel extends Label {

    public SeenLabel() {
        getStyleClass().addAll("message-status", "seen-label");
        setSeen(false);
    }

    public void setSeen(boolean seen) {
        setText(seen ? "Seen" : "Sent");
        setAccessibleText(seen ? "Seen by your friend" : "Sent, not seen yet");
    }

    public boolean isSeen() {
        return "Seen".equals(getText());
    }
}
