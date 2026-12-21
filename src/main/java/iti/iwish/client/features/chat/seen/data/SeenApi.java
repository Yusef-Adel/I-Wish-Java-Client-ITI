package iti.iwish.client.features.chat.seen.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import iti.iwish.client.features.chat.seen.model.SeenStatus;
import iti.iwish.client.features.chat.shared.data.ChatApi;
import iti.iwish.client.features.chat.shared.data.ChatJson;
import java.util.concurrent.CompletableFuture;

/** GET /api/conversations/{id}/messages/{messageId}/seen: only the message's sender may ask (others 403). */
public class SeenApi {
    private final ChatApi api;

    public SeenApi(ChatApi api) {
        this.api = api;
    }

    public CompletableFuture<SeenStatus> seenStatus(String conversationId, String messageId) {
        ChatJson.requireId(conversationId);
        ChatJson.requireId(messageId);
        return api.call("GET", "/api/conversations/" + conversationId + "/messages/" + messageId + "/seen", null, 200,
                body -> {
                    JsonObject json = JsonParser.parseString(body).getAsJsonObject();
                    return new SeenStatus(ChatJson.users(json.getAsJsonArray("seenBy")),
                            ChatJson.users(json.getAsJsonArray("notSeenBy")));
                });
    }
}
