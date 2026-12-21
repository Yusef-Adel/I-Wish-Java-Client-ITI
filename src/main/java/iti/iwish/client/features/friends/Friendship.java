package iti.iwish.client.features.friends;

public record Friendship(
        String id,
        Friend.FriendUser requester,
        Friend.FriendUser recipient,
        String status
) {}