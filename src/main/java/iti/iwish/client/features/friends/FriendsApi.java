
package iti.iwish.client.features.friends;

import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.http.ApiException;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class FriendsApi {
    private final ApiClient http;
    private final ClientSession session;

    public FriendsApi(ApiClient http, ClientSession session) {
        this.http = http;
        this.session = session;
    }

    public CompletableFuture<List<Friend>> listFriends() {
        ClientSession.Snapshot snapshot = requireSession();
        String origin = snapshot.serverUrl();
        String token = snapshot.token();

        return http.request(origin, "/api/friends", "GET", null, token, null)
                .thenApply(response -> {
                    success(response, 200, origin, token);
                    return parseFriends(response.body());
                });
    }

    public CompletableFuture<Void> sendFriendRequest(String recipientId) {
        ClientSession.Snapshot snapshot = requireSession();
        String origin = snapshot.serverUrl();
        String token = snapshot.token();

        JsonObject body = new JsonObject();
        body.addProperty("recipientId", requireId(recipientId));

        return http.request(origin, "/api/friend-requests", "POST", body.toString(), token, null)
                .thenApply(response -> {
                    success(response, 201, origin, token);
                    return null;
                });
    }

    public CompletableFuture<Void> removeFriend(String friendUserId) {
        ClientSession.Snapshot snapshot = requireSession();
        String origin = snapshot.serverUrl();
        String token = snapshot.token();
        String id = requireId(friendUserId);

        return http.request(origin, "/api/friends/" + id, "DELETE", null, token, null)
                .thenApply(response -> {
                    success(response, 204, origin, token);
                    return null;
                });
    }

    private ClientSession.Snapshot requireSession() {
        return session.snapshot().orElseThrow(
                () -> new ApiException(401, "UNAUTHENTICATED", "Please sign in again.")
        );
    }

    private void success(
            HttpResponse<String> response,
            int expectedStatus,
            String origin,
            String token
    ) {
        if (response.statusCode() == expectedStatus) {
            return;
        }

        if (response.statusCode() == 401) {
            session.clearIfToken(origin, token);
        }

        throw ApiException.fromResponse(response);
    }

    private List<Friend> parseFriends(String responseBody) {
        try {
            JsonObject root = JsonParser.parseString(responseBody).getAsJsonObject();
            JsonArray items = root.getAsJsonArray("items");

            List<Friend> friends = new ArrayList<>();

            for (JsonElement element : items) {
                JsonObject item = element.getAsJsonObject();
                JsonObject friendObject = item.getAsJsonObject("friend");

                Friend.FriendUser friendUser = new Friend.FriendUser(
                        friendObject.get("id").getAsString(),
                        friendObject.get("username").getAsString(),
                        friendObject.get("displayName").getAsString()
                );

                Friend friend = new Friend(
                        item.get("id").getAsString(),
                        friendUser
                );

                friends.add(friend);
            }

            return friends;
        } catch (RuntimeException error) {
            throw new ApiException(
                    502,
                    "UNEXPECTED_RESPONSE",
                    "The server returned an invalid friends response."
            );
        }
    }

    private String requireId(String id) {
        if (id == null || !id.matches("[1-9][0-9]*")) {
            throw new IllegalArgumentException("Invalid user ID.");
        }

        return id;
    }
}
