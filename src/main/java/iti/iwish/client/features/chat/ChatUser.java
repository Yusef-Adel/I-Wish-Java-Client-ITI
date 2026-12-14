package iti.iwish.client.features.chat;

/** Public user summary from the contract: never includes email. */
public record ChatUser(String id, String username, String displayName) {}
