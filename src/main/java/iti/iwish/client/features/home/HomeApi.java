package iti.iwish.client.features.home;

import com.google.gson.Gson;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.http.ApiException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CancellationException;

public final class HomeApi {
    private final ApiClient http;
    private final ClientSession session;
    private final Gson gson = new Gson();

    public HomeApi(ApiClient http, ClientSession session) {
        this.http = Objects.requireNonNull(http);
        this.session = Objects.requireNonNull(session);
    }

    public CompletableFuture<Home> get(String rawQuery) {
        String query = Objects.requireNonNullElse(rawQuery, "").strip();
        if (query.codePointCount(0, query.length()) > 80) throw new IllegalArgumentException("Search must be 80 characters or fewer.");
        var snapshot = session.snapshot().orElseThrow(() ->
                new ApiException(401, "UNAUTHENTICATED", "Sign in again to continue."));
        String path = "/api/me/home" + (query.isBlank() ? "" : "?q=" + URLEncoder.encode(query, StandardCharsets.UTF_8));
        return http.request(snapshot.serverUrl(), path, "GET", null, snapshot.token(), null).thenApply(response -> {
            if (response.statusCode() == 401) session.clearIfToken(snapshot.serverUrl(), snapshot.token());
            if (response.statusCode() != 200) throw ApiException.fromResponse(response);
            if (session.revision() != snapshot.revision()) throw new CancellationException("Session changed.");
            Home home = gson.fromJson(response.body(), Home.class);
            if (home == null) throw new ApiException(200, "UNEXPECTED_RESPONSE", "The dashboard response was empty.");
            return home;
        });
    }
}
