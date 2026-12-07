package iti.iwish.client;

import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.features.connection.ConnectionApi;
import iti.iwish.client.features.connection.ConnectionController;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class ClientApplication extends Application {
    private final ApiClient apiClient = new ApiClient();
    private ConnectionController controller;

    @Override
    public void start(Stage stage) throws Exception {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("features/connection/connection.fxml"));
        controller = new ConnectionController(new ConnectionApi(apiClient));
        loader.setControllerFactory(type -> {
            if (type == ConnectionController.class) return controller;
            throw new IllegalArgumentException("Unknown controller: " + type.getName());
        });
        Scene scene = new Scene(loader.load(), 680, 360);
        scene.getStylesheets().add(getClass().getResource("common/styles/app.css").toExternalForm());
        stage.setTitle("i-Wish - Client starter");
        stage.setMinWidth(560);
        stage.setMinHeight(320);
        stage.setScene(scene);
        stage.show();
    }

    @Override
    public void stop() {
        if (controller != null) controller.close();
        apiClient.close();
    }
}
