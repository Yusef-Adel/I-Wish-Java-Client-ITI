package iti.iwish.client.features.chat.preview;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import iti.iwish.client.features.chat.shared.model.ChatUser;
import iti.iwish.client.features.chat.shared.model.Conversation;
import iti.iwish.client.features.chat.shared.model.Message;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * DEVELOPER PREVIEW ONLY. A tiny in-memory stand-in that speaks the chat contract on 127.0.0.1 with
 * fictional people, so the screen can be seen before F01 login and the real F10 server exist.
 * It is never started by ClientApplication and must not be registered in the real app.
 */
public final class ChatPreviewServer implements AutoCloseable {
    /** 43 characters, the shape of a real session token, so the preview can use a real ClientSession. */
    public static final String TOKEN = "preview_only_token_not_a_real_session_00000";
    public static final ChatUser YOU = new ChatUser("1", "you_preview", "You");
    public static final ChatUser OMAR = new ChatUser("2", "omar", "Omar Khaled");
    public static final Conversation FIRST_CONVERSATION = Conversation.direct("15", OMAR);
    /** An accepted friend with no conversation yet: POST /api/conversations/direct creates one. */
    public static final ChatUser MONA = new ChatUser("6", "mona", "Mona Fathy");
    private static final Pattern MESSAGES = Pattern.compile("/api/conversations/([1-9][0-9]*)/messages");
    private static final Pattern READ = Pattern.compile("/api/conversations/([1-9][0-9]*)/read");
    private static final Pattern SEEN = Pattern.compile("/api/conversations/([1-9][0-9]*)/messages/([1-9][0-9]*)/seen");
    private static final Pattern SECRET_JOIN = Pattern.compile("/api/wish-items/([1-9][0-9]*)/secret-conversation");

