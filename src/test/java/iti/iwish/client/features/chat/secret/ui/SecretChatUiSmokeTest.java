package iti.iwish.client.features.chat.secret.ui;

import iti.iwish.client.common.components.StateView;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.styles.AppTheme;
import iti.iwish.client.features.chat.preview.ChatPreviewServer;
import iti.iwish.client.features.chat.preview.SecretChatPreviewApplication;
import iti.iwish.client.features.chat.shared.ui.MessageComposer;
import java.awt.image.BufferedImage;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named = "iwish.chatUiTest", matches = "true")
class SecretChatUiSmokeTest {
    @Test
    void listsOpensSendsJoinsAndExplainsRefusals() throws Exception {
        startToolkit();
        ChatPreviewServer server = new ChatPreviewServer(false);
        ApiClient http = new ApiClient();
        SecretChatController controller = SecretChatPreviewApplication.createController(http, server,
                Files.createTempFile("iwish-secret-outbox", ".json"));
        Stage[] stage = new Stage[1];
        try {
            onFx(() -> {
                stage[0] = new Stage();
                Scene scene = new Scene(SecretChatPreviewApplication.loadPage(controller), 1280, 800);
                AppTheme.apply(scene);
                stage[0].setScene(scene);
                stage[0].show();
            });
            waitFor(() -> rows(stage[0]) == 2, "two secret chats (direct chats skipped)");
            snapshot(stage[0], "target/secret-nothing-open.png");

            onFx(() -> row(stage[0], "17").fire());
            waitFor(() -> bubbles(stage[0]) == 3, "secret history loaded");
            onFx(() -> {
                assertEquals("Gift item #12", header(stage[0]).itemText());
                assertTrue(senderNames(stage[0]).containsAll(List.of("Omar Khaled", "Sara Mostafa")),
                        "Each friend's name shows above their bubble");
                MessageComposer composer = (MessageComposer) stage[0].getScene().lookup(".composer-area");
                composer.setText("Ordering it tonight 🎁");
                composer.sendControl().fire();
            });
            waitFor(() -> bubbles(stage[0]) == 4 && statusTexts(stage[0]).isEmpty(), "sent and saved");
            snapshot(stage[0], "target/secret-chat.png");

            onFx(() -> {
                controller.openSecretChat("40");
                controller.openSecretChat("40"); // double click: ignored while waiting
            });
            waitFor(() -> rows(stage[0]) == 3 && "Gift item #40".equals(header(stage[0]).itemText()),
                    "joining a new item's chat adds and opens it");
            waitFor(() -> "Start planning".equals(threadState(stage[0]).titleText()), "empty secret chat state");

            onFx(() -> controller.openSecretChat("7"));
            waitFor(() -> threadState(stage[0]).isShowingError(), "owner is refused");
            onFx(() -> assertTrue(errorText(stage[0]).contains("owner never can")));
            snapshot(stage[0], "target/secret-chat-refused.png");

            onFx(() -> controller.openSecretChat("99"));
            waitFor(() -> errorText(stage[0]).contains("no longer available"), "removed item is explained");

            onFx(() -> row(stage[0], "17").fire());
            waitFor(() -> bubbles(stage[0]) == 4, "history reloads after switching back");
            onFx(() -> { stage[0].setWidth(900); stage[0].setHeight(600); });
            snapshot(stage[0], "target/secret-chat-small.png");
        } finally {
            onFx(() -> { controller.close(); if (stage[0] != null) stage[0].close(); });
            http.close();
            server.close();
        }
    }

    /** "Secret chat" on a wish card opens this screen and the new chat together, so the list can answer too late. */
    @Test
    void aChatStartedFromAWishCardStaysInTheListWhenTheListAnswersLate() throws Exception {
        startToolkit();
        ChatPreviewServer server = new ChatPreviewServer(false);
        CompletableFuture<Void> chatIsOpen = new CompletableFuture<>();
        ApiClient lateList = new ApiClient() {
            @Override
            public CompletableFuture<HttpResponse<String>> request(String serverUrl, String path, String method,
                    String json, String bearerToken, String idempotencyKey) {
                if (!path.endsWith("/secret-conversation")) {
                    var answer = super.request(serverUrl, path, method, json, bearerToken, idempotencyKey);
                    boolean list = path.equals("/api/conversations");
                    return list ? answer.thenCombine(chatIsOpen, (response, open) -> response) : answer;
                }
                // Later than the list, so the list was read before the new chat existed.
                return CompletableFuture.supplyAsync(() -> null, CompletableFuture.delayedExecutor(500, TimeUnit.MILLISECONDS))
                        .thenCompose(waited -> super.request(serverUrl, path, method, json, bearerToken, idempotencyKey));
            }
        };
        SecretChatController controller = SecretChatPreviewApplication.createController(lateList, server,
                Files.createTempFile("iwish-secret-outbox", ".json"));
        Stage[] stage = new Stage[1];
        try {
            onFx(() -> {
                stage[0] = new Stage();
                Scene scene = new Scene(SecretChatPreviewApplication.loadPage(controller), 1280, 800);
                AppTheme.apply(scene);
                stage[0].setScene(scene);
                stage[0].show();
                controller.openSecretChat("40");
            });
            waitFor(() -> "Start planning".equals(threadState(stage[0]).titleText()), "the new secret chat");
            chatIsOpen.complete(null);
            waitFor(() -> rows(stage[0]) >= 2, "the late list");
            onFx(() -> assertEquals(3, rows(stage[0]), "two old chats and the new one"));
        } finally {
            onFx(() -> { controller.close(); if (stage[0] != null) stage[0].close(); });
            lateList.close();
            server.close();
        }
    }

    private static SecretChatHeader header(Stage stage) {
        return (SecretChatHeader) stage.getScene().lookup(".chat-header");
    }

    private static StateView threadState(Stage stage) {
        return (StateView) stage.getScene().lookup(".chat-panel").lookup(".state-view");
    }

    private static String errorText(Stage stage) {
        StateView state = threadState(stage);
        return state.titleText() + " " + state.detailText();
    }

    private static SecretChatRow row(Stage stage, String id) {
        return stage.getScene().getRoot().lookupAll(".conversation-row").stream()
                .map(node -> (SecretChatRow) node)
                .filter(row -> row.chat().id().equals(id)).findFirst().orElseThrow();
    }

    private static int rows(Stage stage) {
        return stage.getScene().getRoot().lookupAll(".conversation-row").size();
    }

    private static int bubbles(Stage stage) {
        return stage.getScene().getRoot().lookupAll(".message-row").size();
    }

    private static List<String> senderNames(Stage stage) {
        return stage.getScene().getRoot().lookupAll(".message-row").stream()
                .flatMap(row -> row.lookupAll(".message-time").stream())
                .filter(Node::isVisible).map(node -> ((Label) node).getText()).toList();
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

    private static void snapshot(Stage stage, String path) throws Exception {
        Thread.sleep(400);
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
