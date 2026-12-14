package iti.iwish.client.features.chat;

import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.auth.SessionUser;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.styles.AppTheme;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

public final class ChatPreviewApplication extends Application {
    private ChatPreviewServer server;
    private ApiClient http;
    private ChatController controller;

    @Override
    public void start(Stage stage) throws Exception {
        server = new ChatPreviewServer(true);
        http = new ApiClient();
        controller = new ChatController(new ChatApi(http, previewSession(server)), ChatPreviewServer.YOU.id());
        Scene scene = new Scene(loadPage(controller), 1280, 800);
        AppTheme.apply(scene);
        stage.setTitle("i-Wish — Messages preview (fictional data)");
        stage.setMinWidth(900);
        stage.setMinHeight(600);
        stage.setScene(scene);
        stage.show();
        controller.openConversation(ChatPreviewServer.FIRST_CONVERSATION);
    }

    static ClientSession previewSession(ChatPreviewServer server) {
        ClientSession session = new ClientSession(server.origin());
        var you = ChatPreviewServer.YOU;
        session.establish(server.origin(), ChatPreviewServer.TOKEN, java.time.Instant.now().plus(java.time.Duration.ofDays(1)),
                new SessionUser(you.id(), you.username(), "you@example.test", you.displayName()));
        return session;
    }

    static Parent loadPage(ChatController controller) throws java.io.IOException {
        FXMLLoader loader = new FXMLLoader(ChatController.class.getResource("chat-preview.fxml"));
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
