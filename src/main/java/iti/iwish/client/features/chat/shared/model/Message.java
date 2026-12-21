package iti.iwish.client.features.chat.shared.model;

import java.time.Instant;

/** Saved message. Plain text only: render it in a Label, never as HTML. */
public record Message(String id, String conversationId, ChatUser sender, String body, Instant createdAt) {}
