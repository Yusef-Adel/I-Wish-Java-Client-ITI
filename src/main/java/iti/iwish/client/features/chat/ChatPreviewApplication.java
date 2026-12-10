package iti.iwish.client.features.chat;

import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.styles.AppTheme;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * DEVELOPER PREVIEW ONLY: the real chat screen against {@link ChatPreviewServer}'s fictional data.
 * Run: mvnw -Djavafx.mainClass=iti.iwish.client.features.chat.ChatPreviewLauncher javafx:run
 */
public final class ChatPreviewApplication extends Application {
    private ChatPreviewServer server;
    private ApiClient http;
    private ChatController controller;

    @Override
    public void start(Stage stage) throws Exception {
        server = new ChatPreviewServer(true);
        http = new ApiClient();
        controller = new ChatController(new ChatApi(http, server::origin, () -> ChatPreviewServer.TOKEN),
                ChatPreviewServer.YOU.id());
        Scene scene = new Scene(load(controller), 1280, 800);
        AppTheme.apply(scene);
        stage.setTitle("i-Wish — Messages preview (fictional data)");
        stage.setMinWidth(900);
        stage.setMinHeight(600);
        stage.setScene(scene);
        stage.show();
        // Land in a conversation right away so the whole screen is visible.
        controller.openConversation(ChatPreviewServer.FIRST_CONVERSATION);
    }

    static Parent load(ChatController controller) throws java.io.IOException {
        FXMLLoader loader = new FXMLLoader(ChatController.class.getResource("chat.fxml"));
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
