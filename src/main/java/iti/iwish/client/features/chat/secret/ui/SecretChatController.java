package iti.iwish.client.features.chat.secret.ui;

import iti.iwish.client.common.components.SearchField;
import iti.iwish.client.common.components.StateView;
import iti.iwish.client.features.chat.secret.logic.SecretChatService;
import iti.iwish.client.features.chat.secret.model.SecretChat;
import iti.iwish.client.features.chat.shared.logic.ChatErrors;
import iti.iwish.client.features.chat.shared.logic.ConversationService;
import iti.iwish.client.features.chat.shared.logic.MessageSender;
import iti.iwish.client.features.chat.shared.model.ChatUser;
import iti.iwish.client.features.chat.shared.model.Message;
import iti.iwish.client.features.chat.shared.model.PendingMessage;
import iti.iwish.client.features.chat.shared.model.SendState;
import iti.iwish.client.features.chat.shared.ui.MessageComposer;
import iti.iwish.client.features.chat.shared.ui.MessageThread;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Secret gift chats (F11): lists the user's SECRET conversations, opens one, polls every 2 seconds and
 * sends through the outbox. Shows each sender's name. Close it when navigating away.
 */
public final class SecretChatController implements AutoCloseable, MessageSender.Listener {
    static final Duration POLL_INTERVAL = Duration.seconds(2);

    @FXML private SearchField search;
    @FXML private StateView listState;
    @FXML private ScrollPane scroller;
    @FXML private VBox rows;
    @FXML private SecretChatHeader header;
    @FXML private Label privacyNote;
    @FXML private Label connectionNote;
    @FXML private MessageThread thread;
    @FXML private StateView threadState;
    @FXML private MessageComposer composer;

    private final ConversationService conversations;
    private final SecretChatService secretChats;
    private final MessageSender sender;
    private final ChatUser me;
    private final ToggleGroup group = new ToggleGroup();
    private final List<SecretChatRow> allRows = new ArrayList<>();
    private final Timeline poller = new Timeline(new KeyFrame(POLL_INTERVAL, event -> poll()));
    private SecretChat open;
    private long generation;
    private boolean polling;
    private boolean closed;
    private boolean muted;
    private String markedReadId;

    public SecretChatController(ConversationService conversations, SecretChatService secretChats, MessageSender sender,
            ChatUser me) {
        this.conversations = conversations;
        this.secretChats = secretChats;
        this.sender = sender;
        this.me = me;
        poller.setCycleCount(Animation.INDEFINITE);
    }

    @FXML
    private void initialize() {
        thread.setShowSenderNames(true);
        composer.setOnSend(this::send);
        search.textProperty().addListener((observable, old, query) -> applyFilter());
        group.selectedToggleProperty().addListener((observable, previous, selected) -> {
            if (selected == null && allRows.contains(previous) && open != null) group.selectToggle(previous);
            else if (!muted && selected instanceof SecretChatRow row && selected != previous) openChat(row.chat());
        });
        sender.addListener(this);
        showNothingOpen();
        Platform.runLater(this::loadChats);
    }

    /**
     * Entry point for the wishlist screen (F05): joins (or creates) the secret chat of a friend's wish item
     * and opens it. A second tap while waiting is ignored.
     */
    public void openSecretChat(String wishItemId) {
        if (closed) return;
        CompletableFuture<SecretChat> request = secretChats.openSecretChat(wishItemId);
        if (request == null) return;
        long current = ++generation;
        closeOpenChat();
        threadState.showLoading("Opening the secret chat…");
        request.whenComplete((chat, error) -> Platform.runLater(() -> {
            if (stale(current) || ChatErrors.sessionChanged(error)) return;
            if (error != null) {
                threadState.showError(SecretChatService.openError(error), () -> openSecretChat(wishItemId));
                return;
            }
            addIfMissing(chat);
            openChat(chat);
        }));
    }

