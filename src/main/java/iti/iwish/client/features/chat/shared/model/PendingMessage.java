package iti.iwish.client.features.chat.shared.model;

/**
 * A message written by the user that the server has not confirmed yet. Saved in the outbox file, so it
 * holds no token. The same clientMessageId is sent on every retry, so the server never saves it twice.
 * createdAt is an ISO-8601 instant text.
 */
public record PendingMessage(String conversationId, String clientMessageId, String body, String createdAt) {}
