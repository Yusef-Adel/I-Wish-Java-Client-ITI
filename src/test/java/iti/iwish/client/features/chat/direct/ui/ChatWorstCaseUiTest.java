package iti.iwish.client.features.chat.direct.ui;

import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.styles.AppTheme;
import iti.iwish.client.features.chat.preview.ChatPreviewApplication;
import iti.iwish.client.features.chat.preview.ChatPreviewServer;
import iti.iwish.client.features.chat.shared.model.ChatUser;
import iti.iwish.client.features.chat.shared.model.Conversation;
import iti.iwish.client.features.chat.shared.ui.MessageBubble;
import iti.iwish.client.features.chat.shared.ui.MessageComposer;
import iti.iwish.client.features.chat.shared.ui.MessageThread;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import static org.junit.jupiter.api.Assertions.*;

/** What the chat screen must survive: crossing messages, unfriend and re-friend, and a very long history. */
@EnabledIfSystemProperty(named = "iwish.chatUiTest", matches = "true")
class ChatWorstCaseUiTest {
    /** The friend's message is saved just before mine, so my message's ID is newer than one I have not seen yet. */
    @Test
    void aFriendsMessageSavedJustBeforeMineStillShowsAndInOrder() throws Exception {
        withChat((server, controller, stage) -> {
            openOmar(controller, stage);
            onFx(() -> {
                server.friendSays("15", "crossed with yours");
                composer(stage).setText("mine");
                composer(stage).sendControl().fire();
            });
            waitFor(() -> texts(stage).contains("crossed with yours") && texts(stage).contains("mine"), "both messages");
            onFx(() -> assertEquals(List.of("crossed with yours", "mine"), texts(stage).subList(6, 8)));
            Thread.sleep(2500);
            onFx(() -> assertEquals(8, texts(stage).size(), "nothing shown twice"));
        });
    }

    @Test
    void beingFriendsAgainBringsTheOpenChatBack() throws Exception {
        withChat((server, controller, stage) -> {
            openOmar(controller, stage);
            server.unfriend("15");
            waitFor(() -> composer(stage).isDisabled() && threadOf(stage).getStyleClass().contains("chat-ended"), "chat ended");
            server.friendSays("15", "sorry, wrong button!");
            server.refriend("15");
            waitFor(() -> !composer(stage).isDisabled() && texts(stage).contains("sorry, wrong button!"), "chat back");
            onFx(() -> {
                assertFalse(threadOf(stage).getStyleClass().contains("chat-ended"));
                assertFalse(stage.getScene().lookup(".connection-note").isVisible());
                composer(stage).setText("welcome back");
                composer(stage).sendControl().fire();
            });
            waitFor(() -> texts(stage).contains("welcome back") && statusTexts(stage).equals(List.of("Sent")), "sending works again");
        });
    }

    @Test
    void textWithNothingVisibleCannotBeSent() throws Exception {
        withChat((server, controller, stage) -> {
            openOmar(controller, stage);
            onFx(() -> {
                for (String blank : List.of("", "   ", "\u00A0", "\u200B\u200D")) {
                    composer(stage).setText(blank);
                    assertTrue(composer(stage).sendControl().isDisabled());
                }
                composer(stage).setText("👨‍👩‍👧 أهلًا");
                assertFalse(composer(stage).sendControl().isDisabled());
            });
        });
    }

    @Test
    void quicklySwitchingChatsNeverMixesTheirMessages() throws Exception {
        withChat((server, controller, stage) -> {
            Conversation omar = Conversation.direct("15", new ChatUser("2", "omar", "Omar Khaled"));
            Conversation sara = Conversation.direct("16", new ChatUser("3", "sara", "Sara Mostafa"));
            onFx(() -> {
                for (int i = 0; i < 20; i++) controller.openConversation(i % 2 == 0 ? omar : sara);
            });
            waitFor(() -> texts(stage).equals(List.of("Thanks for the book suggestion!")), "only Sara's message");
            Thread.sleep(2500);
            onFx(() -> assertEquals(1, texts(stage).size()));
        });
    }

    @Test
    void aVeryLongHistoryOpensAndKeepsWorking() throws Exception {
        withChat((server, controller, stage) -> {
            for (int i = 0; i < 1500; i++) server.friendSays("15", "old message " + i);
            long start = System.nanoTime();
            openOmar(controller, stage, 1506);
            System.out.println("1506 messages opened in " + (System.nanoTime() - start) / 1_000_000 + " ms");
            onFx(() -> {
                composer(stage).setText("still fast");
                composer(stage).sendControl().fire();
            });
            waitFor(() -> texts(stage).getLast().equals("still fast") && atBottom(stage), "sending below a long history");
        });
    }

