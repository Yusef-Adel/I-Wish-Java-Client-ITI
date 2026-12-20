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

    public CompletableFuture<RequestsPage> listIncomingRequests(long afterId, int limit) {
        return listRequests("incoming", afterId, limit);
    }

    public CompletableFuture<RequestsPage> listOutgoingRequests(long afterId, int limit) {
        return listRequests("outgoing", afterId, limit);
    }

    private CompletableFuture<RequestsPage> listRequests(
            String direction,
            long afterId,
            int limit
    ) {
        if (afterId < 0 || limit < 1 || limit > 100) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Invalid pagination parameters.")
            );
        }

        ClientSession.Snapshot snapshot = requireSession();
        String origin = snapshot.serverUrl();
        String token = snapshot.token();

        String path = "/api/friend-requests?direction=" + direction
                + "&afterId=" + afterId
                + "&limit=" + limit;

        return http.request(
                origin,
                path,
                "GET",
                null,
                token,
                null
        ).thenApply(response -> {
            success(response, origin, token, 200);
            return parseRequestPage(response.body());
        });
    }

    public CompletableFuture<Friendship> getRequest(String requestId) {
        ClientSession.Snapshot snapshot = requireSession();
        String origin = snapshot.serverUrl();
        String token = snapshot.token();
        String id = requireId(requestId);

        return http.request(
                origin,
                "/api/friend-requests/" + id,
                "GET",
                null,
                token,
                null
        ).thenApply(response -> {
            success(response, origin, token, 200);
            return parseFriendship(response.body());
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
            success(response, origin, token, 200);
            return null;
        });
    }

    public CompletableFuture<Void> cancelRequest(String requestId) {
        ClientSession.Snapshot snapshot = requireSession();
        String origin = snapshot.serverUrl();
        String token = snapshot.token();
        String id = requireId(requestId);

        return http.request(
                origin,
                "/api/friend-requests/" + id,
                "DELETE",
                null,
                token,
                null
        ).thenApply(response -> {
            success(response, origin, token, 204);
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
            String token,
            int expectedStatus
    ) {
        if (response.statusCode() == expectedStatus) {
            return;
        }

        if (response.statusCode() == 401) {
            session.clearIfToken(origin, token);
        }

        throw ApiException.fromResponse(response);
    }

    private RequestsPage parseRequestPage(String responseBody) {
        try {
            JsonObject root = JsonParser.parseString(responseBody)
                    .getAsJsonObject();

            JsonArray items = root.getAsJsonArray("items");
            List<Friendship> requests = new ArrayList<>();

            for (JsonElement element : items) {
                requests.add(parseFriendship(element.getAsJsonObject()));
            }

            String nextAfterId = root.has("nextAfterId")
                    && !root.get("nextAfterId").isJsonNull()
                    ? root.get("nextAfterId").getAsString()
                    : null;

            long totalCount = root.get("totalCount").getAsLong();

            if (totalCount < 0) {
                throw new IllegalArgumentException();
            }

            return new RequestsPage(requests, nextAfterId, totalCount);
        } catch (RuntimeException error) {
            throw new ApiException(
                    502,
                    "UNEXPECTED_RESPONSE",
                    "The server returned an invalid friend requests response."
            );
        }
    }

    private Friendship parseFriendship(String responseBody) {
        try {
            return parseFriendship(
                    JsonParser.parseString(responseBody).getAsJsonObject()
            );
        } catch (RuntimeException error) {
            throw new ApiException(
                    502,
                    "UNEXPECTED_RESPONSE",
                    "The server returned an invalid friend request response."
            );
        }
    }

    private Friendship parseFriendship(JsonObject item) {
        Friend.FriendUser requester = parseUser(
                item.getAsJsonObject("requester")
        );

        Friend.FriendUser recipient = parseUser(
                item.getAsJsonObject("recipient")
        );

        return new Friendship(
                item.get("id").getAsString(),
                requester,
                recipient,
                item.get("status").getAsString()
        );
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

    public record RequestsPage(
            List<Friendship> items,
            String nextAfterId,
            long totalCount
    ) {}
}
