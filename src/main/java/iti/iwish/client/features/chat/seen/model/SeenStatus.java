package iti.iwish.client.features.chat.seen.model;

import iti.iwish.client.features.chat.shared.model.ChatUser;
import java.util.List;

/** Who has read one of my messages: every other member is in exactly one of the two lists. */
public record SeenStatus(List<ChatUser> seenBy, List<ChatUser> notSeenBy) {

    /** True when every other member has read it. */
    public boolean seenByAll() {
        return !seenBy.isEmpty() && notSeenBy.isEmpty();
    }
}
