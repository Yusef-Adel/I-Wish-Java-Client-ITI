package iti.iwish.client.features.chat.seen.logic;

import iti.iwish.client.features.chat.seen.data.SeenApi;
import java.util.concurrent.CompletableFuture;

/**
 * "Seen" for my newest message in a direct chat. After each poll the screen asks only about that one
 * message, and stops asking once it is seen. Call from the UI thread.
 */
public class SeenService {
    private final SeenApi api;
    private String seenMessageId;
    private volatile boolean checking;

    public SeenService(SeenApi api) {
        this.api = api;
    }

    /** Forget the last answer, e.g. when another conversation opens. */
    public void reset() {
        seenMessageId = null;
        checking = false;
    }

    public boolean isSeen(String messageId) {
        return messageId != null && messageId.equals(seenMessageId);
    }

    /**
     * Asks the server whether my message was seen by the other member.
     * @return the answer, or null when it is already known to be seen or a check is still waiting
     */
    public CompletableFuture<Boolean> checkMyLastMessage(String conversationId, String messageId) {
        if (checking || isSeen(messageId)) return null;
        checking = true;
        return api.seenStatus(conversationId, messageId).handle((status, error) -> {
            checking = false;
            boolean seen = error == null && status.seenByAll();
            if (seen) seenMessageId = messageId;
            return seen;
        });
    }
}
