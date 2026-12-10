package iti.iwish.client.features.chat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.http.ApiException;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * HTTP mapping for direct chat (F10/F12), following server docs/HTTP_API.md "Chat and saved history".
 * Each request takes one atomic ClientSession snapshot (origin + token), clears the session on 401 and
 * cancels if the session changed meanwhile, per F01_F09_INTEGRATION.md.
 */
public class ChatApi {
    public static final int MAX_BODY_CODE_POINTS = 2000;
    private static final String ID = "[1-9][0-9]{0,18}";
    private static final String CLIENT_MESSAGE_ID = "[A-Za-z0-9_-]{1,64}";

    private final ApiClient http;
    private final ClientSession session;

    public ChatApi(ApiClient http, ClientSession session) {
        this.http = Objects.requireNonNull(http);
        this.session = Objects.requireNonNull(session);
    }

    /** One page of the caller's conversations. Secret (item) conversations are skipped: not part of this screen. */
    public CompletableFuture<ChatPage<Conversation>> conversations(String afterId) {
        return send("GET", "/api/conversations" + cursor(afterId), null, 200,
                body -> page(body, ChatApi::directConversationOrNull));
    }

    /** Opens (201) or returns the existing (200) direct conversation with an accepted friend. */
    public CompletableFuture<Conversation> openDirect(String friendUserId) {
        requireId(friendUserId);
        JsonObject body = new JsonObject();
        body.addProperty("friendUserId", friendUserId);
        return send("POST", "/api/conversations/direct", body.toString(), -1,
                json -> Objects.requireNonNull(directConversationOrNull(JsonParser.parseString(json)),
                        "Expected a DIRECT conversation"));
    }

    /** Messages in ascending ID order after the exclusive cursor; pass the last seen ID when polling. */
    public CompletableFuture<ChatPage<Message>> messages(String conversationId, String afterId) {
        requireId(conversationId);
        return send("GET", "/api/conversations/" + conversationId + "/messages" + cursor(afterId), null, 200,
                body -> page(body, ChatApi::message));
    }

    /**
     * Sends a message. Reuse the same clientMessageId when retrying the same text after an uncertain failure:
     * the server then returns the original message instead of saving a duplicate.
     */
    public CompletableFuture<Message> send(String conversationId, String clientMessageId, String text) {
        requireId(conversationId);
        if (clientMessageId == null || !clientMessageId.matches(CLIENT_MESSAGE_ID)) {
            throw new IllegalArgumentException("Invalid client message ID.");
        }
        String body = normalizeBody(text);
        JsonObject json = new JsonObject();
        json.addProperty("clientMessageId", clientMessageId);
        json.addProperty("body", body);
        return send("POST", "/api/conversations/" + conversationId + "/messages", json.toString(), -1,
                response -> message(JsonParser.parseString(response)));
    }

    /** Trims outside whitespace and enforces the contract's 1–2000 code point limit. */
    public static String normalizeBody(String text) {
        String body = text == null ? "" : text.strip();
        int length = body.codePointCount(0, body.length());
        if (length == 0) throw new IllegalArgumentException("Write a message first.");
        if (length > MAX_BODY_CODE_POINTS) {
            throw new IllegalArgumentException("Messages can be up to " + MAX_BODY_CODE_POINTS + " characters.");
        }
        return body;
    }

    private <T> CompletableFuture<T> send(String method, String path, String json, int expectedStatus,
            Function<String, T> mapper) {
        var auth = session.snapshot().orElse(null);
        if (auth == null) {
            return CompletableFuture.failedFuture(new ApiException(401, "UNAUTHENTICATED", "Sign in to see your messages."));
        }
        return http.request(auth.serverUrl(), path, method, json, auth.token(), null).thenApply(response -> {
            if (response.statusCode() == 401) session.clearIfToken(auth.serverUrl(), auth.token());
            if (session.revision() != auth.revision()) throw new CancellationException("Session changed");
            boolean ok = expectedStatus < 0 ? response.statusCode() == 200 || response.statusCode() == 201
                    : response.statusCode() == expectedStatus;
            if (!ok) throw ApiException.fromResponse(response);
            try {
                return mapper.apply(response.body());
            } catch (RuntimeException malformed) {
                throw unexpected(response);
            }
        });
    }

    private static ApiException unexpected(HttpResponse<String> response) {
        return new ApiException(response.statusCode(), "UNEXPECTED_RESPONSE",
                "The server returned an unexpected response (HTTP " + response.statusCode() + ").");
    }

    private static String cursor(String afterId) {
        if (afterId == null) return "";
        requireId(afterId);
        return "?afterId=" + afterId;
    }

    private static void requireId(String id) {
        if (id == null || !id.matches(ID)) throw new IllegalArgumentException("Invalid ID.");
    }

    private static <T> ChatPage<T> page(String body, Function<JsonElement, T> item) {
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        JsonArray items = root.getAsJsonArray("items");
        List<T> result = new ArrayList<>();
        for (JsonElement element : items) {
            T value = item.apply(element);
            if (value != null) result.add(value);
        }
        JsonElement next = root.get("nextAfterId");
        String nextAfterId = next == null || next.isJsonNull() ? null : next.getAsString();
        if (nextAfterId != null) requireId(nextAfterId);
        return new ChatPage<>(List.copyOf(result), nextAfterId);
    }

    private static Conversation directConversationOrNull(JsonElement element) {
        JsonObject json = element.getAsJsonObject();
        if (!"DIRECT".equals(json.get("kind").getAsString())) return null;
        return new Conversation(id(json, "id"), user(json.getAsJsonObject("friend")));
    }

    private static Message message(JsonElement element) {
        JsonObject json = element.getAsJsonObject();
        return new Message(id(json, "id"), id(json, "conversationId"), user(json.getAsJsonObject("sender")),
                json.get("body").getAsString(), Instant.parse(json.get("createdAt").getAsString()));
    }

    private static ChatUser user(JsonObject json) {
        return new ChatUser(id(json, "id"), json.get("username").getAsString(), json.get("displayName").getAsString());
    }

    private static String id(JsonObject json, String field) {
        String value = json.get(field).getAsString();
        requireId(value);
        return value;
    }
}
