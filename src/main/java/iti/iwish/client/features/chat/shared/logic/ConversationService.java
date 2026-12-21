package iti.iwish.client.features.chat.shared.logic;

import iti.iwish.client.features.chat.shared.data.ChatApi;
import iti.iwish.client.features.chat.shared.model.ChatPage;
import iti.iwish.client.features.chat.shared.model.Conversation;
import iti.iwish.client.features.chat.shared.model.ConversationKind;
import iti.iwish.client.features.chat.shared.model.Message;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Loads conversations and message history, following every page of the contract's afterId cursor. */
public class ConversationService {
    private final ChatApi api;

    public ConversationService(ChatApi api) {
        this.api = api;
    }

    /** Every conversation of one kind, all pages. */
    public CompletableFuture<List<Conversation>> loadAll(ConversationKind kind) {
        return loadConversations(null, new ArrayList<>()).thenApply(all ->
                all.stream().filter(conversation -> conversation.kind() == kind).toList());
    }

    /** The whole saved history of a conversation, oldest first. */
    public CompletableFuture<List<Message>> loadHistory(String conversationId) {
        return loadMessages(conversationId, null, new ArrayList<>());
    }

    /** Messages newer than lastMessageId (null means from the start). Called every poll tick. */
    public CompletableFuture<ChatPage<Message>> poll(String conversationId, String lastMessageId) {
        return api.messages(conversationId, lastMessageId);
    }

    /** Tells the server the user has seen everything up to lastShownMessageId. Failures are ignored. */
    public void markRead(String conversationId, String lastShownMessageId) {
        if (lastShownMessageId == null) return;
        try {
            api.markRead(conversationId, lastShownMessageId).exceptionally(error -> null);
        } catch (RuntimeException invalid) {
            // Nothing to mark: a bad ID never reaches the server.
        }
    }

    private CompletableFuture<List<Conversation>> loadConversations(String after, List<Conversation> found) {
        return api.conversations(after).thenCompose(page -> {
            found.addAll(page.items());
            if (page.nextAfterId() == null) return CompletableFuture.completedFuture(found);
            return loadConversations(page.nextAfterId(), found);
        });
    }

    private CompletableFuture<List<Message>> loadMessages(String conversationId, String after, List<Message> found) {
        return api.messages(conversationId, after).thenCompose(page -> {
            found.addAll(page.items());
            if (page.nextAfterId() == null) return CompletableFuture.completedFuture(found);
            return loadMessages(conversationId, page.nextAfterId(), found);
        });
    }
}
