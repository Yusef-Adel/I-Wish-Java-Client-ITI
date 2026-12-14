package iti.iwish.client.features.friends;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.http.ApiException;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class FriendRequestsApi {

    private final ApiClient http;
    private final ClientSession session;

    public FriendRequestsApi(ApiClient http, ClientSession session) {
        this.http = http;
        this.session = session;
    }

    public CompletableFuture<List<Friendship>> listIncomingRequests() {
        ClientSession.Snapshot snapshot = requireSession();

        String origin = snapshot.serverUrl();
        String token = snapshot.token();

        return http.request(
                origin,
                "/api/friend-requests?direction=incoming",
                "GET",
                null,
                token,
                null
        ).thenApply(response -> {
            success(response, origin, token);
            return parseFriendships(response.body());
        });
    }

    public CompletableFuture<Void> acceptRequest(String requestId) {
        return updateRequest(requestId, "ACCEPT");
    }

    public CompletableFuture<Void> declineRequest(String requestId) {
        return updateRequest(requestId, "DECLINE");
    }

    private CompletableFuture<Void> updateRequest(
            String requestId,
            String decision
    ) {
        ClientSession.Snapshot snapshot = requireSession();

        String origin = snapshot.serverUrl();
        String token = snapshot.token();

        String id = requireId(requestId);

        JsonObject body = new JsonObject();
        body.addProperty("decision", decision);

        return http.request(
                origin,
                "/api/friend-requests/" + id,
                "PUT",
                body.toString(),
                token,
                null
        ).thenApply(response -> {
            success(response, origin, token);
            return null;
        });
    }

    private ClientSession.Snapshot requireSession() {
        return session.snapshot().orElseThrow(
                () -> new ApiException(
                        401,
                        "UNAUTHENTICATED",
                        "Please sign in again."
                )
        );
    }

    private void success(
            HttpResponse<String> response,
            String origin,
            String token
    ) {
        int status = response.statusCode();

        if (status >= 200 && status < 300) {
            return;
        }

        if (status == 401) {
            session.clearIfToken(origin, token);
        }

        throw ApiException.fromResponse(response);
    }

    private List<Friendship> parseFriendships(String responseBody) {
        try {
            JsonObject root = JsonParser.parseString(responseBody)
                    .getAsJsonObject();

            JsonArray items = root.getAsJsonArray("items");

            List<Friendship> requests = new ArrayList<>();

            for (JsonElement element : items) {
                JsonObject item = element.getAsJsonObject();

                Friend.FriendUser requester = parseUser(
                        item.getAsJsonObject("requester")
                );

                Friend.FriendUser recipient = parseUser(
                        item.getAsJsonObject("recipient")
                );

                Friendship friendship = new Friendship(
                        item.get("id").getAsString(),
                        requester,
                        recipient,
                        item.get("status").getAsString()
                );

                requests.add(friendship);
            }

            return requests;

        } catch (RuntimeException error) {
            throw new ApiException(
                    502,
                    "UNEXPECTED_RESPONSE",
                    "The server returned an invalid friend requests response."
            );
        }
    }

    private Friend.FriendUser parseUser(JsonObject user) {
        return new Friend.FriendUser(
                user.get("id").getAsString(),
                user.get("username").getAsString(),
                user.get("displayName").getAsString()
        );
    }

    private String requireId(String id) {
        if (id == null || !id.matches("[1-9][0-9]*")) {
            throw new IllegalArgumentException("Invalid request ID.");
        }

        return id;
    }
}