    /** Opens a chat that is already known, e.g. a row in the list. */
    public void openChat(SecretChat chat) {
        if (closed || chat == null) return;
        long current = ++generation;
        open = chat;
        poller.stop();
        polling = false;
        select(chat.id());
        header.setChat(chat);
        showNote(privacyNote, true);
        hideConnectionNote();
        markedReadId = null;
        thread.getStyleClass().remove("chat-ended");
        thread.reset(me);
        thread.setVisible(false);
        threadState.showLoading("Loading messages…");
        composer.clear();
        composer.setDisable(true);

        conversations.loadHistory(chat.id()).whenComplete((messages, error) -> Platform.runLater(() -> {
            if (stale(current) || ChatErrors.sessionChanged(error)) return;
            if (error != null) {
                threadState.showError(ChatErrors.message(error), () -> openChat(chat));
                return;
            }
            thread.append(messages);
            for (PendingMessage pending : sender.queue().forConversation(chat.id())) {
                thread.showPending(pending, SendState.SENDING);
            }
            showHistoryOrEmpty();
            markRead();
            thread.scrollToBottom();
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
        sender.removeListener(this);
    }

    @Override
    public void sent(PendingMessage pending, Message saved) {
        if (closed || open == null || !open.id().equals(pending.conversationId())) return;
        thread.confirm(pending.clientMessageId(), saved);
        showHistoryOrEmpty();
        markRead();
    }

    @Override
    public void failed(PendingMessage pending, Throwable error) {
        if (closed || open == null || !open.id().equals(pending.conversationId())) return;
        thread.showPending(pending, SendState.FAILED);
        if (ChatErrors.isChatClosed(error)) showPollError(open.id(), error);
        else composer.showError(ChatErrors.message(error));
    }

    private void loadChats() {
        if (closed) return;
        showListState();
        listState.showLoading("Loading your secret chats…");
        secretChats.listSecretChats().whenComplete((chats, error) -> Platform.runLater(() -> {
            if (closed || ChatErrors.sessionChanged(error)) return;
            if (error != null) {
                showListState();
                listState.showError(ChatErrors.message(error), this::loadChats);
                return;
            }
            allRows.clear();
            group.getToggles().clear();
            for (SecretChat chat : chats) addRow(chat);
            applyFilter();
            if (open != null) {
                addIfMissing(open); // just started from a wish card: it can be newer than this list
                select(open.id());
            }
        }));
    }

    private void poll() {
        if (closed || open == null || polling) return;
        sender.tick();
        polling = true;
        long current = generation;
        String chatId = open.id();
        conversations.poll(chatId, thread.pollCursor()).whenComplete((page, error) -> Platform.runLater(() -> {
            polling = false;
            if (stale(current) || ChatErrors.sessionChanged(error)) return;
            if (error != null) {
                showPollError(chatId, error);
                return;
            }
            hideConnectionNote();
            if (thread.append(page.items())) showHistoryOrEmpty();
            markRead();
        }));
    }

    /** Tells the server the newest shown message was read (no "Seen" label in secret chats). */
    private void markRead() {
        String lastId = thread.pollCursor();
        if (lastId == null || lastId.equals(markedReadId)) return;
        markedReadId = lastId;
        conversations.markRead(open.id(), lastId);
    }

    private void showPollError(String chatId, Throwable error) {
        if (!ChatErrors.isAccessLost(error)) {
            showConnectionNote(ChatErrors.OFFLINE_POLLING);
            return;
        }
        poller.stop();
        composer.clear();
        composer.setDisable(true);
        showConnectionNote("You can't use this secret chat any more. You may no longer be friends with the owner, "
                + "or the item was removed. You can still read the old messages.");
        if (!connectionNote.getStyleClass().contains("chat-ended-note")) connectionNote.getStyleClass().add("chat-ended-note");
        if (!thread.getStyleClass().contains("chat-ended")) thread.getStyleClass().add("chat-ended");
        for (PendingMessage pending : sender.queue().removeConversation(chatId)) {
            thread.showPending(pending, SendState.FAILED);
        }
    }

    private void send(String body) {
        if (open == null) return;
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

    private void addRow(SecretChat chat) {
        SecretChatRow row = new SecretChatRow(chat);
        row.setToggleGroup(group);
        allRows.add(row);
    }

    private void addIfMissing(SecretChat chat) {
        if (allRows.stream().noneMatch(row -> row.chat().id().equals(chat.id()))) {
            addRow(chat);
            applyFilter();
        }
    }

    private void select(String chatId) {
        muted = true;
        try {
            for (SecretChatRow row : allRows) if (row.chat().id().equals(chatId)) row.setSelected(true);
        } finally {
            muted = false;
        }
    }

    /** Leaves the open chat, so a failed open never shows under another chat's header. */
    private void closeOpenChat() {
        open = null;
        poller.stop();
        polling = false;
        group.selectToggle(null);
        header.setChat(null);
        showNote(privacyNote, false);
        hideConnectionNote();
        thread.setVisible(false);
        composer.clear();
        composer.setDisable(true);
    }

    private void showNothingOpen() {
        header.setChat(null);
        showNote(privacyNote, false);
        thread.setVisible(false);
        composer.setDisable(true);
        threadState.showEmpty("Pick a secret chat", "Plan a gift with friends without the owner seeing it.");
    }

    private void showHistoryOrEmpty() {
        if (thread.isEmpty()) {
            thread.setVisible(false);
            threadState.showEmpty("Start planning", "Say something about " + open.title() + ".");
        } else {
            threadState.hide();
            thread.setVisible(true);
        }
    }

    private void applyFilter() {
        String query = search.getText() == null ? "" : search.getText();
        rows.getChildren().setAll(allRows.stream().filter(row -> row.matches(query)).toList());
        boolean empty = rows.getChildren().isEmpty();
        scroller.setVisible(!empty);
        scroller.setManaged(!empty);
        if (allRows.isEmpty()) listState.showEmpty("No secret chats yet", "Start one from a friend's wish item.");
        else if (empty) listState.showEmpty("No chats match", "Try another item number.");
        else listState.hide();
    }

    private void showListState() {
        scroller.setVisible(false);
        scroller.setManaged(false);
    }

    private void showConnectionNote(String text) {
        connectionNote.setText(text);
        showNote(connectionNote, true);
    }

    private void hideConnectionNote() {
        connectionNote.getStyleClass().remove("chat-ended-note");
        showNote(connectionNote, false);
    }

    private static void showNote(Label note, boolean shown) {
        note.setVisible(shown);
        note.setManaged(shown);
    }

    private boolean stale(long expectedGeneration) {
        return closed || expectedGeneration != generation;
    }
}
