package iti.iwish.client.common.auth;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/** Memory-only, origin-scoped session shared by feature APIs and the application's navigation owner. */
public final class ClientSession {
    private String serverUrl;
    private String token;
    private Instant expiresAt;
    private SessionUser user;
    private long revision;
    private volatile Runnable onInvalidated = () -> {};

    public ClientSession(String serverUrl) { this.serverUrl = normalizeOrigin(serverUrl); }
    public record Context(String serverUrl, long revision) {}
    public record Snapshot(String serverUrl, String token, Instant expiresAt, SessionUser user, long revision) {
        @Override public String toString() { return "ClientSession.Snapshot[redacted]"; }
    }

    /** Callback runs on the calling thread, outside the session lock; UI owners dispatch to JavaFX. */
    public void setOnInvalidated(Runnable listener) { onInvalidated = Objects.requireNonNull(listener); }

    public Context context() {
        boolean expired;
        Context result;
        synchronized (this) {
            expired = expireLocked();
            result = new Context(serverUrl, revision);
        }
        if (expired) onInvalidated.run();
        return result;
    }

    public Optional<Snapshot> snapshot() {
        boolean expired;
        Optional<Snapshot> result;
        synchronized (this) {
            expired = expireLocked();
            result = token == null ? Optional.empty()
                    : Optional.of(new Snapshot(serverUrl, token, expiresAt, user, revision));
        }
        if (expired) onInvalidated.run();
        return result;
    }

    public synchronized String serverUrl() { return serverUrl; }
    public long revision() { return context().revision(); }
    public Optional<String> token() { return snapshot().map(Snapshot::token); }
    public Optional<SessionUser> user() { return snapshot().map(Snapshot::user); }

    public synchronized boolean updateUserIfCurrent(long expectedRevision, SessionUser updated) {
        if (token == null || revision != expectedRevision || user == null
                || updated == null || !user.id().equals(updated.id())) return false;
        user = updated;
        return true;
    }

    public void setServerUrl(String value) {
        String normalized = normalizeOrigin(value);
        boolean invalidated = false;
        synchronized (this) {
            if (!normalized.equals(serverUrl)) {
                invalidated = token != null;
                clearLocked();
                serverUrl = normalized;
            }
        }
        if (invalidated) onInvalidated.run();
    }

    public synchronized void establish(String origin, String newToken, Instant expiry, SessionUser signedInUser) {
        establishLocked(origin, newToken, expiry, signedInUser);
    }

    public boolean establishIfUnchanged(long expectedRevision, String origin, String newToken, Instant expiry,
            SessionUser signedInUser) {
        boolean expired;
        boolean established;
        synchronized (this) {
            expired = expireLocked();
            established = revision == expectedRevision && normalizeOrigin(origin).equals(serverUrl);
            if (established) establishLocked(origin, newToken, expiry, signedInUser);
        }
        if (expired) onInvalidated.run();
        return established;
    }

    public void clear() {
        boolean invalidated;
        synchronized (this) { invalidated = token != null; clearLocked(); }
        if (invalidated) onInvalidated.run();
    }

    public boolean clearIfToken(String expectedToken) { return clearIfToken(null, expectedToken); }

    public boolean clearIfToken(String expectedOrigin, String expectedToken) {
        synchronized (this) {
            if ((expectedOrigin != null && !normalizeOrigin(expectedOrigin).equals(serverUrl))
                    || expectedToken == null || !expectedToken.equals(token)) return false;
            clearLocked();
        }
        onInvalidated.run();
        return true;
    }

    private void establishLocked(String origin, String newToken, Instant expiry, SessionUser signedInUser) {
        if (!normalizeOrigin(origin).equals(serverUrl)) throw new IllegalStateException("The server address changed during sign-in.");
        if (newToken == null || !newToken.matches("[A-Za-z0-9_-]{43}") || expiry == null || !expiry.isAfter(Instant.now())) {
            throw new IllegalArgumentException("Invalid or expired session response.");
        }
        user = Objects.requireNonNull(signedInUser);
        token = newToken;
        expiresAt = expiry;
        revision++;
    }

    private boolean expireLocked() {
        if (token == null || expiresAt.isAfter(Instant.now())) return false;
        clearLocked();
        return true;
    }

    private void clearLocked() { token = null; expiresAt = null; user = null; revision++; }

    private static String normalizeOrigin(String value) {
        try {
            URI uri = URI.create(Objects.requireNonNull(value).strip());
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(java.util.Locale.ROOT);
            if (!(scheme.equals("http") || scheme.equals("https")) || uri.getHost() == null
                    || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                    || !(uri.getPath().isEmpty() || uri.getPath().equals("/"))
                    || uri.getPort() == 0 || uri.getPort() > 65535) throw new IllegalArgumentException();
            int port = uri.getPort();
            if ((scheme.equals("http") && port == 80) || (scheme.equals("https") && port == 443)) port = -1;
            return new URI(scheme, null, uri.getHost().toLowerCase(java.util.Locale.ROOT), port, null, null, null).toString();
        } catch (IllegalArgumentException | NullPointerException | URISyntaxException error) {
            throw new IllegalArgumentException("Enter a server address such as http://localhost:9000");
        }
    }
}
