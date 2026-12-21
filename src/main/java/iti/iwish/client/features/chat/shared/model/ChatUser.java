package iti.iwish.client.features.chat.shared.model;

/** Public user summary from the contract: never includes email. */
public record ChatUser(String id, String username, String displayName) {}
