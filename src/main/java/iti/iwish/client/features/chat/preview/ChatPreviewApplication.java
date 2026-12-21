package iti.iwish.client.features.chat.preview;

import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.auth.SessionUser;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.styles.AppTheme;
import iti.iwish.client.features.chat.direct.data.DirectChatApi;
import iti.iwish.client.features.chat.direct.logic.DirectChatService;
import iti.iwish.client.features.chat.direct.ui.ChatController;
import iti.iwish.client.features.chat.seen.data.SeenApi;
import iti.iwish.client.features.chat.seen.logic.SeenService;
import iti.iwish.client.features.chat.shared.data.ChatApi;
import iti.iwish.client.features.chat.shared.data.OutboxFile;
import iti.iwish.client.features.chat.shared.logic.ConversationService;
import iti.iwish.client.features.chat.shared.logic.MessageSender;
import iti.iwish.client.features.chat.shared.logic.OutgoingMessageQueue;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

/** Developer preview of the direct chat screen against ChatPreviewServer (fictional data). */
public final class ChatPreviewApplication extends Application {
    private ChatPreviewServer server;
    private ApiClient http;
    private ChatController controller;

    @Override
    public void start(Stage stage) throws Exception {
        server = new ChatPreviewServer(true);
        http = new ApiClient();
        controller = createController(http, server, Files.createTempFile("iwish-preview-outbox", ".json"));
        Scene scene = new Scene(loadPage(controller), 1280, 800);
        AppTheme.apply(scene);
        stage.setTitle("i-Wish — Messages preview (fictional data)");
        stage.setMinWidth(900);
        stage.setMinHeight(600);
        stage.setScene(scene);
        stage.show();
        controller.openConversation(ChatPreviewServer.FIRST_CONVERSATION);
    }

    /** Wires the direct chat screen the same way ClientApplication does, with a preview session. */
    public static ChatController createController(ApiClient http, ChatPreviewServer server, Path outbox) {
        ChatApi api = new ChatApi(http, previewSession(server));
        MessageSender sender = new MessageSender(api, new OutgoingMessageQueue(new OutboxFile(outbox)), Platform::runLater);
        return new ChatController(new ConversationService(api), new DirectChatService(new DirectChatApi(api)), sender,
                new SeenService(new SeenApi(api)), ChatPreviewServer.YOU);
    }

    public static ClientSession previewSession(ChatPreviewServer server) {
        ClientSession session = new ClientSession(server.origin());
        var you = ChatPreviewServer.YOU;
        session.establish(server.origin(), ChatPreviewServer.TOKEN, Instant.now().plus(Duration.ofDays(1)),
                new SessionUser(you.id(), you.username(), "you@example.test", you.displayName()));
        return session;
    }

    public static Parent loadPage(ChatController controller) throws IOException {
        FXMLLoader loader = new FXMLLoader(ChatPreviewApplication.class.getResource("chat-preview.fxml"));
        loader.setControllerFactory(type -> {
            if (type == ChatController.class) return controller;
            throw new IllegalArgumentException("Unknown controller: " + type.getName());
        });
        return loader.load();
    }

    @Override
    public void stop() {
        if (controller != null) controller.close();
        if (http != null) http.close();
        if (server != null) server.close();
    }
}
