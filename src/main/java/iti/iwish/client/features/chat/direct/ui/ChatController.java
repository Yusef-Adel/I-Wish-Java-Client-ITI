package iti.iwish.client.features.chat.direct.ui;

import iti.iwish.client.common.components.StateView;
import iti.iwish.client.features.chat.direct.logic.DirectChatService;
import iti.iwish.client.features.chat.seen.logic.SeenService;
import iti.iwish.client.features.chat.seen.ui.SeenLabel;
import iti.iwish.client.features.chat.shared.logic.ChatErrors;
import iti.iwish.client.features.chat.shared.logic.ConversationService;
import iti.iwish.client.features.chat.shared.logic.MessageSender;
import iti.iwish.client.features.chat.shared.model.ChatUser;
import iti.iwish.client.features.chat.shared.model.Conversation;
import iti.iwish.client.features.chat.shared.model.ConversationKind;
import iti.iwish.client.features.chat.shared.model.Message;
import iti.iwish.client.features.chat.shared.model.PendingMessage;
import iti.iwish.client.features.chat.shared.model.SendState;
import iti.iwish.client.features.chat.shared.ui.MessageBubble;
import iti.iwish.client.features.chat.shared.ui.MessageComposer;
import iti.iwish.client.features.chat.shared.ui.MessageThread;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.util.Duration;

/**
 * Direct messages screen. Loads the direct conversations, opens one, polls every 2 seconds with afterId,
 * and sends through the outbox (MessageSender), so unsent messages survive offline time and restarts.
 * Marks shown messages as read and shows "Sent" / "Seen" under my newest message. Close it when navigating away.
 * When a friendship ends (the server answers 403/404, or stops listing the chat), the chat stays in the
 * list greyed out, the open history stays readable but greyed, sending is turned off and queued messages
 * to that friend are dropped as not sent.
 */
public class ChatController implements AutoCloseable, MessageSender.Listener {
    static final Duration POLL_INTERVAL = Duration.seconds(2);
    static final Duration LIST_REFRESH_INTERVAL = Duration.seconds(10);

    @FXML private ConversationList conversationList;
    @FXML private ChatHeader header;
    @FXML private Label connectionNote;
    @FXML private MessageThread thread;
    @FXML private StateView threadState;
    @FXML private MessageComposer composer;

    private final ConversationService conversations;
    private final DirectChatService directChats;
    private final MessageSender sender;
    private final SeenService seen;
    private final ChatUser me;
    private final SeenLabel seenLabel = new SeenLabel();
    private final Timeline poller = new Timeline(new KeyFrame(POLL_INTERVAL, event -> poll()));
    private final Timeline listRefresher = new Timeline(new KeyFrame(LIST_REFRESH_INTERVAL, event -> refreshConversations()));

    private Conversation open;
    private long generation;
    private boolean polling;
    private boolean refreshing;
    private boolean closed;
    private String markedReadId;
    private MessageBubble seenBubble;

    /** @param me the signed-in user, used to place bubbles left or right */
    public ChatController(ConversationService conversations, DirectChatService directChats, MessageSender sender,
            SeenService seen, ChatUser me) {
        this.conversations = conversations;
        this.directChats = directChats;
        this.sender = sender;
        this.seen = seen;
        this.me = me;
        poller.setCycleCount(Animation.INDEFINITE);
        listRefresher.setCycleCount(Animation.INDEFINITE);
    }

    @FXML
    private void initialize() {
        conversationList.setOnSelect(this::openConversation);
        composer.setOnSend(this::send);
        sender.addListener(this);
        showNothingOpen();
        Platform.runLater(this::loadConversations);
        listRefresher.play();
    }

    /**
     * Entry point for other screens, e.g. "Message" on a friend's card (F02): creates or reuses the
     * direct conversation with that accepted friend, then opens it. A second tap while waiting is ignored.
     */
    public void openChatWith(ChatUser friend) {
        if (closed || friend == null) return;
        CompletableFuture<Conversation> request = directChats.open(friend);
        if (request == null) return;
        long current = ++generation;
        closeOpenConversation();
        threadState.showLoading("Opening your chat with " + friend.displayName() + "…");
        request.whenComplete((conversation, error) -> Platform.runLater(() -> {
            if (stale(current) || ChatErrors.sessionChanged(error)) return;
            if (error != null) {
                threadState.showError(ChatErrors.message(error), () -> openChatWith(friend));
                return;
            }
            conversationList.addIfMissing(conversation);
            openConversation(conversation);
        }));
    }

