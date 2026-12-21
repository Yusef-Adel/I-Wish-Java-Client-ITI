package iti.iwish.client.features.contributions;

import com.google.gson.Gson;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.http.ApiException;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;

public class ContributionsApi {
    private static final Gson JSON = new Gson();
    private final ApiClient http;
    private final ClientSession session;

    public ContributionsApi(ApiClient http, ClientSession session) {
        this.http = http;
        this.session = session;
    }

    public long revision() {
        return session.revision();
    }

    public CompletableFuture<Contribution.FriendWishList> getFriendWishlist(String friendUserId) {
        var auth = authenticated();
        String path = "/api/friends/" + validId(friendUserId) + "/wishlist";
        return http.request(auth.serverUrl(), path, "GET", null, auth.token(), null).thenApply(response -> {
            check(auth, response);
            try {
                Contribution.FriendWishList list = JSON.fromJson(response.body(), Contribution.FriendWishList.class);
                if (list == null || list.id() == null || list.title() == null) {
                    throw new IllegalArgumentException();
                }
                validId(list.id());
                return list;
            } catch (RuntimeException bad) {
                throw new ApiException(502, "UNEXPECTED_RESPONSE", "The friend wishlist response was invalid.");
            }
        });
    }

    public CompletableFuture<Contribution.FriendWishItemsPage> listFriendWishItems(String friendUserId, String afterId) {
        var auth = authenticated();
        String path = "/api/friends/" + validId(friendUserId) + "/wishlist/items?limit=50"
                + (afterId == null ? "" : "&afterId=" + validId(afterId));
        return http.request(auth.serverUrl(), path, "GET", null, auth.token(), null).thenApply(response -> {
            check(auth, response);
            try {
                Contribution.FriendWishItemsPage page = JSON.fromJson(
                        response.body(), Contribution.FriendWishItemsPage.class);
                if (page == null || page.items() == null) {
                    throw new IllegalArgumentException();
                }
                for (Contribution.FriendWishItem item : page.items()) {
                    validId(item.id());
                    if (item.catalogItem() == null || item.catalogItem().name() == null) {
                        throw new IllegalArgumentException();
                    }
                }
                if (page.nextAfterId() != null) validId(page.nextAfterId());
                return page;
            } catch (RuntimeException bad) {
                throw new ApiException(502, "UNEXPECTED_RESPONSE", "The friend wish items response was invalid.");
            }
        });
    }

    public CompletableFuture<Contribution.Receipt> contribute(
            List<Contribution.AllocationRequest> allocations,
            String idempotencyKey
    ) {
        var auth = authenticated();
        if (allocations == null || allocations.isEmpty() || allocations.size() > 20) {
            throw new IllegalArgumentException("Provide between 1 and 20 allocations.");
        }
        if (idempotencyKey == null || !idempotencyKey.matches("[A-Za-z0-9_-]{1,64}")) {
            throw new IllegalArgumentException("Invalid idempotency key.");
        }
        for (Contribution.AllocationRequest allocation : allocations) {
            validId(allocation.wishItemId());
            if (allocation.amount() == null || !allocation.amount().matches("[0-9]{1,10}\\.[0-9]{2}")) {
                throw new IllegalArgumentException("Amount must use two decimal places.");
            }
        }
        String body = JSON.toJson(Map.of("allocations", allocations));
        return http.request(auth.serverUrl(), "/api/contributions", "POST", body, auth.token(), idempotencyKey)
                .thenApply(response -> {
                    check(auth, response);
                    try {
                        Contribution.Receipt receipt = JSON.fromJson(response.body(), Contribution.Receipt.class);
                        if (receipt == null || receipt.id() == null || receipt.allocations() == null
                                || receipt.completedWishItemIds() == null) {
                            throw new IllegalArgumentException();
                        }
                        validId(receipt.id());
                        return receipt;
                    } catch (RuntimeException bad) {
                        throw new ApiException(502, "UNEXPECTED_RESPONSE", "The contribution receipt was invalid.");
                    }
                });
    }

    public CompletableFuture<Contribution.Receipt> getContribution(String contributionId) {
        var auth = authenticated();
        String path = "/api/contributions/" + validId(contributionId);
        return http.request(auth.serverUrl(), path, "GET", null, auth.token(), null).thenApply(response -> {
            check(auth, response);
            try {
                Contribution.Receipt receipt = JSON.fromJson(response.body(), Contribution.Receipt.class);
                if (receipt == null || receipt.id() == null || receipt.allocations() == null) {
                    throw new IllegalArgumentException();
                }
                return receipt;
            } catch (RuntimeException bad) {
                throw new ApiException(502, "UNEXPECTED_RESPONSE", "The contribution receipt was invalid.");
            }
        });
    }

    private ClientSession.Snapshot authenticated() {
        return session.snapshot().orElseThrow(
                () -> new ApiException(401, "UNAUTHENTICATED", "Sign in again to contribute to wishes."));
    }

    private void check(ClientSession.Snapshot auth, HttpResponse<String> response) {
        if (response.statusCode() == 401) session.clearIfToken(auth.serverUrl(), auth.token());
        if (session.revision() != auth.revision()) throw new CancellationException("Session changed");
        if (response.statusCode() < 200 || response.statusCode() > 299) throw ApiException.fromResponse(response);
    }

    public static String validId(String id) {
        if (id == null || !id.matches("[1-9][0-9]{0,18}")) throw new IllegalArgumentException("Invalid resource id");
        try {
            Long.parseLong(id);
            return id;
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException("Invalid resource id");
        }
    }
}
