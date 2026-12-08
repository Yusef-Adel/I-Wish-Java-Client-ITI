package iti.iwish.client.common.styles;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

/** Developer component specimens only; no domain APIs or sample accounts. */
public final class StylePreviewApplication extends Application {
    @Override
    public void start(Stage stage) throws Exception {
        Scene scene = new Scene(FXMLLoader.load(getClass().getResource("component-gallery.fxml")), 1280, 800);
        AppTheme.apply(scene);
        stage.setTitle("i-Wish — UI component reference");
        stage.setMinWidth(900);
        stage.setMinHeight(640);
        stage.setScene(scene);
        stage.show();
    }
}
