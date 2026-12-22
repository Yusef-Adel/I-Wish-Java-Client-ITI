package iti.iwish.client.features.chat.direct.ui;

import iti.iwish.client.common.components.StateView;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.styles.AppTheme;
import iti.iwish.client.features.chat.preview.ChatPreviewApplication;
import iti.iwish.client.features.chat.preview.ChatPreviewServer;
import iti.iwish.client.features.chat.shared.data.OutboxFile;
import iti.iwish.client.features.chat.shared.model.ChatUser;
import iti.iwish.client.features.chat.shared.model.Conversation;
import iti.iwish.client.features.chat.shared.ui.MessageComposer;
import iti.iwish.client.features.chat.shared.ui.MessageThread;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named = "iwish.chatUiTest", matches = "true")
class ChatUiSmokeTest {
    @Test
    void opensSendsReceivesAndHandlesEmptyAndOffline() throws Exception {
        startToolkit();
        ChatPreviewServer server = new ChatPreviewServer(true);
        ApiClient http = new ApiClient();
        Path outbox = Files.createTempFile("iwish-ui-outbox", ".json");
        ChatController controller = ChatPreviewApplication.createController(http, server, outbox);
        Stage[] stage = new Stage[1];
        try {
            onFx(() -> {
                stage[0] = new Stage();
                Scene scene = new Scene(ChatPreviewApplication.loadPage(controller), 1280, 800);
                AppTheme.apply(scene);
                stage[0].setScene(scene);
                stage[0].show();
            });
            waitFor(() -> rows(stage[0]) == 4, "four direct conversations (secret chat skipped)");
            snapshot(stage[0], "target/chat-nothing-open.png");

            onFx(() -> ((ConversationList) stage[0].getScene().lookup(".conversation-panel")).searchField().setText("@sar"));
            waitFor(() -> visibleRows(stage[0]) == 1, "search narrowing the list to Sara");
            onFx(() -> ((ConversationList) stage[0].getScene().lookup(".conversation-panel")).searchField().setText(""));
            waitFor(() -> visibleRows(stage[0]) == 4, "clearing search");

            onFx(() -> controller.openConversation(Conversation.direct("15", new ChatUser("2", "omar", "Omar Khaled"))));
            waitFor(() -> bubbles(stage[0]) == 6, "Omar's saved history");
            snapshot(stage[0], "target/chat-open.png");

            onFx(() -> {
                MessageComposer composer = (MessageComposer) stage[0].getScene().lookup(".composer-area");
                composer.setText("Sara is in too, so we're at 1,200 EGP ");
                composer.inputControl().positionCaret(composer.text().length());
                composer.emojiControl().fire();
                assertTrue(composer.emojiBar().isOpen(), "Smiley opens the quick emojis");
            });
            snapshot(stage[0], "target/chat-emoji.png");
            onFx(() -> {
                MessageComposer composer = (MessageComposer) stage[0].getScene().lookup(".composer-area");
                ((javafx.scene.control.Button) composer.emojiBar().getChildren().get(1)).fire();
                assertTrue(composer.text().endsWith("🎉"), "Emoji inserted at the caret");
                composer.sendControl().fire();
            });
            waitFor(() -> bubbles(stage[0]) == 7 && statusTexts(stage[0]).equals(java.util.List.of("Sent")),
                    "sent message saved and shown with Sent under it");
            snapshot(stage[0], "target/chat-sent.png");
            waitFor(() -> statusTexts(stage[0]).equals(java.util.List.of("Seen")), "friend read it: Seen within a poll");
            snapshot(stage[0], "target/chat-seen.png");
            waitFor(() -> bubbles(stage[0]) == 8, "friend's reply picked up by polling");
            waitFor(() -> statusTexts(stage[0]).isEmpty(), "no Seen label once the friend's reply is the newest");
            waitFor(() -> atBottom(stage[0]), "history following the newest message");
            snapshot(stage[0], "target/chat-reply.png");

            onFx(() -> {
                MessageComposer composer = (MessageComposer) stage[0].getScene().lookup(".composer-area");
                composer.setText("x".repeat(2001));
                assertTrue(composer.sendControl().isDisabled(), "Over-limit text cannot be sent");
                composer.setText("");
            });

            onFx(() -> controller.openConversation(Conversation.direct("19", new ChatUser("5", "karim", "Karim Nabil"))));
            waitFor(() -> stateTitle(stage[0]).startsWith("Say hello"), "empty conversation state");
            snapshot(stage[0], "target/chat-empty.png");

            onFx(() -> controller.openChatWith(ChatPreviewServer.MONA));
            waitFor(() -> rows(stage[0]) == 5 && stateTitle(stage[0]).equals("Say hello to Mona Fathy"),
                    "new direct chat created from outside the list");

            onFx(() -> controller.openConversation(Conversation.direct("15", new ChatUser("2", "omar", "Omar Khaled"))));
            waitFor(() -> bubbles(stage[0]) == 8, "history reloads after switching back");
            onFx(() -> { stage[0].setWidth(900); stage[0].setHeight(600); });
            Thread.sleep(500);
            snapshot(stage[0], "target/chat-small.png");

            server.close();
            waitFor(() -> stage[0].getScene().lookup(".connection-note").isVisible(), "offline note while polling");
            onFx(() -> assertTrue(((Label) stage[0].getScene().lookup(".connection-note")).getText().contains("Can't reach")));
            onFx(() -> {
                MessageComposer composer = (MessageComposer) stage[0].getScene().lookup(".composer-area");
                composer.setText("Written while offline");
                composer.sendControl().fire();
                assertEquals("", composer.text(), "The composer is free for the next message");
            });
            waitFor(() -> statusTexts(stage[0]).contains("Sending…"), "unsent bubble says Sending…");
            onFx(() -> assertEquals(1, new OutboxFile(outbox).load().size(), "unsent message kept in the outbox file"));
            snapshot(stage[0], "target/chat-offline.png");
        } finally {
            onFx(() -> { controller.close(); if (stage[0] != null) stage[0].close(); });
            http.close();
            server.close();
        }
    }