    private final HttpServer server;
    private final ScheduledExecutorService replies = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "chat-preview-replies");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<String, ChatUser> friendByConversation = new HashMap<>();
    private final Map<String, List<Message>> messages = new HashMap<>();
    private final List<JsonObject> conversations = new ArrayList<>();
    private final Map<String, Message> byClientId = new HashMap<>();
    /** Newest message ID the friend has read in each direct conversation (the preview friend reads before replying). */
    private final Map<String, Long> friendReadUpTo = new HashMap<>();
    private final Set<String> unfriended = ConcurrentHashMap.newKeySet();
    private long nextMessageId = 100;
    private int replyIndex;
    private final boolean autoReply;

    public ChatPreviewServer(boolean autoReply) throws IOException {
        this.autoReply = autoReply;
        seed();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/", this::handle);
        server.start();
    }

    public String origin() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @Override
    public void close() {
        replies.shutdownNow();
        server.stop(0);
    }

    /** Ends the friendship behind a direct chat, like the real server: unlisted, and 403 on its routes. */
    public void unfriend(String conversationId) {
        unfriended.add(conversationId);
    }

    /** Makes them friends again: listed and open like before. */
    public void refriend(String conversationId) {
        unfriended.remove(conversationId);
    }

    /** The friend sends a message right now, e.g. just before one of mine. */
    public void friendSays(String conversationId, String body) {
        add(conversationId, friendByConversation.get(conversationId), body, Instant.now());
    }

    private void seed() {
        Instant today = Instant.now().truncatedTo(ChronoUnit.MINUTES);
        ChatUser omar = OMAR;
        ChatUser sara = new ChatUser("3", "sara", "Sara Mostafa");
        ChatUser laila = new ChatUser("4", "laila", "Laila Hassan");
        ChatUser karim = new ChatUser("5", "karim", "Karim Nabil");
        direct("15", omar);
        direct("16", sara);
        secret("17", "12"); // Secret item chat: the direct screen must skip it.
        secret("21", "30");
        direct("18", laila);
        direct("19", karim);

        Instant yesterday = today.minus(1, ChronoUnit.DAYS);
        add("15", omar, "Hey! Did you see Mariam added the blue headphones to her wishlist?", yesterday.minus(3, ChronoUnit.HOURS));
        add("15", YOU, "Yes, I saw them. They're a bit pricey on their own though.", yesterday.minus(170, ChronoUnit.MINUTES));
        add("15", omar, "Maybe we split it? I can put in 400 EGP.", yesterday.minus(165, ChronoUnit.MINUTES));
        add("15", YOU, "Deal. I'll chip in the same and ask Sara too.", today.minus(50, ChronoUnit.MINUTES));
        add("15", omar, "Perfect. Let's get it fully funded before Friday 🎁", today.minus(46, ChronoUnit.MINUTES));
        add("15", YOU, "On it. I'll check the remaining amount tonight.", today.minus(45, ChronoUnit.MINUTES));
        add("16", sara, "Thanks for the book suggestion!", today.minus(5, ChronoUnit.HOURS));
        add("18", laila, "Are we still meeting tomorrow?", yesterday);
        SecretChatSamples.seed(this::add, YOU, today);
    }

    private void direct(String id, ChatUser friend) {
        JsonObject json = new JsonObject();
        json.addProperty("id", id);
        json.addProperty("kind", "DIRECT");
        json.add("friend", user(friend));
        conversations.add(json);
        friendByConversation.put(id, friend);
        messages.put(id, new ArrayList<>());
    }

    private void secret(String id, String wishItemId) {
        JsonObject json = new JsonObject();
        json.addProperty("id", id);
        json.addProperty("kind", "SECRET");
        json.addProperty("wishItemId", wishItemId);
        conversations.add(json);
        messages.put(id, new ArrayList<>());
    }

    synchronized Message add(String conversationId, ChatUser sender, String body, Instant at) {
        Message message = new Message(Long.toString(nextMessageId++), conversationId, sender, body, at);
        messages.get(conversationId).add(message);
        return message;
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (!("Bearer " + TOKEN).equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                error(exchange, 401, "UNAUTHENTICATED", "Sign in to continue.");
                return;
            }
            String path = exchange.getRequestURI().getPath();
            String query = exchange.getRequestURI().getRawQuery();
            String after = query != null && query.startsWith("afterId=") ? query.substring(8) : null;
            Matcher matcher = MESSAGES.matcher(path);
            Matcher join = SECRET_JOIN.matcher(path);
            Matcher read = READ.matcher(path);
            Matcher seen = SEEN.matcher(path);
            if (path.equals("/api/conversations/direct") && exchange.getRequestMethod().equals("POST")) {
                openDirect(exchange);
            } else if (read.matches() && exchange.getRequestMethod().equals("POST")) {
                exchange.getRequestBody().readAllBytes();
                exchange.sendResponseHeaders(204, -1);
            } else if (seen.matches() && exchange.getRequestMethod().equals("GET")) {
                seenStatus(exchange, seen.group(1), Long.parseLong(seen.group(2)));
            } else if (join.matches() && exchange.getRequestMethod().equals("POST")) {
                joinSecret(exchange, join.group(1));
            } else if (path.equals("/api/conversations") && exchange.getRequestMethod().equals("GET")) {
                JsonArray items = new JsonArray();
                conversations.stream().filter(c -> !unfriended.contains(c.get("id").getAsString()))
                        .filter(c -> after == null || Long.parseLong(c.get("id").getAsString()) > Long.parseLong(after))
                        .forEach(items::add);
                page(exchange, items);
            } else if (matcher.matches() && unfriended.contains(matcher.group(1))) {
                error(exchange, 403, "FORBIDDEN", "You can only message accepted friends.");
            } else if (matcher.matches() && messages.containsKey(matcher.group(1))) {
                String conversationId = matcher.group(1);
                if (exchange.getRequestMethod().equals("GET")) {
                    JsonArray items = new JsonArray();
                    synchronized (this) {
                        messages.get(conversationId).stream()
                                .filter(m -> after == null || Long.parseLong(m.id()) > Long.parseLong(after))
                                .forEach(m -> items.add(json(m)));
                    }
                    page(exchange, items);
                } else if (exchange.getRequestMethod().equals("POST")) {
                    send(exchange, conversationId);
                } else {
                    error(exchange, 405, "METHOD_NOT_ALLOWED", "Method not allowed.");
                }
            } else {
                error(exchange, 404, "NOT_FOUND", "Not found.");
            }
        }
    }

    private void send(HttpExchange exchange, String conversationId) throws IOException {
        JsonObject body = JsonParser.parseString(new String(exchange.getRequestBody().readAllBytes(),
                StandardCharsets.UTF_8)).getAsJsonObject();
        String clientId = body.get("clientMessageId").getAsString();
        String text = body.get("body").getAsString().strip();
        Message existing;
        Message saved;
        synchronized (this) {
            existing = byClientId.get(conversationId + "/" + clientId);
            if (existing != null && !existing.body().equals(text)) {
                error(exchange, 409, "IDEMPOTENCY_CONFLICT", "That message ID was already used for different text.");
                return;
            }
            saved = existing != null ? existing : add(conversationId, YOU, text, Instant.now());
            byClientId.put(conversationId + "/" + clientId, saved);
        }
        exchange.getResponseHeaders().set("Location", "/api/conversations/" + conversationId + "/messages/" + saved.id());
        respond(exchange, existing != null ? 200 : 201, json(saved).toString());
        if (existing == null && autoReply) scheduleReply(conversationId);
    }

    private synchronized void openDirect(HttpExchange exchange) throws IOException {
        String friendId = JsonParser.parseString(new String(exchange.getRequestBody().readAllBytes(),
                StandardCharsets.UTF_8)).getAsJsonObject().get("friendUserId").getAsString();
        for (JsonObject conversation : conversations) {
            if (conversation.has("friend") && conversation.getAsJsonObject("friend").get("id").getAsString().equals(friendId)) {
                respond(exchange, 200, conversation.toString());
                return;
            }
        }
        if (!friendId.equals(MONA.id())) {
            error(exchange, 403, "FORBIDDEN", "You can only message accepted friends.");
            return;
        }
        direct("20", MONA);
        exchange.getResponseHeaders().set("Location", "/api/conversations/20");
        respond(exchange, 201, conversations.get(conversations.size() - 1).toString());
    }

    /** Item 12 and 30 have chats, 40 gets a new one, 7 is the caller's own item (403), others are gone (404). */
    private synchronized void joinSecret(HttpExchange exchange, String wishItemId) throws IOException {
        exchange.getRequestBody().readAllBytes();
        for (JsonObject conversation : conversations) {
            if (conversation.has("wishItemId") && conversation.get("wishItemId").getAsString().equals(wishItemId)) {
                respond(exchange, 200, conversation.toString());
                return;
            }
        }
        if (wishItemId.equals(SecretChatSamples.OWN_ITEM)) {
            error(exchange, 403, "FORBIDDEN", "The owner cannot join this chat.");
        } else if (!wishItemId.equals(SecretChatSamples.NEW_ITEM)) {
            error(exchange, 404, "NOT_FOUND", "Not found.");
        } else {
            secret("22", wishItemId);
            exchange.getResponseHeaders().set("Location", "/api/conversations/22");
            respond(exchange, 201, conversations.get(conversations.size() - 1).toString());
        }
    }

    private synchronized void seenStatus(HttpExchange exchange, String conversationId, long messageId) throws IOException {
        ChatUser friend = friendByConversation.get(conversationId);
        if (friend == null) {
            error(exchange, 404, "NOT_FOUND", "Not found.");
            return;
        }
        JsonArray seenBy = new JsonArray();
        JsonArray notSeenBy = new JsonArray();
        (friendReadUpTo.getOrDefault(conversationId, 0L) >= messageId ? seenBy : notSeenBy).add(user(friend));
        JsonObject json = new JsonObject();
        json.add("seenBy", seenBy);
        json.add("notSeenBy", notSeenBy);
        respond(exchange, 200, json.toString());
    }

    private synchronized void friendReads(String conversationId) {
        List<Message> history = messages.get(conversationId);
        if (!history.isEmpty()) friendReadUpTo.put(conversationId, Long.parseLong(history.get(history.size() - 1).id()));
    }

    private void scheduleReply(String conversationId) {
        String[] lines = {"Sounds good!", "Haha yes 😄", "Let's do it.", "I'll check and get back to you."};
        String reply = lines[replyIndex++ % lines.length];
        ChatUser friend = friendByConversation.getOrDefault(conversationId, SecretChatSamples.SARA);
        replies.schedule(() -> friendReads(conversationId), 2, TimeUnit.SECONDS);
        replies.schedule(() -> add(conversationId, friend, reply, Instant.now()), 5, TimeUnit.SECONDS);
    }

    private static void page(HttpExchange exchange, JsonArray items) throws IOException {
        JsonObject json = new JsonObject();
        json.add("items", items);
        json.add("nextAfterId", null);
        respond(exchange, 200, json.toString());
    }

    private static JsonObject json(Message message) {
        JsonObject json = new JsonObject();
        json.addProperty("id", message.id());
        json.addProperty("conversationId", message.conversationId());
        json.add("sender", user(message.sender()));
        json.addProperty("body", message.body());
        json.addProperty("createdAt", message.createdAt().toString());
        return json;
    }

    private static JsonObject user(ChatUser user) {
        JsonObject json = new JsonObject();
        json.addProperty("id", user.id());
        json.addProperty("username", user.username());
        json.addProperty("displayName", user.displayName());
        return json;
    }

    private static void error(HttpExchange exchange, int status, String code, String message) throws IOException {
        JsonObject error = new JsonObject();
        error.addProperty("code", code);
        error.addProperty("message", message);
        JsonObject json = new JsonObject();
        json.add("error", error);
        respond(exchange, status, json.toString());
    }

    private static void respond(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }
}
