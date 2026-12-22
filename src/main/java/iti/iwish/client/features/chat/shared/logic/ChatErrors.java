package iti.iwish.client.features.chat.shared.logic;

import iti.iwish.client.common.http.ApiException;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletionException;

/** User-facing chat error texts and the checks the chat screens need. */
public final class ChatErrors {
    public static final String OFFLINE = "Can't reach the server. Check your connection and try again.";
    public static final String OFFLINE_POLLING = "Can't reach the server. New messages will show up when you're back online.";

    private ChatErrors() {}

    /** Shown on a chat whose friendship ended; the server doesn't say who removed whom. */
    public static String friendshipEnded(String friendName) {
        return "You and " + friendName + " are no longer friends. You can still read your old messages here,"
                + " but you can't send new ones.";
    }

    public static String message(Throwable error) {
        Throwable cause = unwrap(error);
        if (cause instanceof ApiException api) {
            return switch (api.status()) {
                case 401 -> "Your session has ended. Sign in again to keep chatting.";
                case 403, 404 -> "This conversation isn't available. You may no longer be friends.";
                default -> api.getMessage();
            };
        }
        if (cause instanceof IllegalArgumentException invalid) return invalid.getMessage();
        return OFFLINE;
    }

    /** A response from a sign-out or replaced session: the application is already showing login. */
    public static boolean sessionChanged(Throwable error) {
        return error != null && unwrap(error) instanceof CancellationException;
    }

    /** 401, 403 or 404: the user cannot use this conversation any more. */
    public static boolean isAccessLost(Throwable error) {
        int status = status(error);
        return status == 401 || status == 403 || status == 404;
    }

    /** The server answered and refused this exact message (400, 403, 404, 409): retrying cannot help. */
    public static boolean isRejected(Throwable error) {
        int status = status(error);
        return status == 400 || status == 403 || status == 404 || status == 409;
    }

    /** 403 or 404: the server still answers, but this chat is closed to the user, e.g. after an unfriend. */
    public static boolean isChatClosed(Throwable error) {
        int status = status(error);
        return status == 403 || status == 404;
    }

    public static boolean isSignedOut(Throwable error) {
        return status(error) == 401 || sessionChanged(error);
    }

    /** HTTP status of an ApiException, or 0 for a network problem or timeout. */
    public static int status(Throwable error) {
        return unwrap(error) instanceof ApiException api ? api.status() : 0;
    }

    public static Throwable unwrap(Throwable error) {
        while (error instanceof CompletionException && error.getCause() != null) error = error.getCause();
        return error;
    }
}
