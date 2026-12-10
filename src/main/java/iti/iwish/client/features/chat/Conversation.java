package iti.iwish.client.features.chat;

/** A DIRECT conversation between the signed-in user and one friend. */
public record Conversation(String id, ChatUser friend) {}