    @Test
    void unfriendGreysTheChatAndStopsSending() throws Exception {
        startToolkit();
        ChatPreviewServer server = new ChatPreviewServer(false);
        ApiClient http = new ApiClient();
        Path outbox = Files.createTempFile("iwish-ui-outbox", ".json");
        ChatController controller = ChatPreviewApplication.createController(http, server, outbox);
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
            onFx(() -> controller.openConversation(Conversation.direct("15", new ChatUser("2", "omar", "Omar Khaled"))));
            waitFor(() -> bubbles(stage[0]) == 6, "Omar's saved history");
            onFx(() -> {
                MessageComposer composer = (MessageComposer) stage[0].getScene().lookup(".composer-area");
                assertEquals("0/2000", ((Label) composer.lookup(".composer-counter")).getText());
                composer.setText("Hello");
                assertEquals("5/2000", ((Label) composer.lookup(".composer-counter")).getText());
                composer.setText("");
            });

            server.unfriend("16");
            waitFor(() -> endedRows(stage[0]) == 1 && rows(stage[0]) == 4,
                    "Sara's chat kept in the list but greyed after the list refresh");

            server.unfriend("15");
            waitFor(() -> stage[0].getScene().lookup(".message-thread").getStyleClass().contains("chat-ended"),
                    "open chat greyed after the poll is refused");
            onFx(() -> {
                MessageComposer composer = (MessageComposer) stage[0].getScene().lookup(".composer-area");
                assertTrue(composer.isDisabled(), "Sending is off");
                assertTrue(((Label) stage[0].getScene().lookup(".connection-note")).getText().contains("no longer friends"));
                assertEquals(6, bubbles(stage[0]), "Old messages stay readable " + statusTexts(stage[0]) + " " + stage[0].getScene().getRoot().lookupAll(".message-row").stream().map(n -> ((iti.iwish.client.features.chat.shared.ui.MessageBubble) n).message().body()).toList());
            });
            waitFor(() -> endedRows(stage[0]) == 2 && rows(stage[0]) == 4, "both ended chats greyed in the list");
            snapshot(stage[0], "target/chat-unfriended.png");

            onFx(() -> controller.openConversation(Conversation.direct("16", new ChatUser("3", "sara", "Sara Mostafa"))));
            waitFor(() -> stateTitle(stage[0]).equals("You're no longer friends"), "ended chat opened from the list");
            onFx(() -> assertTrue(((MessageComposer) stage[0].getScene().lookup(".composer-area")).isDisabled()));
        } finally {
            onFx(() -> { controller.close(); if (stage[0] != null) stage[0].close(); });
            http.close();
            server.close();
        }
    }

    private static int endedRows(Stage stage) {
        return stage.getScene().getRoot().lookupAll(".conversation-ended").size();
    }

    private static java.util.List<String> statusTexts(Stage stage) {
        return stage.getScene().getRoot().lookupAll(".message-status").stream()
                .map(node -> ((Label) node).getText()).toList();
    }

    private static int visibleRows(Stage stage) {
        return (int) stage.getScene().getRoot().lookupAll(".conversation-row").stream()
                .filter(node -> node.getParent() != null && node.getScene() != null).count();
    }

    private static int rows(Stage stage) {
        return stage.getScene().getRoot().lookupAll(".conversation-row").size();
    }

    private static boolean atBottom(Stage stage) {
        MessageThread thread = (MessageThread) stage.getScene().lookup(".message-thread");
        return thread.getVvalue() >= thread.getVmax() - 0.001;
    }

    private static int bubbles(Stage stage) {
        return stage.getScene().getRoot().lookupAll(".message-row").size();
    }

    private static String stateTitle(Stage stage) {
        for (var node : stage.getScene().getRoot().lookupAll(".state-view")) {
            if (node.isVisible() && node.getParent() != null && node.getParent().getStyleClass().isEmpty()) {
                return ((StateView) node).titleText();
            }
        }
        return "";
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

    private static void snapshot(Stage stage, String path) throws Exception {
        Thread.sleep(300);
        onFx(() -> {
            var image = stage.getScene().snapshot(null);
            BufferedImage png = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < png.getHeight(); y++) {
                for (int x = 0; x < png.getWidth(); x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
            Files.createDirectories(Path.of("target"));
            ImageIO.write(png, "png", Path.of(path).toFile());
        });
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
