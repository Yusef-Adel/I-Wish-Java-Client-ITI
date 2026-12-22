package iti.iwish.client.features.chat.shared.ui;

import iti.iwish.client.common.components.FxmlComponent;
import iti.iwish.client.features.chat.shared.model.ChatUser;
import iti.iwish.client.features.chat.shared.model.Message;
import iti.iwish.client.features.chat.shared.model.PendingMessage;
import iti.iwish.client.features.chat.shared.model.SendState;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;

/**
 * Scrollable history: saved messages with day dividers, then the user's unsent messages at the bottom
 * ("Sending…" or "Not sent") until the server confirms them.
 */
public class MessageThread extends ScrollPane {
    @FXML private VBox history;
    @FXML private VBox pending;
    private final Set<String> shownIds = new HashSet<>();
    private final Map<String, MessageBubble> pendingBubbles = new LinkedHashMap<>();
    private ZoneId zone = ZoneId.systemDefault();
    private ChatUser me;
    private LocalDate lastDay;
    private String lastId;
    private String pollCursor;
    private MessageBubble lastBubble;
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

    public void reset(ChatUser me) {
        this.me = me;
        history.getChildren().clear();
        pending.getChildren().clear();
        shownIds.clear();
        pendingBubbles.clear();
        lastDay = null;
        lastId = null;
        pollCursor = null;
        lastBubble = null;
    }

    /**
     * Adds a page from the server (history or poll) and moves the poll cursor to its end.
     * Returns true when something was added.
     */
    public boolean append(List<Message> messages) {
        for (Message message : messages) {
            if (pollCursor == null || isAfter(message.id(), pollCursor)) pollCursor = message.id();
        }
        return show(messages);
    }

    /** Shows saved messages that are not shown yet, each at its place in ID order. */
    private boolean show(List<Message> messages) {
        boolean follow = isNearBottom() || !isVisible();
        boolean added = false;
        boolean mineAdded = false;
        for (Message message : messages) {
            if (!shownIds.add(message.id())) continue;
            boolean mine = isMine(message);
            MessageBubble bubble = new MessageBubble(message, mine, zone);
            if (senderNames) bubble.showSenderName();
            if (lastId == null || isAfter(message.id(), lastId)) addLast(bubble);
            else insertInOrder(bubble);
            mineAdded |= mine;
            added = true;
        }
        if (added && (follow || mineAdded)) scrollToBottom();
        return added;
    }

    private void addLast(MessageBubble bubble) {
        LocalDate day = dayOf(bubble);
        if (!day.equals(lastDay)) {
            history.getChildren().add(new DayDivider(day, LocalDate.now(zone)));
            lastDay = day;
        }
        history.getChildren().add(bubble);
        lastId = bubble.message().id();
        lastBubble = bubble;
    }

    /** A message older than the newest one shown, e.g. the friend's message saved just before mine. */
    private void insertInOrder(MessageBubble bubble) {
        List<Node> nodes = history.getChildren();
        int index = nodes.size();
        LocalDate dayBefore = null;
        while (index > 0) {
            if (nodes.get(index - 1) instanceof MessageBubble shown && isAfter(bubble.message().id(), shown.message().id())) {
                dayBefore = dayOf(shown);
                break;
            }
            index--;
        }
        LocalDate day = dayOf(bubble);
        if (!day.equals(dayBefore)) {
            boolean dividerIsThere = index + 1 < nodes.size() && nodes.get(index) instanceof DayDivider
                    && nodes.get(index + 1) instanceof MessageBubble next && day.equals(dayOf(next));
            if (!dividerIsThere) nodes.add(index, new DayDivider(day, LocalDate.now(zone)));
            index++;
        }
        nodes.add(index, bubble);
    }

    private LocalDate dayOf(MessageBubble bubble) {
        return bubble.message().createdAt().atZone(zone).toLocalDate();
    }

    private static boolean isAfter(String id, String otherId) {
        return Long.parseLong(id) > Long.parseLong(otherId);
    }

    /** Shows a message that is waiting for the server, below the saved history. */
    public void showPending(PendingMessage message, SendState state) {
        MessageBubble bubble = pendingBubbles.get(message.clientMessageId());
        if (bubble == null) {
            Message draft = new Message(null, message.conversationId(), me, message.body(),
                    Instant.parse(message.createdAt()));
            bubble = new MessageBubble(draft, true, zone);
            pendingBubbles.put(message.clientMessageId(), bubble);
            pending.getChildren().add(bubble);
        }
        Label label = new Label(state.label());
        label.getStyleClass().addAll("message-status", state == SendState.FAILED ? "message-failed" : "message-sending");
        bubble.setStatus(label);
        scrollToBottom();
    }

    /**
     * The server saved a waiting message: drop its draft bubble and show the saved one in order.
     * The poll cursor stays: the friend may have sent something just before it that is not shown yet.
     */
    public void confirm(String clientMessageId, Message saved) {
        MessageBubble bubble = pendingBubbles.remove(clientMessageId);
        if (bubble != null) pending.getChildren().remove(bubble);
        show(List.of(saved));
    }

    public boolean hasPending(String clientMessageId) {
        return pendingBubbles.containsKey(clientMessageId);
    }

    public String lastMessageId() {
        return lastId;
    }

    /** Everything up to this ID came from the server's history or polls; the next poll starts after it. */
    public String pollCursor() {
        return pollCursor;
    }

    /** Bubble of the newest saved message, or null. */
    public MessageBubble lastBubble() {
        return lastBubble;
    }

    public boolean isEmpty() {
        return shownIds.isEmpty() && pendingBubbles.isEmpty();
    }

    public void scrollToBottom() {
        Platform.runLater(() -> {
            applyCss();
            layout();
            setVvalue(getVmin());
            setVvalue(getVmax());
        });
    }

    private boolean isMine(Message message) {
        return me != null && message.sender().id().equals(me.id());
    }

    private boolean isNearBottom() {
        return history.getChildren().isEmpty() || getVvalue() >= getVmax() - 0.02;
    }
}
