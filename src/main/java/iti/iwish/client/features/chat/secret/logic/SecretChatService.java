package iti.iwish.client.features.chat.secret.logic;

import iti.iwish.client.features.chat.secret.data.SecretChatApi;
import iti.iwish.client.features.chat.secret.model.SecretChat;
import iti.iwish.client.features.chat.shared.logic.ChatErrors;
import iti.iwish.client.features.chat.shared.logic.ConversationService;
import iti.iwish.client.features.chat.shared.model.ConversationKind;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Lists the user's secret gift chats and opens (joins) the chat of a wish item. While one open request is
 * waiting, another tap is ignored; ApiClient's 10 s timeout always releases the guard.
 */
public class SecretChatService {
    private final SecretChatApi api;
    private final ConversationService conversations;
    private volatile boolean opening;

    public SecretChatService(SecretChatApi api, ConversationService conversations) {
        this.api = api;
        this.conversations = conversations;
    }

    public CompletableFuture<List<SecretChat>> listSecretChats() {
        return conversations.loadAll(ConversationKind.SECRET)
                .thenApply(list -> list.stream().map(SecretChat::from).toList());
    }

    /** @return the request, or null when an open request is already waiting. Call from the UI thread. */
    public CompletableFuture<SecretChat> openSecretChat(String wishItemId) {
        if (opening) return null;
        opening = true;
        try {
            return api.joinSecret(wishItemId).thenApply(SecretChat::from)
                    .whenComplete((chat, error) -> opening = false);
        } catch (RuntimeException invalid) {
            opening = false;
            return CompletableFuture.failedFuture(invalid);
        }
    }

    public boolean isOpening() {
        return opening;
    }

    /** Text for a failed open: the contract answers 404 for a removed item and 403 for the owner or a non-friend. */
    public static String openError(Throwable error) {
        return switch (ChatErrors.status(error)) {
            case 403 -> "Only friends of the gift's owner can join this chat, and the owner never can.";
            case 404 -> "This wish item is no longer available.";
            default -> ChatErrors.message(error);
        };
    }
}
