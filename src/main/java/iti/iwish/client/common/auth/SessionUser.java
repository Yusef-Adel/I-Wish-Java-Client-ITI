package iti.iwish.client.common.auth;

/** Email is present only for the signed-in account; public user summaries omit it. */
public record SessionUser(String id, String username, String email, String displayName) {}
