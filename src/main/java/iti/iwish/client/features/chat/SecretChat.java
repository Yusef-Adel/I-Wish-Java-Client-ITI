package iti.iwish.client.features.chat;

import java.util.List;

public record SecretChat(String id, String itemName, ChatUser owner, List<ChatUser> friends) {}
