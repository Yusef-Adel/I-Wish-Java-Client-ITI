package iti.iwish.client.features.chat;

import iti.iwish.client.common.components.StateView;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import iti.iwish.client.common.http.ApiException;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.util.Duration;

/**
 * Direct messages screen. Loads conversations, opens one, keeps it fresh by polling every ~2 seconds
 * with afterId (contract), and sends with a retry-safe clientMessageId. Close it when navigating away.
 */
public class ChatController implements AutoCloseable {
    static final Duration POLL_INTERVAL = Duration.seconds(2);

    @FXML private ConversationList conversationList;
    @FXML private ChatHeader header;
    @FXML private Label connectionNote;
    @FXML private MessageThread thread;
    @FXML private StateView threadState;
    @FXML private MessageComposer composer;

    private final ChatApi api;
    private final String currentUserId;
    private final Timeline poller = new Timeline(new KeyFrame(POLL_INTERVAL, event -> poll()));

    private Conversation open;
    private long generation;
    private boolean polling;
    private boolean closed;
    private String pendingBody;
    private String pendingClientId;

    /** @param currentUserId signed-in user's ID (from the session), used only to place bubbles left or right. */
    public ChatController(ChatApi api, String currentUserId) {
        this.api = api;
        this.currentUserId = currentUserId;
        poller.setCycleCount(Animation.INDEFINITE);
    }

    @FXML
    private void initialize() {
        conversationList.setOnSelect(this::openConversation);
        composer.setOnSend(this::send);
        showNothingOpen();
        Platform.runLater(this::loadConversations);
    }

    /**
     * Entry point for other screens, e.g. "Message" on a friend's profile (F02): creates or reuses the
     * direct conversation with that accepted friend, then opens it.
     */
    public void openChatWith(ChatUser friend) {
        if (closed || friend == null) return;
        long current = ++generation;
        threadState.showLoading("Opening your chat with " + friend.displayName() + "…");
        try {
            api.openDirect(friend.id()).whenComplete((conversation, error) -> Platform.runLater(() -> {
                if (stale(current) || sessionChanged(error)) return;
                if (error != null) {
                    threadState.showError(message(error), () -> openChatWith(friend));
                    return;
                }
                conversationList.addIfMissing(conversation);
                openConversation(conversation);
            }));
        } catch (RuntimeException error) {
            threadState.showError(message(error), () -> openChatWith(friend));
        }
    }

    /** Opens a conversation that is already known, e.g. a row in the list. */
    public void openConversation(Conversation conversation) {
        if (closed || conversation == null) return;
        long current = ++generation;
        open = conversation;
        poller.stop();
        polling = false;
        pendingBody = null;
        pendingClientId = null;
        conversationList.select(conversation.id());
        header.setConversation(conversation);
        hideConnectionNote();
        thread.reset(currentUserId);
        showThread(false);
        threadState.showLoading("Loading messages…");
        composer.setSending(false);
        composer.clear();
        composer.setDisable(true);

        loadHistory(conversation.id(), null, new ArrayList<>()).whenComplete((messages, error) -> Platform.runLater(() -> {
            if (stale(current) || sessionChanged(error)) return;
            if (error != null) {
                threadState.showError(message(error), () -> openConversation(conversation));
                return;
            }
            thread.append(messages);
            showHistoryOrEmpty();
            composer.setDisable(false);
            composer.focusInput();
            poller.play();
        }));
    }

    @Override
    public void close() {
        closed = true;
        generation++;
        poller.stop();
    }

    private void loadConversations() {
        if (closed) return;
        conversationList.showLoading();
        try {
            loadAllConversations(null, new ArrayList<>()).whenComplete((conversations, error) -> Platform.runLater(() -> {
                if (closed || sessionChanged(error)) return;
                if (error != null) {
                    conversationList.showError(message(error), this::loadConversations);
                    return;
                }
                conversationList.setConversations(conversations);
                if (open != null) conversationList.select(open.id());
                else if (conversations.isEmpty()) {
                    threadState.showEmpty("No conversations yet",
                            "Open a friend's profile and choose Message to plan gifts together.");
                }
            }));
        } catch (RuntimeException error) {
            conversationList.showError(message(error), this::loadConversations);
        }
    }

