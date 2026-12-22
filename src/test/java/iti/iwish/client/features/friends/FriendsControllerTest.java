package iti.iwish.client.features.friends;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FriendsControllerTest {
    @Test void rendersBirthdayCountdownsWithoutChangingFriendCardBehavior() {
        assertNull(FriendsController.birthdayText(null));
        assertEquals("Birthday today", FriendsController.birthdayText(0));
        assertEquals("Birthday in 1 day", FriendsController.birthdayText(1));
        assertEquals("Birthday in 14 days", FriendsController.birthdayText(14));
        assertEquals("Birthday in 366 days", FriendsController.birthdayText(366));
    }
}
