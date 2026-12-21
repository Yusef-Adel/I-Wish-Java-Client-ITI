package iti.iwish.client.features.chat.secret.model;

import iti.iwish.client.features.chat.shared.model.ChatUser;
import java.util.List;

public record SecretChat(String id, String itemName, ChatUser owner, List<ChatUser> friends) {}
