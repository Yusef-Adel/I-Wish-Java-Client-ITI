package iti.iwish.client.features.personal_wish_list;

import java.util.List;

public record WishItemsPage(
        List<WishItem> items, 
        String nextAfterId) {
}
