package iti.iwish.client.features.friends;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.http.ApiException;
import java.net.URLEncoder;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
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

    public CompletableFuture<FriendsPage> listFriends(long afterId, int limit, String search) {
        if (afterId < 0 || limit < 1 || limit > 100) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Invalid pagination parameters.")
            );
        }

        ClientSession.Snapshot snapshot = requireSession();
        String origin = snapshot.serverUrl();
        String token = snapshot.token();
        String searchText = search == null ? "" : search.trim();

        String path = "/api/friends?afterId=" + afterId
                + "&limit=" + limit
                + "&search=" + URLEncoder.encode(searchText, StandardCharsets.UTF_8);

        return http.request(
                origin,
                path,
                "GET",
                null,
                token,
                null
        ).thenApply(response -> {
            success(response, origin, token, 200);
            return parseFriendsPage(response.body());
        });
    }

    public CompletableFuture<List<UserSearchResult>> searchUsers(String search) {
        String searchText = search == null ? "" : search.trim();

        if (searchText.length() > 32) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Search text must not exceed 32 characters.")
            );
        }

        ClientSession.Snapshot snapshot = requireSession();
        String origin = snapshot.serverUrl();
        String token = snapshot.token();

        String path = "/api/friends/search?search="
                + URLEncoder.encode(searchText, StandardCharsets.UTF_8);

        return http.request(
                origin,
                path,
                "GET",
                null,
                token,
                null
        ).thenApply(response -> {
            success(response, origin, token, 200);
            return parseUserSearchResults(response.body());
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

                Friend.FriendUser friendUser = new Friend.FriendUser(
                        friendObject.get("id").getAsString(),
                        friendObject.get("username").getAsString(),
                        friendObject.get("displayName").getAsString(),
                        birthdayCountdown(friendObject)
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

            long totalCount = root.get("totalCount").getAsLong();

            if (totalCount < 0) {
                throw new IllegalArgumentException();
            }

            return new FriendsPage(friends, nextAfterId, totalCount);
        } catch (RuntimeException error) {
            throw new ApiException(
                    502,
                    "UNEXPECTED_RESPONSE",
                    "The server returned an invalid friends response."
            );
        }
    }

    private List<UserSearchResult> parseUserSearchResults(String responseBody) {
        try {
            JsonArray items = JsonParser.parseString(responseBody)
                    .getAsJsonArray();

            List<UserSearchResult> users = new ArrayList<>();

            for (JsonElement element : items) {
                JsonObject item = element.getAsJsonObject();
                JsonObject userObject = item.getAsJsonObject("user");

                Friend.FriendUser user = new Friend.FriendUser(
                        userObject.get("id").getAsString(),
                        userObject.get("username").getAsString(),
                        userObject.get("displayName").getAsString(),
                        birthdayCountdown(userObject)
                );

                String relationshipStatus = item.get("relationshipStatus").getAsString();

                users.add(new UserSearchResult(user, relationshipStatus));
            }

            return users;
        } catch (RuntimeException error) {
            throw new ApiException(
                    502,
                    "UNEXPECTED_RESPONSE",
                    "The server returned an invalid user search response."
            );
        }
    }

    private static Integer birthdayCountdown(JsonObject user) {
        var value = user.get("daysUntilBirthday");
        if (value == null || value.isJsonNull()) return null;
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException("Invalid birthday countdown");
        int days = value.getAsBigDecimal().intValueExact();
        if (days < 0 || days > 366) throw new IllegalArgumentException("Invalid birthday countdown");
        return days;
    }

    private String requireId(String id) {
        if (id == null || !id.matches("[1-9][0-9]*")) {
            throw new IllegalArgumentException("Invalid user ID.");
        }

        return id;
    }

    public record FriendsPage(List<Friend> items, String nextAfterId, long totalCount) {}

    public record UserSearchResult(Friend.FriendUser user, String relationshipStatus) {}
}
