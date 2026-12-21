package iti.iwish.client.features.chat.secret.data;

import iti.iwish.client.features.chat.shared.data.ChatApi;
import iti.iwish.client.features.chat.shared.data.ChatJson;
import iti.iwish.client.features.chat.shared.model.Conversation;
import iti.iwish.client.features.chat.shared.model.ConversationKind;
import java.util.concurrent.CompletableFuture;

/** POST /api/wish-items/{id}/secret-conversation: the first friend creates the chat (201), others join (200). */
public class SecretChatApi {
    private final ChatApi api;

    public SecretChatApi(ChatApi api) {
        this.api = api;
    }

    public CompletableFuture<Conversation> joinSecret(String wishItemId) {
        ChatJson.requireId(wishItemId);
        return api.call("POST", "/api/wish-items/" + wishItemId + "/secret-conversation", "{}", ChatApi.ANY_SUCCESS,
                json -> {
                    Conversation conversation = ChatJson.conversation(json);
                    if (conversation.kind() != ConversationKind.SECRET) {
                        throw new IllegalStateException("Expected a SECRET conversation");
                    }
                    return conversation;
                });
    }
}
