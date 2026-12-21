package iti.iwish.client.features.chat.direct.data;

import com.google.gson.JsonObject;
import iti.iwish.client.features.chat.shared.data.ChatApi;
import iti.iwish.client.features.chat.shared.data.ChatJson;
import iti.iwish.client.features.chat.shared.model.Conversation;
import java.util.concurrent.CompletableFuture;

/** POST /api/conversations/direct: opens (201) or returns the existing (200) chat with an accepted friend. */
public class DirectChatApi {
    private final ChatApi api;

    public DirectChatApi(ChatApi api) {
        this.api = api;
    }

    public CompletableFuture<Conversation> openDirect(String friendUserId) {
        ChatJson.requireId(friendUserId);
        JsonObject body = new JsonObject();
        body.addProperty("friendUserId", friendUserId);
        return api.call("POST", "/api/conversations/direct", body.toString(), ChatApi.ANY_SUCCESS, json -> {
            Conversation conversation = ChatJson.conversation(json);
            if (!conversation.isDirect()) throw new IllegalStateException("Expected a DIRECT conversation");
            return conversation;
        });
    }
}
