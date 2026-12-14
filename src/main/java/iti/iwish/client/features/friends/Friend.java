package iti.iwish.client.features.friends;

public record Friend(
        String id,
        FriendUser friend
) {
    public record FriendUser(
            String id,
            String username,
            String displayName
    ) {}
}