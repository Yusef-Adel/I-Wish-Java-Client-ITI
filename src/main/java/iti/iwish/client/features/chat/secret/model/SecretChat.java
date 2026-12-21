package iti.iwish.client.features.chat.secret.model;

import iti.iwish.client.features.chat.shared.model.Conversation;
import iti.iwish.client.features.chat.shared.model.ConversationKind;

/**
 * A secret gift chat: one per wish item, for the owner's friends only. The API gives only the item ID
 * for now, so the chat is named after the item number until the wishlist feature (F05) adds names.
 */
public record SecretChat(String id, String wishItemId) {

    public static SecretChat from(Conversation conversation) {
        if (conversation.kind() != ConversationKind.SECRET) throw new IllegalArgumentException("Not a secret chat");
        return new SecretChat(conversation.id(), conversation.wishItemId());
    }

    public String title() {
        return "Gift item #" + wishItemId;
    }
}
