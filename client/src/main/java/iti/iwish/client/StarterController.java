package iti.iwish.client;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;

public class StarterController implements AutoCloseable {
    @FXML private TextField serverUrl;
    @FXML private Button checkButton;
    @FXML private Label status;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3)).build();
    private boolean closed;

    @FXML
    private void initialize() {
        serverUrl.setText(System.getProperty("iwish.server.url",
                System.getenv().getOrDefault("IWISH_SERVER_URL", "http://localhost:9000")));
        Platform.runLater(this::checkConnection);
    }

    @FXML
    private void checkConnection() {
        final HttpRequest request;
        try {
            URI base = URI.create(serverUrl.getText().trim());
            if (!"http".equalsIgnoreCase(base.getScheme()) || base.getHost() == null
                    || base.getUserInfo() != null || base.getQuery() != null
                    || base.getFragment() != null
                    || !(base.getPath().isEmpty() || base.getPath().equals("/"))) {
                throw new IllegalArgumentException();
            }
            request = HttpRequest.newBuilder(base.resolve("/api/health"))
                    .timeout(Duration.ofSeconds(5)).GET().build();
        } catch (IllegalArgumentException error) {
            status.setText("Enter a server address such as http://localhost:9000");
            return;
        }
        checkButton.setDisable(true);
        serverUrl.setDisable(true);
        status.setText("Connecting...");
        http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .whenComplete((response, error) -> Platform.runLater(() -> {
                    if (closed) return;
                    checkButton.setDisable(false);
                    serverUrl.setDisable(false);
                    if (error != null) {
                        status.setText("Cannot reach the server. Start it and check the address.");
                    } else if (response.statusCode() == 200
                            && response.body().trim().equals("{\"status\":\"ok\"}")) {
                        status.setText("Connected to the i-Wish HTTP server.");
                    } else {
                        status.setText("Unexpected server response (HTTP " + response.statusCode() + ").");
                    }
                }));
    }

    @Override
    public void close() {
        closed = true;
        http.shutdownNow();
    }
}
