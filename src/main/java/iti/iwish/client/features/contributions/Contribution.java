package iti.iwish.client.features.contributions;

import java.util.List;

public final class Contribution {
    private Contribution() {}

    public record AllocationRequest(String wishItemId, String amount) {}

    public record Allocation(String contributionId, String wishItemId, String amount) {}

    public record Receipt(String id, List<Allocation> allocations, List<String> completedWishItemIds) {}

    public record FriendWishList(String id, String ownerId, String title) {}

    public record CatalogRef(String id, String name, String imageUrl) {}

    public record FriendWishItem(
            String id,
            String wishlistId,
            CatalogRef catalogItem,
            String note,
            int priority,
            String targetAmount,
            String fundedAmount,
            String remainingAmount,
            String currency,
            String status
    ) {}

    public record FriendWishItemsPage(List<FriendWishItem> items, String nextAfterId) {}
}