    /** "Message" on a friend's card opens this screen and the new chat together, so the list can answer too late. */
    @Test
    void aChatStartedFromAFriendsCardStaysInTheListWhenTheListAnswersLate() throws Exception {
        startToolkit();
        ChatPreviewServer server = new ChatPreviewServer(false);
        CompletableFuture<Void> chatIsOpen = new CompletableFuture<>();
        ApiClient lateList = new ApiClient() {
            @Override
            public CompletableFuture<HttpResponse<String>> request(String serverUrl, String path, String method,
                    String json, String bearerToken, String idempotencyKey) {
                if (!path.equals("/api/conversations/direct")) {
                    var answer = super.request(serverUrl, path, method, json, bearerToken, idempotencyKey);
                    boolean list = path.equals("/api/conversations");
                    return list ? answer.thenCombine(chatIsOpen, (response, open) -> response) : answer;
                }
                // Later than the list, so the list was read before the new chat existed.
                return CompletableFuture.supplyAsync(() -> null, CompletableFuture.delayedExecutor(500, TimeUnit.MILLISECONDS))
                        .thenCompose(waited -> super.request(serverUrl, path, method, json, bearerToken, idempotencyKey));
            }
        };
        ChatController controller = ChatPreviewApplication.createController(lateList, server,
                Files.createTempFile("iwish-ui-outbox", ".json"));
        Stage[] stage = new Stage[1];
        try {
            onFx(() -> {
                stage[0] = new Stage();
                Scene scene = new Scene(ChatPreviewApplication.loadPage(controller), 1280, 800);
                AppTheme.apply(scene);
                stage[0].setScene(scene);
                stage[0].show();
                controller.openChatWith(ChatPreviewServer.MONA);
                controller.openChatWith(ChatPreviewServer.MONA); // a double press sends one request
            });
            waitFor(() -> !composer(stage[0]).isDisabled(), "Mona's chat open");
            chatIsOpen.complete(null);
            waitFor(() -> rows(stage[0]) >= 4, "the late list");
            onFx(() -> assertEquals(5, rows(stage[0]), "four old chats and the new one"));
        } finally {
            onFx(() -> { controller.close(); if (stage[0] != null) stage[0].close(); });
            lateList.close();
            server.close();
        }
    }

    @FunctionalInterface
    private interface ChatStory { void run(ChatPreviewServer server, ChatController controller, Stage stage) throws Exception; }

    private static void withChat(ChatStory story) throws Exception {
        startToolkit();
        ChatPreviewServer server = new ChatPreviewServer(false);
        ApiClient http = new ApiClient();
        ChatController controller = ChatPreviewApplication.createController(http, server,
                Files.createTempFile("iwish-ui-outbox", ".json"));
        Stage[] stage = new Stage[1];
        try {
            onFx(() -> {
                stage[0] = new Stage();
                Scene scene = new Scene(ChatPreviewApplication.loadPage(controller), 1280, 800);
                AppTheme.apply(scene);
                stage[0].setScene(scene);
                stage[0].show();
            });
            waitFor(() -> rows(stage[0]) == 4, "four direct conversations");
            story.run(server, controller, stage[0]);
        } finally {
            onFx(() -> { controller.close(); if (stage[0] != null) stage[0].close(); });
            http.close();
            server.close();
        }
    }

    private static void openOmar(ChatController controller, Stage stage) throws Exception {
        openOmar(controller, stage, 6);
    }

    private static void openOmar(ChatController controller, Stage stage, int messages) throws Exception {
        onFx(() -> controller.openConversation(Conversation.direct("15", new ChatUser("2", "omar", "Omar Khaled"))));
        waitFor(() -> texts(stage).size() == messages, "Omar's saved history");
    }

    private static MessageComposer composer(Stage stage) {
        return (MessageComposer) stage.getScene().lookup(".composer-area");
    }

    private static MessageThread threadOf(Stage stage) {
        return (MessageThread) stage.getScene().lookup(".message-thread");
    }

    /** Bubble texts from top to bottom. */
    private static List<String> texts(Stage stage) {
        return stage.getScene().getRoot().lookupAll(".message-row").stream()
                .map(node -> ((MessageBubble) node).message().body()).toList();
    }

    private static List<String> statusTexts(Stage stage) {
        return stage.getScene().getRoot().lookupAll(".message-status").stream()
                .map(node -> ((Label) node).getText()).toList();
    }

    private static int rows(Stage stage) {
        return stage.getScene().getRoot().lookupAll(".conversation-row").size();
    }

    private static boolean atBottom(Stage stage) {
        MessageThread thread = (MessageThread) stage.getScene().lookup(".message-thread");
        return thread.getVvalue() >= thread.getVmax() - 0.001;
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
