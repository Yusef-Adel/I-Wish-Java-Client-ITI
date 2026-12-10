package iti.iwish.client.features.chat;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javafx.application.Platform;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;

/**
 * Scrolling message history. Adding the same message twice is ignored, so polling with afterId and
 * a send response can overlap safely. Follows new messages unless the user has scrolled up to read.
 */
public class MessageThread extends ScrollPane {
    private final VBox content = new VBox(10);
    private final Set<String> shownIds = new HashSet<>();
    private ZoneId zone = ZoneId.systemDefault();
    private String currentUserId;
    private LocalDate lastDay;
    private String lastId;

    public MessageThread() {
        getStyleClass().add("message-thread");
        content.getStyleClass().add("message-thread-content");
        setContent(content);
        setFitToWidth(true);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        setFocusTraversable(true);
        setAccessibleText("Message history");
    }

    public void setZone(ZoneId zone) {
        this.zone = zone;
    }

    /** Clears the history for a newly opened conversation. */
    public void reset(String currentUserId) {
        this.currentUserId = currentUserId;
        content.getChildren().clear();
        shownIds.clear();
        lastDay = null;
        lastId = null;
    }

    /** Appends messages in ascending ID order; returns true if anything new was shown. */
    public boolean append(List<Message> messages) {
        boolean follow = isNearBottom() || !isVisible();
        boolean added = false;
        boolean mineAdded = false;
        for (Message message : messages) {
            if (!shownIds.add(message.id())) continue;
            LocalDate day = message.createdAt().atZone(zone).toLocalDate();
            if (!day.equals(lastDay)) {
                content.getChildren().add(new DayDivider(day, LocalDate.now(zone)));
                lastDay = day;
            }
            boolean mine = message.sender().id().equals(currentUserId);
            content.getChildren().add(new MessageBubble(message, mine, zone));
            if (lastId == null || Long.parseLong(message.id()) > Long.parseLong(lastId)) lastId = message.id();
            mineAdded |= mine;
            added = true;
        }
        if (added && (follow || mineAdded)) scrollToBottom();
        return added;
    }

    /** Highest message ID shown: the afterId cursor for the next poll. */
    public String lastMessageId() {
        return lastId;
    }

    public boolean isEmpty() {
        return shownIds.isEmpty();
    }

    public void scrollToBottom() {
        // Wait one pulse so the new bubbles are measured. Setting vmax when the value already reads vmax
        // is a no-op that leaves the old pixel position, so move off it first.
        Platform.runLater(() -> {
            applyCss();
            layout();
            setVvalue(getVmin());
            setVvalue(getVmax());
        });
    }

    private boolean isNearBottom() {
        return content.getChildren().isEmpty() || getVvalue() >= getVmax() - 0.02;
    }
}
