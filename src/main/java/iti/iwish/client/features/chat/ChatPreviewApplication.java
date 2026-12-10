package iti.iwish.client.features.chat;

import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.auth.SessionUser;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.styles.AppTheme;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.geometry.Insets;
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
        controller = new ChatController(new ChatApi(http, previewSession(server)), ChatPreviewServer.YOU.id());
        // In the real app the shell supplies the page padding; the preview adds its own.
        Scene scene = new Scene(page(load(controller)), 1280, 800);
        AppTheme.apply(scene);
        stage.setTitle("i-Wish — Messages preview (fictional data)");
        stage.setMinWidth(900);
        stage.setMinHeight(600);
        stage.setScene(scene);
        stage.show();
        // Land in a conversation right away so the whole screen is visible.
        controller.openConversation(ChatPreviewServer.FIRST_CONVERSATION);
    }

    /** A signed-in session for the fictional preview user on the local preview server. */
    static ClientSession previewSession(ChatPreviewServer server) {
        ClientSession session = new ClientSession(server.origin());
        var you = ChatPreviewServer.YOU;
        session.establish(server.origin(), ChatPreviewServer.TOKEN, java.time.Instant.now().plus(java.time.Duration.ofDays(1)),
                new SessionUser(you.id(), you.username(), "you@example.test", you.displayName()));
        return session;
    }

    /** Stands in for the app shell around the screen: page padding and the "Messages" title. */
    static Parent page(Parent chat) {
        javafx.scene.control.Label title = new javafx.scene.control.Label("Messages");
        title.getStyleClass().add("title");
        javafx.scene.layout.VBox page = new javafx.scene.layout.VBox(20, title, chat);
        javafx.scene.layout.VBox.setVgrow(chat, javafx.scene.layout.Priority.ALWAYS);
        page.setPadding(new Insets(28));
        return page;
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
