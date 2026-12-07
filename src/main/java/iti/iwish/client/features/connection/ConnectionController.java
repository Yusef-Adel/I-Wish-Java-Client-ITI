package iti.iwish.client.features.connection;

import java.util.concurrent.CompletableFuture;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;

public class ConnectionController implements AutoCloseable {
    @FXML private TextField serverUrl;
    @FXML private Button checkButton;
    @FXML private Label status;

    private final ConnectionApi api;
    private boolean closed;

    public ConnectionController(ConnectionApi api) {
        this.api = api;
    }

    @FXML
    private void initialize() {
        serverUrl.setText(System.getProperty("iwish.server.url",
                System.getenv().getOrDefault("IWISH_SERVER_URL", "http://localhost:9000")));
        Platform.runLater(this::checkConnection);
    }

    @FXML
    private void checkConnection() {
        final CompletableFuture<ConnectionStatus> result;
        try {
            result = api.check(serverUrl.getText());
        } catch (IllegalArgumentException error) {
            status.setText("Enter a server address such as http://localhost:9000");
            return;
        }
        checkButton.setDisable(true);
        serverUrl.setDisable(true);
        status.setText("Connecting...");
        result.whenComplete((connection, error) -> Platform.runLater(() -> {
            if (closed) return;
            checkButton.setDisable(false);
            serverUrl.setDisable(false);
            status.setText(error == null ? connection.message()
                    : "Cannot reach the server. Start it and check the address.");
        }));
    }

    @Override
    public void close() {
        closed = true;
    }
}
