package iti.iwish.client.features.chat.shared.logic;

import iti.iwish.client.features.chat.shared.data.ChatApi;
import iti.iwish.client.features.chat.shared.model.Message;
import iti.iwish.client.features.chat.shared.model.PendingMessage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * Sends the queue's oldest message, one request at a time, so messages arrive in the order they were
 * written. A network problem or timeout keeps the message for the next tick (same clientMessageId, so no
 * duplicates). A refusal (400/403/404/409) removes it and reports it as not sent. A sign-out stops sending
 * and keeps the outbox for the next sign-in.
 */
public class MessageSender {
    /** Told about each message the server saved or refused. Called on the UI thread. */
    public interface Listener {
        void sent(PendingMessage pending, Message saved);

        /** @param error the refusal; ChatErrors.message(error) is the text to show */
        void failed(PendingMessage pending, Throwable error);
    }

    private final ChatApi api;
    private final OutgoingMessageQueue queue;
    private final Executor uiThread;
    private final List<Listener> listeners = new ArrayList<>();
    private boolean sending;
    private boolean stopped;

    /** @param uiThread runs results on the UI thread, e.g. Platform::runLater */
    public MessageSender(ChatApi api, OutgoingMessageQueue queue, Executor uiThread) {
        this.api = api;
        this.queue = queue;
        this.uiThread = uiThread;
    }

    public OutgoingMessageQueue queue() {
        return queue;
    }

    public void addListener(Listener listener) {
        listeners.add(listener);
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    /** Adds a checked message to the outbox. Call tick() after showing it to send it right away. */
    public PendingMessage enqueue(String conversationId, String text) {
        return queue.add(conversationId, ChatApi.normalizeBody(text));
    }

    /** Sends the oldest waiting message unless one is already on its way. Called on every poll tick. */
    public void tick() {
        if (stopped || sending) return;
        PendingMessage head = queue.head();
        if (head == null) return;
        sending = true;
        try {
            api.send(head.conversationId(), head.clientMessageId(), head.body())
                    .whenComplete((saved, error) -> uiThread.execute(() -> finish(head, saved, error)));
        } catch (RuntimeException invalid) {
            finish(head, null, invalid);
        }
    }

    public boolean isSending() {
        return sending;
    }

    /** Stops sending, e.g. on sign-out. Waiting messages stay in the outbox file. */
    public void stop() {
        stopped = true;
        listeners.clear();
    }

    private void finish(PendingMessage pending, Message saved, Throwable error) {
        sending = false;
        if (stopped) return;
        if (error == null) {
            queue.remove(pending.clientMessageId());
            for (Listener listener : List.copyOf(listeners)) listener.sent(pending, saved);
            tick();
        } else if (ChatErrors.isSignedOut(error)) {
            stop();
        } else if (ChatErrors.isRejected(error) || ChatErrors.unwrap(error) instanceof IllegalArgumentException) {
            queue.remove(pending.clientMessageId());
            for (Listener listener : List.copyOf(listeners)) listener.failed(pending, error);
            tick();
        }
        // Otherwise (offline, timeout, 5xx): keep it at the head and try again on the next tick.
    }
}
