package iti.iwish.client.features.chat;

import iti.iwish.client.common.components.FxmlComponent;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;

public class MessageThread extends ScrollPane {
    @FXML private VBox history;
    private final Set<String> shownIds = new HashSet<>();
    private ZoneId zone = ZoneId.systemDefault();
    private String currentUserId;
    private LocalDate lastDay;
    private String lastId;
    private boolean senderNames;

    public MessageThread() {
        FxmlComponent.load(this, "message-thread.fxml");
    }

    public void setZone(ZoneId zone) {
        this.zone = zone;
    }

    public void setShowSenderNames(boolean value) {
        senderNames = value;
    }

    public void reset(String currentUserId) {
        this.currentUserId = currentUserId;
        history.getChildren().clear();
        shownIds.clear();
        lastDay = null;
        lastId = null;
    }

    public boolean append(List<Message> messages) {
        boolean follow = isNearBottom() || !isVisible();
        boolean added = false;
        boolean mineAdded = false;
        for (Message message : messages) {
            if (!shownIds.add(message.id())) continue;
            LocalDate day = message.createdAt().atZone(zone).toLocalDate();
            if (!day.equals(lastDay)) {
                history.getChildren().add(new DayDivider(day, LocalDate.now(zone)));
                lastDay = day;
            }
            boolean mine = message.sender().id().equals(currentUserId);
            MessageBubble bubble = new MessageBubble(message, mine, zone);
            if (senderNames) bubble.showSenderName();
            history.getChildren().add(bubble);
            if (lastId == null || Long.parseLong(message.id()) > Long.parseLong(lastId)) lastId = message.id();
            mineAdded |= mine;
            added = true;
        }
        if (added && (follow || mineAdded)) scrollToBottom();
        return added;
    }

    public String lastMessageId() {
        return lastId;
    }

    public boolean isEmpty() {
        return shownIds.isEmpty();
    }

    public void scrollToBottom() {
        Platform.runLater(() -> {
            applyCss();
            layout();
            setVvalue(getVmin());
            setVvalue(getVmax());
        });
    }

    private boolean isNearBottom() {
        return history.getChildren().isEmpty() || getVvalue() >= getVmax() - 0.02;
    }
}
