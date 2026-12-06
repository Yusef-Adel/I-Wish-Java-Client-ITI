package iti.iwish.client;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class ClientApplication extends Application {
    private StarterController controller;

    @Override
    public void start(Stage stage) throws Exception {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("starter.fxml"));
        Scene scene = new Scene(loader.load(), 680, 360);
        controller = loader.getController();
        stage.setTitle("i-Wish - Client starter");
        stage.setMinWidth(560);
        stage.setMinHeight(320);
        stage.setScene(scene);
        stage.show();
    }

    @Override
    public void stop() {
        if (controller != null) controller.close();
    }
}
