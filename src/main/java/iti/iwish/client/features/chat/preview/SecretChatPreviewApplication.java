package iti.iwish.client.features.chat.preview;

import iti.iwish.client.common.styles.AppTheme;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

public final class SecretChatPreviewApplication extends Application {
    @Override
    public void start(Stage stage) throws Exception {
        Scene scene = new Scene(FXMLLoader.load(getClass().getResource("secret-chat-preview.fxml")), 1280, 800);
        AppTheme.apply(scene);
        stage.setTitle("i-Wish — Secret chat preview (sample data)");
        stage.setMinWidth(900);
        stage.setMinHeight(600);
        stage.setScene(scene);
        stage.show();
    }
}
