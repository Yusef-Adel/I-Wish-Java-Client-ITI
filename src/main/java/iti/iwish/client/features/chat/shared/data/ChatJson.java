package iti.iwish.client.features.chat.shared.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import iti.iwish.client.features.chat.shared.model.ChatPage;
import iti.iwish.client.features.chat.shared.model.ChatUser;
import iti.iwish.client.features.chat.shared.model.Conversation;
import iti.iwish.client.features.chat.shared.model.ConversationKind;
import iti.iwish.client.features.chat.shared.model.Message;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Turns the chat contract's JSON into chat models. Any missing or wrong field throws. */
public final class ChatJson {
    private static final String ID = "[1-9][0-9]{0,18}";

    private ChatJson() {}

    public static boolean isId(String value) {
        return value != null && value.matches(ID);
    }

    public static void requireId(String value) {
        if (!isId(value)) throw new IllegalArgumentException("Invalid ID.");
    }

    public static Conversation conversation(String body) {
        return conversation(JsonParser.parseString(body));
    }

    public static Conversation conversation(JsonElement element) {
        JsonObject json = element.getAsJsonObject();
        String id = id(json, "id");
        ConversationKind kind = ConversationKind.valueOf(json.get("kind").getAsString());
        if (kind == ConversationKind.DIRECT) return Conversation.direct(id, user(json.getAsJsonObject("friend")));
        return Conversation.secret(id, id(json, "wishItemId"));
    }

    public static Message message(String body) {
        return message(JsonParser.parseString(body));
    }

    public static Message message(JsonElement element) {
        JsonObject json = element.getAsJsonObject();
        return new Message(id(json, "id"), id(json, "conversationId"), user(json.getAsJsonObject("sender")),
                json.get("body").getAsString(), Instant.parse(json.get("createdAt").getAsString()));
    }

    public static ChatUser user(JsonObject json) {
        return new ChatUser(id(json, "id"), json.get("username").getAsString(), json.get("displayName").getAsString());
    }

    public static List<ChatUser> users(JsonArray array) {
        List<ChatUser> users = new ArrayList<>();
        for (JsonElement element : array) users.add(user(element.getAsJsonObject()));
        return List.copyOf(users);
    }

    public static <T> ChatPage<T> page(String body, Function<JsonElement, T> item) {
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        List<T> items = new ArrayList<>();
        for (JsonElement element : root.getAsJsonArray("items")) items.add(item.apply(element));
        JsonElement next = root.get("nextAfterId");
        String nextAfterId = next == null || next.isJsonNull() ? null : next.getAsString();
        if (nextAfterId != null) requireId(nextAfterId);
        return new ChatPage<>(List.copyOf(items), nextAfterId);
    }

    private static String id(JsonObject json, String field) {
        String value = json.get(field).getAsString();
        requireId(value);
        return value;
    }
}