    /** Opens a conversation that is already known, e.g. a row in the list. */
    public void openConversation(Conversation conversation) {
        if (closed || conversation == null) return;
        long current = ++generation;
        open = conversation;
        poller.stop();
        polling = false;
        conversationList.select(conversation.id());
        header.setConversation(conversation);
        hideConnectionNote();
        seen.reset();
        markedReadId = null;
        seenBubble = null;
        thread.getStyleClass().remove("chat-ended");
        thread.reset(me);
        thread.setVisible(false);
        threadState.showLoading("Loading messages…");
        composer.clear();
        composer.setDisable(true);

        conversations.loadHistory(conversation.id()).whenComplete((messages, error) -> Platform.runLater(() -> {
            if (stale(current) || ChatErrors.sessionChanged(error)) return;
            if (ChatErrors.isChatClosed(error)) {
                endChat(conversation);
                return;
            }
            if (error != null) {
                threadState.showError(ChatErrors.message(error), () -> openConversation(conversation));
                return;
            }
            thread.append(messages);
            for (PendingMessage pending : sender.queue().forConversation(conversation.id())) {
                thread.showPending(pending, SendState.SENDING);
            }
            showHistoryOrEmpty();
            afterNewMessages();
            composer.setDisable(false);
            composer.focusInput();
            poller.play();
            sender.tick();
        }));
    }

    @Override
    public void close() {
        closed = true;
        generation++;
        poller.stop();
        listRefresher.stop();
        sender.removeListener(this);
    }

    @Override
    public void sent(PendingMessage pending, Message saved) {
        if (closed || open == null || !open.id().equals(pending.conversationId())) return;
        thread.confirm(pending.clientMessageId(), saved);
        showHistoryOrEmpty();
        afterNewMessages();
    }

    @Override
    public void failed(PendingMessage pending, Throwable error) {
        if (closed || open == null || !open.id().equals(pending.conversationId())) return;
        thread.showPending(pending, SendState.FAILED);
        if (ChatErrors.isChatClosed(error)) endChat(open);
        else composer.showError(ChatErrors.message(error));
    }

    private void loadConversations() {
        if (closed) return;
        conversationList.showLoading();
        conversations.loadAll(ConversationKind.DIRECT).whenComplete((list, error) -> Platform.runLater(() -> {
            if (closed || ChatErrors.sessionChanged(error)) return;
            if (error != null) {
                conversationList.showError(ChatErrors.message(error), this::loadConversations);
                return;
            }
            conversationList.setConversations(list);
            if (open != null) keepOpenChatListed();
            else if (!directChats.isOpening() && list.isEmpty() && conversationList.activeIds().isEmpty()) {
                threadState.showEmpty("No conversations yet",
                        "Open a friend's profile and choose Message to plan gifts together.");
            }
        }));
    }

    /** A chat just started from a friend's card can be newer than the list the server answered with. */
    private void keepOpenChatListed() {
        if (!conversationList.isEnded(open.id())) conversationList.addIfMissing(open);
        conversationList.select(open.id());
    }

    /**
     * Quietly reloads the list, so an unfriend shows up even when that chat isn't open: a chat the server
     * stops listing has ended. Errors are ignored here; the next refresh tries again.
     */
    private void refreshConversations() {
        if (closed || refreshing) return;
        refreshing = true;
        List<String> before = conversationList.activeIds();
        List<Conversation> shown = new ArrayList<>(conversationList.conversations());
        conversations.loadAll(ConversationKind.DIRECT).whenComplete((list, error) -> Platform.runLater(() -> {
            refreshing = false;
            if (closed || error != null) return;
            Set<String> listed = new HashSet<>();
            for (Conversation conversation : list) listed.add(conversation.id());
            if (listed.equals(new HashSet<>(before))) return;
            for (Conversation conversation : shown) {
                if (before.contains(conversation.id()) && !listed.contains(conversation.id())) {
                    conversationList.markEnded(conversation);
                }
            }
            boolean openHadEnded = open != null && conversationList.isEnded(open.id());
            conversationList.setConversations(list);
            if (open == null) return;
            keepOpenChatListed();
            if (openHadEnded && listed.contains(open.id())) {
                openConversation(open); // friends again: bring the open chat back to life
                return;
            }
            if (!listed.contains(open.id()) && conversationList.isEnded(open.id())) endChat(open);
        }));
    }

    private void poll() {
        if (closed || open == null || polling) return;
        sender.tick();
        polling = true;
        long current = generation;
        String conversationId = open.id();
        conversations.poll(conversationId, thread.pollCursor()).whenComplete((page, error) -> Platform.runLater(() -> {
            polling = false;
            if (stale(current) || ChatErrors.sessionChanged(error)) return;
            if (error != null) {
                showPollError(conversationId, error);
                return;
            }
            hideConnectionNote();
            if (thread.append(page.items())) showHistoryOrEmpty();
            afterNewMessages();
        }));
    }

