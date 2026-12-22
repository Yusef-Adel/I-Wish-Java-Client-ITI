package iti.iwish.client.features.chat.direct.ui;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.auth.SessionUser;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.styles.AppTheme;
import iti.iwish.client.features.chat.direct.data.DirectChatApi;
import iti.iwish.client.features.chat.direct.logic.DirectChatService;
import iti.iwish.client.features.chat.preview.ChatPreviewApplication;
import iti.iwish.client.features.chat.seen.data.SeenApi;
import iti.iwish.client.features.chat.seen.logic.SeenService;
import iti.iwish.client.features.chat.shared.data.ChatApi;
import iti.iwish.client.features.chat.shared.data.OutboxFile;
import iti.iwish.client.features.chat.shared.logic.ConversationService;
import iti.iwish.client.features.chat.shared.logic.MessageSender;
import iti.iwish.client.features.chat.shared.logic.OutgoingMessageQueue;
import iti.iwish.client.features.chat.shared.model.ChatUser;
import iti.iwish.client.features.chat.shared.ui.MessageBubble;
import iti.iwish.client.features.chat.shared.ui.MessageComposer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.file.Files;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Two real chat screens talking through a running i-Wish server and its MySQL database.
 * Opt in with -Diwish.chatServerUrl=http://localhost:9000. It registers two new fictional accounts and leaves
 * them there, so use a test database.
 */
@EnabledIfSystemProperty(named = "iwish.chatServerUrl", matches = "http://.+")
class ChatRealServerTest {
    private static final URI SERVER = URI.create(System.getProperty("iwish.chatServerUrl", "http://localhost:9000"));
    private final ApiClient http = new ApiClient();
    private BrokenNetwork network;
    private Person sara;
    private Person omar;

    @BeforeEach
    void signInTwoFriends() throws Exception {
        startToolkit();
        network = new BrokenNetwork(SERVER);
        sara = new Person("sara", network.origin());
        omar = new Person("omar", SERVER.toString());
        makeFriends();
        sara.show();
        omar.show();
        onFx(() -> sara.controller.openChatWith(omar.me));
        waitFor(() -> !sara.composer().isDisabled(), "Sara's chat");
        onFx(() -> omar.controller.openChatWith(sara.me));
        waitFor(() -> !omar.composer().isDisabled(), "Omar's chat");
    }

    @AfterEach
    void close() throws Exception {
        onFx(() -> { sara.close(); omar.close(); });
        network.close();
        http.close();
    }

    @Test
    void bothWritingAtOnceEndsWithTheSameChatOnBothScreens() throws Exception {
        for (int i = 0; i < 15; i++) {
            int number = i;
            onFx(() -> { sara.write("s" + number); omar.write("o" + number); });
            Thread.sleep(150);
        }
        waitFor(() -> sara.texts().size() == 30 && omar.texts().size() == 30, "all 30 messages on both screens");
        onFx(() -> {
            assertEquals(sara.texts(), omar.texts(), "same order on both screens");
            assertEquals(numbered("s"), sara.texts().stream().filter(text -> text.startsWith("s")).toList());
            assertEquals(numbered("o"), sara.texts().stream().filter(text -> text.startsWith("o")).toList());
        });
        onFx(() -> sara.write("did you see this?"));
        waitFor(() -> statusTexts(sara.stage).equals(List.of("Seen")), "Seen after Omar's screen showed it");
    }

    /** The worst network failure: the server saves the message but its answer never arrives. */
    @Test
    void lostAnswersNeverDuplicateOrReorderMessages() throws Exception {
        network.loseAnswers(true);
        onFx(() -> { sara.write("first"); sara.write("second"); sara.write("third"); });
        waitFor(() -> omar.texts().contains("first"), "the message was saved although its answer was lost");
        onFx(() -> assertTrue(statusTexts(sara.stage).contains("Sending…")));
        network.loseAnswers(false);
        waitFor(() -> omar.texts().size() == 3 && sara.texts().size() == 3 && !statusTexts(sara.stage).contains("Sending…"),
                "everything delivered");
        Thread.sleep(2500);
        onFx(() -> {
            assertEquals(List.of("first", "second", "third"), omar.texts());
            assertEquals(List.of("first", "second", "third"), sara.texts());
        });
    }

    @Test
    void unfriendAndFriendAgainWhileBothScreensAreOpen() throws Exception {
        onFx(() -> omar.write("before"));
        waitFor(() -> sara.texts().contains("before"), "message before the unfriend");
        call(sara, "DELETE", "/api/friends/" + omar.me.id(), null, 204);
        waitFor(() -> sara.composer().isDisabled() && omar.composer().isDisabled(), "both chats closed");
        onFx(() -> assertEquals(List.of("before"), omar.texts(), "history stays readable"));
        makeFriends();
        waitFor(() -> !sara.composer().isDisabled() && !omar.composer().isDisabled(), "both chats open again");
        onFx(() -> sara.write("after"));
        waitFor(() -> omar.texts().equals(List.of("before", "after")), "chat continues with its history");
    }

    private static List<String> numbered(String prefix) {
        return IntStream.range(0, 15).mapToObj(number -> prefix + number).toList();
    }

