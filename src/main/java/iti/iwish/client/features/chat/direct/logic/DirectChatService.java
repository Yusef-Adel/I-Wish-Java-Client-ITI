package iti.iwish.client.features.chat.direct.logic;

import iti.iwish.client.features.chat.direct.data.DirectChatApi;
import iti.iwish.client.features.chat.shared.model.ChatUser;
import iti.iwish.client.features.chat.shared.model.Conversation;
import java.util.concurrent.CompletableFuture;

/**
 * Opens the direct chat with a friend. While one open request is waiting, another tap is ignored, so a
 * double-click sends one request only. ApiClient times out after 10 s, so the guard is always released.
 */
public class DirectChatService {
    private final DirectChatApi api;
    private volatile boolean opening;

    public DirectChatService(DirectChatApi api) {
        this.api = api;
    }

    /** @return the request, or null when an open request is already waiting. Call from the UI thread. */
    public CompletableFuture<Conversation> open(ChatUser friend) {
        if (opening) return null;
        opening = true;
        try {
            return api.openDirect(friend.id()).whenComplete((conversation, error) -> opening = false);
        } catch (RuntimeException invalid) {
            opening = false;
            return CompletableFuture.failedFuture(invalid);
        }
    }

    public boolean isOpening() {
        return opening;
    }
}
