package iti.iwish.client.features.connection;

import iti.iwish.client.common.http.ApiClient;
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
}
