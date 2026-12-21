package iti.iwish.client.features.personal_wish_list;

public record WishItem(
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
) {
    public record CatalogRef(String id, String name, String imageUrl) {
    }
}
