package iti.iwish.client.features.chat.shared.logic;

import iti.iwish.client.features.chat.shared.data.OutboxFile;
import iti.iwish.client.features.chat.shared.model.PendingMessage;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * First-in, first-out list of messages waiting for the server, keyed by clientMessageId.
 * Every change is saved to the outbox file. Use it from the JavaFX thread only.
 */
public class OutgoingMessageQueue {
    private final OutboxFile file;
    private final List<PendingMessage> messages = new ArrayList<>();

    public OutgoingMessageQueue(OutboxFile file) {
        this.file = file;
        messages.addAll(file.load());
    }

    /** Adds a new message at the end with a fresh clientMessageId and returns it. */
    public PendingMessage add(String conversationId, String body) {
        PendingMessage message = new PendingMessage(conversationId, UUID.randomUUID().toString(), body,
                Instant.now().toString());
        messages.add(message);
        save();
        return message;
    }

    /** The oldest waiting message, or null when the queue is empty. */
    public PendingMessage head() {
        return messages.isEmpty() ? null : messages.get(0);
    }

    public boolean remove(String clientMessageId) {
        boolean removed = messages.removeIf(message -> message.clientMessageId().equals(clientMessageId));
        if (removed) save();
        return removed;
    }

    /** Removes and returns every waiting message of one conversation, e.g. when access to it is lost. */
    public List<PendingMessage> removeConversation(String conversationId) {
        List<PendingMessage> removed = forConversation(conversationId);
        if (!removed.isEmpty()) {
            messages.removeAll(removed);
            save();
        }
        return removed;
    }

    public List<PendingMessage> forConversation(String conversationId) {
        return messages.stream().filter(message -> message.conversationId().equals(conversationId)).toList();
    }

    public boolean isEmpty() {
        return messages.isEmpty();
    }

    public int size() {
        return messages.size();
    }

    /**
     * A full disk or a locked file must not break chatting: the message still waits in memory and is sent,
     * it just would not survive a restart. The next change tries to save again.
     */
    private void save() {
        try {
            file.save(List.copyOf(messages));
        } catch (UncheckedIOException failure) {
            System.err.println("Unsent chat messages could not be saved to disk.");
        }
    }
}
