package iti.iwish.client.features.chat.preview;

import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.styles.AppTheme;
import iti.iwish.client.features.chat.secret.data.SecretChatApi;
import iti.iwish.client.features.chat.secret.logic.SecretChatService;
import iti.iwish.client.features.chat.secret.ui.SecretChatController;
import iti.iwish.client.features.chat.shared.data.ChatApi;
import iti.iwish.client.features.chat.shared.data.OutboxFile;
import iti.iwish.client.features.chat.shared.logic.ConversationService;
import iti.iwish.client.features.chat.shared.logic.MessageSender;
import iti.iwish.client.features.chat.shared.logic.OutgoingMessageQueue;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

/** Developer preview of the secret gift chats against ChatPreviewServer (fictional data). */
public final class SecretChatPreviewApplication extends Application {
    private ChatPreviewServer server;
    private ApiClient http;
    private SecretChatController controller;

    @Override
    public void start(Stage stage) throws Exception {
        server = new ChatPreviewServer(true);
        http = new ApiClient();
        controller = createController(http, server, Files.createTempFile("iwish-preview-outbox", ".json"));
        Scene scene = new Scene(loadPage(controller), 1280, 800);
        AppTheme.apply(scene);
        stage.setTitle("i-Wish — Secret chat preview (fictional data)");
        stage.setMinWidth(900);
        stage.setMinHeight(600);
        stage.setScene(scene);
        stage.show();
    }

    /** Wires the secret chat screen the same way ClientApplication does, with a preview session. */
    public static SecretChatController createController(ApiClient http, ChatPreviewServer server, Path outbox) {
        ChatApi api = new ChatApi(http, ChatPreviewApplication.previewSession(server));
        ConversationService conversations = new ConversationService(api);
        MessageSender sender = new MessageSender(api, new OutgoingMessageQueue(new OutboxFile(outbox)), Platform::runLater);
        return new SecretChatController(conversations, new SecretChatService(new SecretChatApi(api), conversations),
                sender, ChatPreviewServer.YOU);
    }

    public static Parent loadPage(SecretChatController controller) throws IOException {
        FXMLLoader loader = new FXMLLoader(SecretChatPreviewApplication.class.getResource("secret-chat-preview.fxml"));
        loader.setControllerFactory(type -> {
            if (type == SecretChatController.class) return controller;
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
