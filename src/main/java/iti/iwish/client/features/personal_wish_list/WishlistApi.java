package iti.iwish.client.features.personal_wish_list;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.http.ApiException;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

public final class WishlistApi {
    private static final Gson JSON = new Gson();
    private static final int MIN_PRIORITY = 0;
    private static final int MAX_PRIORITY = 5;
    private static final int MIN_PAGE_SIZE = 1;
    private static final int MAX_PAGE_SIZE = 100;

    private final ApiClient http;
    private final ClientSession session;

    public WishlistApi(ApiClient http, ClientSession session) {
        this.http = http;
        this.session = session;
    }


    public CompletableFuture<WishList> getList() {
        return call("GET", "/api/me/wishlist", null, 200, body -> JSON.fromJson(body, WishList.class));
    }

    public CompletableFuture<WishList> createList(String title) {
        validateTitle(title);
        return call("POST", "/api/me/wishlist", json("title", title), 201, body -> JSON.fromJson(body, WishList.class));
    }

    public CompletableFuture<WishList> updateList(String title) {
        validateTitle(title);
        return call("PUT", "/api/me/wishlist", json("title", title), 200, body -> JSON.fromJson(body, WishList.class));
    }

    public CompletableFuture<Void> deleteList() {
        return call("DELETE", "/api/me/wishlist", null, 204, body -> null);
    }

    // ---------- Wishes ----------

    public CompletableFuture<WishItemsPage> listItems(String afterId, int limit) {
        if (limit < MIN_PAGE_SIZE || limit > MAX_PAGE_SIZE) {
            throw new ApiException(400, "INVALID_LIMIT", "Limit must be between 1 and 100.");
        }
        if (afterId != null && !isPositiveId(afterId)) {
            throw new ApiException(400, "INVALID_AFTER_ID", "After ID must be a positive numeric ID.");
        }

        String path = "/api/me/wishlist/items?limit=" + limit + (afterId == null ? "" : "&afterId=" + afterId);
        return call("GET", path, null, 200, body -> JSON.fromJson(body, WishItemsPage.class));
    }

    public CompletableFuture<WishItem> addItem(String catalogItemId, String note) {
        return addItem(catalogItemId, note, MIN_PRIORITY);
    }

    public CompletableFuture<WishItem> addItem(String catalogItemId, String note, int priority) {
        validateId(catalogItemId, "catalog item ID");
        validatePriority(priority);

        JsonObject body = json("catalogItemId", catalogItemId);
        body.addProperty("note", note);
        body.addProperty("priority", priority);
        return call("POST", "/api/me/wishlist/items", body, 201, text -> JSON.fromJson(text, WishItem.class));
    }

    public CompletableFuture<WishItem> updateNote(String itemId, String note) {
        validateId(itemId, "wish item ID");
        return call("PUT", "/api/me/wishlist/items/" + itemId, json("note", note), 200,
                text -> JSON.fromJson(text, WishItem.class));
    }

    public CompletableFuture<WishItem> updatePriority(String itemId, int priority) {
        validateId(itemId, "wish item ID");
        validatePriority(priority);

        JsonObject body = new JsonObject();
        body.addProperty("priority", priority);
        return call("PUT", "/api/me/wishlist/items/" + itemId, body, 200, text -> JSON.fromJson(text, WishItem.class));
    }

    public CompletableFuture<WishItem> updateItem(String itemId, String note, int priority) {
        validateId(itemId, "wish item ID");
        validatePriority(priority);

        JsonObject body = new JsonObject();
        body.addProperty("note", note);
        body.addProperty("priority", priority);
        return call("PUT", "/api/me/wishlist/items/" + itemId, body, 200, text -> JSON.fromJson(text, WishItem.class));
    }

    public CompletableFuture<Void> removeItem(String itemId) {
        validateId(itemId, "wish item ID");
        return call("DELETE", "/api/me/wishlist/items/" + itemId, null, 204, body -> null);
    }

    //Shared request code
    private <T> CompletableFuture<T> call(String method, String path, JsonObject body, int expectedStatus,
                                          Function<String, T> parse) {
        ClientSession.Snapshot auth = session.snapshot()
                .orElseThrow(() -> new ApiException(401, "UNAUTHENTICATED", "Please sign in again."));

        return http.request(auth.serverUrl(), path, method, body == null ? null : body.toString(), auth.token(), null)
                .thenApply(response -> {
                    if (response.statusCode() == 401) session.clearIfToken(auth.serverUrl(), auth.token());
                    if (response.statusCode() != expectedStatus) throw ApiException.fromResponse(response);
                    try {
                        return parse.apply(response.body());
                    } catch (RuntimeException error) {
                        throw new ApiException(502, "UNEXPECTED_RESPONSE", "The server returned an invalid response.");
                    }
                });
    }

    private static JsonObject json(String name, String value) {
        JsonObject object = new JsonObject();
        object.addProperty(name, value);
        return object;
    }

    private static void validateTitle(String title) {
        if (title == null || title.isBlank() || title.length() > 100) {
            throw new ApiException(400, "INVALID_TITLE", "Title must contain between 1 and 100 characters.");
        }
    }

    private static void validateId(String id, String fieldName) {
        if (!isPositiveId(id)) throw new ApiException(400, "INVALID_ID", fieldName + " must be a positive numeric ID.");
    }

    private static boolean isPositiveId(String id) {
        if (id == null || !id.matches("[0-9]+")) return false;
        try {
            return Long.parseLong(id) > 0;
        } catch (NumberFormatException error) {
            return false;
        }
    }

    private static void validatePriority(int priority) {
        if (priority < MIN_PRIORITY || priority > MAX_PRIORITY) {
            throw new ApiException(400, "INVALID_PRIORITY", "Priority must be between 0 and 5.");
        }
    }
}