    /** Marks the newest shown message as read and refreshes "Sent" / "Seen" under my newest message. */
    private void afterNewMessages() {
        String lastId = thread.pollCursor();
        if (lastId != null && !lastId.equals(markedReadId)) {
            markedReadId = lastId;
            conversations.markRead(open.id(), lastId);
        }
        updateSeenLabel();
    }

    private void updateSeenLabel() {
        MessageBubble last = thread.lastBubble();
        if (last != seenBubble) {
            if (seenBubble != null) seenBubble.setStatus(null);
            seenBubble = last != null && last.isMine() ? last : null;
            if (seenBubble != null) seenBubble.setStatus(seenLabel);
        }
        if (seenBubble == null) return;
        String messageId = last.message().id();
        seenLabel.setSeen(seen.isSeen(messageId));
        if (seen.isSeen(messageId)) return;
        long current = generation;
        var check = seen.checkMyLastMessage(open.id(), messageId);
        if (check == null) return;
        check.thenAccept(isSeen -> Platform.runLater(() -> {
            if (!stale(current) && isSeen && messageId.equals(thread.lastMessageId())) seenLabel.setSeen(true);
        }));
    }

    private void showPollError(String conversationId, Throwable error) {
        if (ChatErrors.isChatClosed(error)) {
            endChat(open);
            return;
        }
        if (!ChatErrors.isAccessLost(error)) {
            showConnectionNote(ChatErrors.OFFLINE_POLLING);
            return;
        }
        poller.stop();
        composer.setDisable(true);
        showConnectionNote(ChatErrors.message(error));
        for (PendingMessage pending : sender.queue().removeConversation(conversationId)) {
            thread.showPending(pending, SendState.FAILED);
        }
    }

    /**
     * The friendship ended: keep the chat in the list greyed out and, if it is open, keep its history on
     * screen but greyed and read-only, turn sending off, drop its queued messages and reload the list.
     */
    private void endChat(Conversation conversation) {
        if (closed || conversation == null) return;
        boolean wasEnded = conversationList.isEnded(conversation.id());
        conversationList.markEnded(conversation);
        if (open == null || !open.id().equals(conversation.id())) return;
        poller.stop();
        polling = false;
        composer.clear();
        composer.setDisable(true);
        for (PendingMessage pending : sender.queue().removeConversation(conversation.id())) {
            thread.showPending(pending, SendState.FAILED);
        }
        showConnectionNote(ChatErrors.friendshipEnded(conversation.friend().displayName()));
        if (!connectionNote.getStyleClass().contains("chat-ended-note")) connectionNote.getStyleClass().add("chat-ended-note");
        if (!thread.getStyleClass().contains("chat-ended")) thread.getStyleClass().add("chat-ended");
        if (thread.isEmpty()) {
            thread.setVisible(false);
            threadState.showEmpty("You're no longer friends",
                    "You can't send messages to " + conversation.friend().displayName() + " any more.");
        } else {
            threadState.hide();
            thread.setVisible(true);
        }
        if (!wasEnded) refreshConversations();
    }

    private void send(String body) {
        if (open == null || conversationList.isEnded(open.id())) return;
        try {
            PendingMessage pending = sender.enqueue(open.id(), body);
            composer.clear();
            thread.showPending(pending, SendState.SENDING);
            showHistoryOrEmpty();
            composer.focusInput();
            sender.tick();
        } catch (RuntimeException error) {
            composer.showError(ChatErrors.message(error));
        }
    }

    /** Leaves the open conversation, so a failed open never shows under another friend's header. */
    private void closeOpenConversation() {
        open = null;
        poller.stop();
        polling = false;
        conversationList.clearSelection();
        header.setConversation(null);
        hideConnectionNote();
        thread.setVisible(false);
        composer.clear();
        composer.setDisable(true);
    }

    private void showNothingOpen() {
        header.setConversation(null);
        thread.setVisible(false);
        composer.setDisable(true);
        threadState.showEmpty("Pick a conversation", "Choose a friend on the left to see your saved messages.");
    }

    private void showHistoryOrEmpty() {
        if (thread.isEmpty()) {
            thread.setVisible(false);
            threadState.showEmpty("Say hello to " + open.friend().displayName(),
                    "Messages are saved, so you can pick up where you left off.");
        } else {
            threadState.hide();
            thread.setVisible(true);
        }
    }

    private void showConnectionNote(String text) {
        connectionNote.setText(text);
        connectionNote.setVisible(true);
        connectionNote.setManaged(true);
    }

    private void hideConnectionNote() {
        connectionNote.getStyleClass().remove("chat-ended-note");
        connectionNote.setVisible(false);
        connectionNote.setManaged(false);
    }

    private boolean stale(long expectedGeneration) {
        return closed || expectedGeneration != generation;
    }
}
