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

public final class FriendsApi {
    private static final int PAGE_SIZE = 50;

    private final ApiClient http;
    private final ClientSession session;

    public FriendsApi(ApiClient http, ClientSession session) {
        this.http = http;
        this.session = session;
    }

    public CompletableFuture<List<Friend>> listFriends() {
        return listFriendsPage(0, new ArrayList<>());
    }

    private CompletableFuture<List<Friend>> listFriendsPage(
            long afterId,
            List<Friend> allFriends
    ) {
        ClientSession.Snapshot snapshot = requireSession();
        String origin = snapshot.serverUrl();
        String token = snapshot.token();

        String path = "/api/friends?afterId=" + afterId
                + "&limit=" + PAGE_SIZE;

        return http.request(
                origin,
                path,
                "GET",
                null,
                token,
                null
        ).thenCompose(response -> {
            success(response, origin, token, 200);

            FriendsPage page = parseFriendsPage(response.body());
            allFriends.addAll(page.items());

            if (page.nextAfterId() == null) {
                return CompletableFuture.completedFuture(
                        List.copyOf(allFriends)
                );
            }

            long nextAfterId = parseNextAfterId(page.nextAfterId());

            if (nextAfterId <= afterId) {
                return CompletableFuture.failedFuture(
                        new ApiException(
                                502,
                                "UNEXPECTED_RESPONSE",
                                "The server returned an invalid pagination cursor."
                        )
                );
            }

            return listFriendsPage(nextAfterId, allFriends);
        });
    }

    public CompletableFuture<Void> sendFriendRequest(String recipientId) {
        ClientSession.Snapshot snapshot = requireSession();
        String origin = snapshot.serverUrl();
        String token = snapshot.token();

        JsonObject body = new JsonObject();
        body.addProperty("recipientId", requireId(recipientId));

        return http.request(
                origin,
                "/api/friend-requests",
                "POST",
                body.toString(),
                token,
                null
        ).thenApply(response -> {
            if (response.statusCode() == 200
                    || response.statusCode() == 201) {
                return null;
            }

            handleUnauthorized(response, origin, token);
            throw ApiException.fromResponse(response);
        });
    }

    public CompletableFuture<Void> removeFriend(String friendUserId) {
        ClientSession.Snapshot snapshot = requireSession();
        String origin = snapshot.serverUrl();
        String token = snapshot.token();
        String id = requireId(friendUserId);

        return http.request(
                origin,
                "/api/friends/" + id,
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

        handleUnauthorized(response, origin, token);
        throw ApiException.fromResponse(response);
    }

    private void handleUnauthorized(
            HttpResponse<String> response,
            String origin,
            String token
    ) {
        if (response.statusCode() == 401) {
            session.clearIfToken(origin, token);
        }
    }

    private FriendsPage parseFriendsPage(String responseBody) {
        try {
            JsonObject root = JsonParser.parseString(responseBody)
                    .getAsJsonObject();

            JsonArray items = root.getAsJsonArray("items");
            List<Friend> friends = new ArrayList<>();

            for (JsonElement element : items) {
                JsonObject item = element.getAsJsonObject();
                JsonObject friendObject = item.getAsJsonObject("friend");

                String birthDate = friendObject.has("birthDate")
                        && !friendObject.get("birthDate").isJsonNull()
                        ? friendObject.get("birthDate").getAsString()
                        : null;

                Friend.FriendUser friendUser = new Friend.FriendUser(
                        friendObject.get("id").getAsString(),
                        friendObject.get("username").getAsString(),
                        friendObject.get("displayName").getAsString(),
                        birthDate
                );

                friends.add(new Friend(
                        item.get("id").getAsString(),
                        friendUser
                ));
            }

            String nextAfterId = root.has("nextAfterId")
                    && !root.get("nextAfterId").isJsonNull()
                    ? root.get("nextAfterId").getAsString()
                    : null;

            return new FriendsPage(friends, nextAfterId);
        } catch (RuntimeException error) {
            throw new ApiException(
                    502,
                    "UNEXPECTED_RESPONSE",
                    "The server returned an invalid friends response."
            );
        }
    }

    private long parseNextAfterId(String value) {
        try {
            long id = Long.parseLong(value);

            if (id <= 0) {
                throw new NumberFormatException();
            }

            return id;
        } catch (NumberFormatException error) {
            throw new ApiException(
                    502,
                    "UNEXPECTED_RESPONSE",
                    "The server returned an invalid pagination cursor."
            );
        }
    }

    private String requireId(String id) {
        if (id == null || !id.matches("[1-9][0-9]*")) {
            throw new IllegalArgumentException("Invalid user ID.");
        }

        return id;
    }

    private record FriendsPage(
            List<Friend> items,
            String nextAfterId
    ) {}
}