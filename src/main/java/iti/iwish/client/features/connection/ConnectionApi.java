package iti.iwish.client.features.connection;

import iti.iwish.client.common.http.ApiClient;
import com.google.gson.JsonParser;
import java.util.concurrent.CompletableFuture;

public class ConnectionApi {
    private final ApiClient apiClient;

    public ConnectionApi(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public CompletableFuture<ConnectionStatus> check(String serverUrl) {
        return apiClient.get(serverUrl, "/api/health").thenApply(response -> {
            if (response.statusCode() == 200 && response.body().trim().equals("{\"status\":\"ok\"}")) {
                return new ConnectionStatus(true, "Connected to the i-Wish HTTP server.");
            }
            return new ConnectionStatus(false, "Unexpected server response (HTTP " + response.statusCode() + ").");
        });
    }

    public CompletableFuture<ConnectionStatus> checkDatabase(String serverUrl) {
        return apiClient.get(serverUrl, "/api/ready").thenApply(response -> {
            try {
                var body = JsonParser.parseString(response.body()).getAsJsonObject();
                if (response.statusCode() == 200 && body.get("status").getAsString().equals("ready")
                        && body.get("schemaVersion").getAsInt() == 1) {
                    return new ConnectionStatus(true, "Server and MySQL schema are ready.");
                }
            } catch (RuntimeException error) {
                // A proxy or incompatible server may return non-contract content.
            }
            return new ConnectionStatus(false, "Database is not ready (HTTP " + response.statusCode() + ").");
        });
    }
}