    private void makeFriends() throws Exception {
        String request = call(sara, "POST", "/api/friend-requests", "{\"recipientId\":\"" + omar.me.id() + "\"}", 201)
                .get("id").getAsString();
        call(omar, "PUT", "/api/friend-requests/" + request, "{\"decision\":\"ACCEPT\"}", 200);
    }

    private JsonObject call(Person person, String method, String path, String json, int expected) throws Exception {
        var response = http.request(SERVER.toString(), path, method, json, person == null ? null : person.token, null)
                .get(15, TimeUnit.SECONDS);
        assertEquals(expected, response.statusCode(), method + " " + path + ": " + response.body());
        return response.body().isBlank() ? new JsonObject() : JsonParser.parseString(response.body()).getAsJsonObject();
    }

    /** One signed-in user with their own window. */
    private final class Person {
        final ChatUser me;
        final String token;
        final ChatController controller;
        final MessageSender sender;
        Stage stage;

        Person(String name, String origin) throws Exception {
            String username = name + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            String password = "Test-only-pass-1";
            call(null, "POST", "/api/accounts", "{\"username\":\"" + username + "\",\"email\":\"" + username
                    + "@example.test\",\"displayName\":\"" + name + "\",\"birthDate\":\"2000-01-01\",\"password\":\"" + password + "\"}", 201);
            JsonObject login = call(null, "POST", "/api/sessions", "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}", 201);
            token = login.get("token").getAsString();
            me = new ChatUser(login.getAsJsonObject("user").get("id").getAsString(), username, name);
            ClientSession session = new ClientSession(origin);
            session.establish(origin, token, Instant.now().plusSeconds(3600),
                    new SessionUser(me.id(), username, username + "@example.test", name));
            ChatApi api = new ChatApi(http, session);
            sender = new MessageSender(api, new OutgoingMessageQueue(new OutboxFile(
                    Files.createTempDirectory("iwish-real-outbox").resolve("outbox.json"))), Platform::runLater);
            controller = new ChatController(new ConversationService(api), new DirectChatService(new DirectChatApi(api)),
                    sender, new SeenService(new SeenApi(api)), me);
        }

        void show() throws Exception {
            onFx(() -> {
                stage = new Stage();
                Scene scene = new Scene(ChatPreviewApplication.loadPage(controller), 1000, 700);
                AppTheme.apply(scene);
                stage.setScene(scene);
                stage.show();
            });
        }

        MessageComposer composer() {
            return (MessageComposer) stage.getScene().lookup(".composer-area");
        }

        void write(String text) {
            composer().setText(text);
            composer().sendControl().fire();
        }

        List<String> texts() {
            return stage.getScene().getRoot().lookupAll(".message-row").stream()
                    .map(node -> ((MessageBubble) node).message().body()).toList();
        }

        void close() {
            controller.close();
            sender.stop();
            if (stage != null) stage.close();
        }
    }

    /** Forwards bytes to the server; while losing answers, requests get through but the replies never come back. */
    private static final class BrokenNetwork implements AutoCloseable {
        private final ServerSocket door = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        private final Set<Socket> open = ConcurrentHashMap.newKeySet();
        private volatile boolean losing;

        BrokenNetwork(URI server) throws IOException {
            Thread.ofVirtual().start(() -> {
                while (!door.isClosed()) {
                    try {
                        Socket client = door.accept();
                        Socket target = new Socket(server.getHost(), server.getPort());
                        open.addAll(List.of(client, target));
                        Thread.ofVirtual().start(() -> copy(client, target, false));
                        Thread.ofVirtual().start(() -> copy(target, client, true));
                    } catch (IOException closed) {
                        // The test ended, or one connection failed: keep accepting until closed.
                    }
                }
            });
        }

        String origin() {
            return "http://127.0.0.1:" + door.getLocalPort();
        }

        void loseAnswers(boolean value) {
            losing = value;
        }

        private void copy(Socket from, Socket to, boolean answers) {
            byte[] buffer = new byte[8192];
            try (from; to) {
                for (int size; (size = from.getInputStream().read(buffer)) >= 0; ) {
                    if (answers && losing) return; // both sockets close: the client sees a broken connection
                    to.getOutputStream().write(buffer, 0, size);
                }
            } catch (IOException closed) {
                // Either side went away.
            }
        }

        @Override
        public void close() throws IOException {
            door.close();
            for (Socket socket : open) socket.close();
        }
    }

    private static List<String> statusTexts(Stage stage) {
        return stage.getScene().getRoot().lookupAll(".message-status").stream()
                .map(node -> ((Label) node).getText()).toList();
    }

    private static void startToolkit() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException alreadyStarted) {
        }
        Platform.setImplicitExit(false);
    }

    private static void waitFor(BooleanSupplier condition, String what) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (System.nanoTime() < deadline) {
            CompletableFuture<Boolean> result = new CompletableFuture<>();
            Platform.runLater(() -> result.complete(condition.getAsBoolean()));
            if (result.get(5, TimeUnit.SECONDS)) return;
            Thread.sleep(100);
        }
        fail("Timed out waiting for " + what);
    }

    private static void onFx(FxAction action) throws Exception {
        CompletableFuture<Void> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try { action.run(); result.complete(null); }
            catch (Throwable error) { result.completeExceptionally(error); }
        });
        result.get(15, TimeUnit.SECONDS);
    }

    @FunctionalInterface
    private interface FxAction { void run() throws Exception; }
}
