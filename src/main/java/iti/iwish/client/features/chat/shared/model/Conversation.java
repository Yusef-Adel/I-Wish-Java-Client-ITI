package iti.iwish.client.features.chat.shared.model;

/**
 * A conversation from the contract. DIRECT has a friend (wishItemId is null);
 * SECRET has a wishItemId (friend is null).
 */
public record Conversation(String id, ConversationKind kind, ChatUser friend, String wishItemId) {

    public static Conversation direct(String id, ChatUser friend) {
        return new Conversation(id, ConversationKind.DIRECT, friend, null);
    }

    public static Conversation secret(String id, String wishItemId) {
        return new Conversation(id, ConversationKind.SECRET, null, wishItemId);
    }

    public boolean isDirect() {
        return kind == ConversationKind.DIRECT;
    }

    /** Name shown in lists and headers. The API has no item name yet, so secret chats show the item number. */
    public String title() {
        return isDirect() ? friend.displayName() : "Gift item #" + wishItemId;
    }
}
