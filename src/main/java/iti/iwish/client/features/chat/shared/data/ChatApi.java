package iti.iwish.client.features.chat.shared.data;

import com.google.gson.JsonObject;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.http.ApiException;
import iti.iwish.client.features.chat.shared.model.ChatPage;
import iti.iwish.client.features.chat.shared.model.Conversation;
import iti.iwish.client.features.chat.shared.model.Message;
import java.net.http.HttpResponse;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * Shared chat HTTP calls (server docs/HTTP_API.md "Chat and saved history") and the session helper the
 * other chat Apis reuse. Each request takes one ClientSession snapshot (origin + token), clears the session
 * on 401 and cancels if the session changed meanwhile.
 */
public class ChatApi {
    public static final int MAX_BODY_CODE_POINTS = 2000;
    /** Any 2xx status the route documents is fine. */
    public static final int ANY_SUCCESS = -1;
    private static final String CLIENT_MESSAGE_ID = "[A-Za-z0-9_-]{1,64}";

    private final ApiClient http;
    private final ClientSession session;

    public ChatApi(ApiClient http, ClientSession session) {
        this.http = Objects.requireNonNull(http);
        this.session = Objects.requireNonNull(session);
    }

    /** One page of the caller's conversations, both DIRECT and SECRET. */
    public CompletableFuture<ChatPage<Conversation>> conversations(String afterId) {
        return call("GET", "/api/conversations" + cursor(afterId), null, 200,
                body -> ChatJson.page(body, ChatJson::conversation));
    }

    /** Messages in ascending ID order after the exclusive cursor; pass the last shown ID when polling. */
    public CompletableFuture<ChatPage<Message>> messages(String conversationId, String afterId) {
        ChatJson.requireId(conversationId);
        return call("GET", "/api/conversations/" + conversationId + "/messages" + cursor(afterId), null, 200,
                body -> ChatJson.page(body, ChatJson::message));
    }

    /**
     * Sends a message (201 new, 200 when the same clientMessageId and text were already saved).
     * Reuse the same clientMessageId on every retry so the server never saves it twice.
     */
    public CompletableFuture<Message> send(String conversationId, String clientMessageId, String text) {
        ChatJson.requireId(conversationId);
        if (clientMessageId == null || !clientMessageId.matches(CLIENT_MESSAGE_ID)) {
            throw new IllegalArgumentException("Invalid client message ID.");
        }
        JsonObject json = new JsonObject();
        json.addProperty("clientMessageId", clientMessageId);
        json.addProperty("body", normalizeBody(text));
        return call("POST", "/api/conversations/" + conversationId + "/messages", json.toString(), ANY_SUCCESS,
                ChatJson::message);
    }

    /** Remembers that the caller has read up to this message (204). The server never moves it backwards. */
    public CompletableFuture<Void> markRead(String conversationId, String lastReadMessageId) {
        ChatJson.requireId(conversationId);
        ChatJson.requireId(lastReadMessageId);
        JsonObject json = new JsonObject();
        json.addProperty("lastReadMessageId", lastReadMessageId);
        return call("POST", "/api/conversations/" + conversationId + "/read", json.toString(), 204, body -> null);
    }

    /** False for empty text and for text that would show as an empty bubble (only spaces or zero-width characters). */
    public static boolean hasVisibleText(String text) {
        return text != null && !text.codePoints().allMatch(character -> Character.isWhitespace(character)
                || Character.isSpaceChar(character) || Character.getType(character) == Character.FORMAT);
    }

    /** Trims outside whitespace and enforces the contract's 1–2000 code point limit and visible text. */
    public static String normalizeBody(String text) {
        String body = text == null ? "" : text.strip();
        int length = body.codePointCount(0, body.length());
        if (!hasVisibleText(body)) throw new IllegalArgumentException("Write a message first.");
        if (length > MAX_BODY_CODE_POINTS) {
            throw new IllegalArgumentException("Messages can be up to " + MAX_BODY_CODE_POINTS + " characters.");
        }
        return body;
    }

    /**
     * Sends one request with the current session. expectedStatus is the exact success status, or
     * ANY_SUCCESS for routes that answer 200 or 201. The mapper reads the response body.
     */
    public <T> CompletableFuture<T> call(String method, String path, String json, int expectedStatus,
            Function<String, T> mapper) {
        var auth = session.snapshot().orElse(null);
        if (auth == null) {
            return CompletableFuture.failedFuture(new ApiException(401, "UNAUTHENTICATED", "Sign in to see your messages."));
        }
        return http.request(auth.serverUrl(), path, method, json, auth.token(), null).thenApply(response -> {
            if (response.statusCode() == 401) session.clearIfToken(auth.serverUrl(), auth.token());
            if (session.revision() != auth.revision()) throw new CancellationException("Session changed");
            if (!isExpected(response.statusCode(), expectedStatus)) throw ApiException.fromResponse(response);
            try {
                return mapper.apply(response.body());
            } catch (RuntimeException malformed) {
                throw unexpected(response);
            }
        });
    }

    public static String cursor(String afterId) {
        if (afterId == null) return "";
        ChatJson.requireId(afterId);
        return "?afterId=" + afterId;
    }

    private static boolean isExpected(int status, int expectedStatus) {
        if (expectedStatus == ANY_SUCCESS) return status == 200 || status == 201;
        return status == expectedStatus;
    }

    private static ApiException unexpected(HttpResponse<String> response) {
        return new ApiException(response.statusCode(), "UNEXPECTED_RESPONSE",
                "The server returned an unexpected response (HTTP " + response.statusCode() + ").");
    }
}