    private CompletableFuture<List<Conversation>> loadAllConversations(String after, List<Conversation> found) {
        return api.conversations(after).thenCompose(page -> {
            found.addAll(page.items());
            return page.nextAfterId() == null ? CompletableFuture.completedFuture(found)
                    : loadAllConversations(page.nextAfterId(), found);
        });
    }

    private CompletableFuture<List<Message>> loadHistory(String conversationId, String after, List<Message> found) {
        return api.messages(conversationId, after).thenCompose(page -> {
            found.addAll(page.items());
            return page.nextAfterId() == null ? CompletableFuture.completedFuture(found)
                    : loadHistory(conversationId, page.nextAfterId(), found);
        });
    }

    private void poll() {
        if (closed || open == null || polling) return;
        polling = true;
        long current = generation;
        String conversationId = open.id();
        api.messages(conversationId, thread.lastMessageId()).whenComplete((page, error) -> Platform.runLater(() -> {
            polling = false;
            if (stale(current) || sessionChanged(error)) return;
            if (error != null) {
                if (isAccessLost(error)) {
                    poller.stop();
                    composer.setDisable(true);
                }
                showConnectionNote(isAccessLost(error) ? message(error)
                        : "Can't reach the server. New messages will show up when you're back online.");
                return;
            }
            hideConnectionNote();
            if (thread.append(page.items())) showHistoryOrEmpty();
        }));
    }

    private void send(String body) {
        if (open == null) return;
        // Same text after an uncertain failure → same clientMessageId, so the server never saves it twice.
        if (!body.equals(pendingBody)) {
            pendingBody = body;
            pendingClientId = UUID.randomUUID().toString();
        }
        long current = generation;
        composer.setSending(true);
        try {
            api.send(open.id(), pendingClientId, body).whenComplete((saved, error) -> Platform.runLater(() -> {
                if (stale(current) || sessionChanged(error)) return;
                composer.setSending(false);
                if (error != null) {
                    if (unwrap(error) instanceof ApiException api && "IDEMPOTENCY_CONFLICT".equals(api.code())) {
                        pendingBody = null;
                    }
                    composer.showError(message(error));
                    return;
                }
                pendingBody = null;
                pendingClientId = null;
                composer.clear();
                thread.append(List.of(saved));
                showHistoryOrEmpty();
                composer.focusInput();
            }));
        } catch (RuntimeException error) {
            composer.setSending(false);
            composer.showError(message(error));
        }
    }

    private void showNothingOpen() {
        header.setConversation(null);
        showThread(false);
        composer.setDisable(true);
        threadState.showEmpty("Pick a conversation", "Choose a friend on the left to see your saved messages.");
    }

    private void showHistoryOrEmpty() {
        if (thread.isEmpty()) {
            showThread(false);
            threadState.showEmpty("Say hello to " + open.friend().displayName(),
                    "Messages are saved, so you can pick up where you left off.");
        } else {
            threadState.hide();
            showThread(true);
        }
    }

    private void showThread(boolean shown) {
        thread.setVisible(shown);
    }

    private void showConnectionNote(String text) {
        connectionNote.setText(text);
        connectionNote.setVisible(true);
        connectionNote.setManaged(true);
    }

    private void hideConnectionNote() {
        connectionNote.setVisible(false);
        connectionNote.setManaged(false);
    }

    private boolean stale(long expectedGeneration) {
        return closed || expectedGeneration != generation;
    }

    /** A response from a sign-out or replaced session: the application is already showing login. */
    private static boolean sessionChanged(Throwable error) {
        return error != null && unwrap(error) instanceof CancellationException;
    }

    private static boolean isAccessLost(Throwable error) {
        Throwable cause = unwrap(error);
        return cause instanceof ApiException api && (api.status() == 401 || api.status() == 403 || api.status() == 404);
    }

    private static Throwable unwrap(Throwable error) {
        while (error instanceof CompletionException && error.getCause() != null) error = error.getCause();
        return error;
    }

    static String message(Throwable error) {
        Throwable cause = unwrap(error);
        if (cause instanceof ApiException api) {
            return switch (api.status()) {
                case 401 -> "Your session has ended. Sign in again to keep chatting.";
                case 403, 404 -> "This conversation isn't available. You may no longer be friends.";
                default -> api.getMessage();
            };
        }
        if (cause instanceof IllegalArgumentException invalid) return invalid.getMessage();
        return "Can't reach the server. Check your connection and try again.";
    }
}
