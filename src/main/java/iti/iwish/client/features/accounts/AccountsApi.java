package iti.iwish.client.features.accounts;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.auth.SessionUser;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.http.ApiException;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;

public final class AccountsApi {
    private final ApiClient http;
    private final ClientSession session;
    public AccountsApi(ApiClient http,ClientSession session) { this.http=http; this.session=session; }

    public CompletableFuture<SessionUser> register(String username,String email,String displayName,String password,String birthDate) {
        JsonObject body = new JsonObject(); body.addProperty("username",username);body.addProperty("email",email);
        body.addProperty("displayName",displayName);body.addProperty("password",password);body.addProperty("birthDate",birthDate);
        String origin=session.serverUrl();
        return http.request(origin,"/api/accounts","POST",body.toString(),null,null)
                .thenApply(response -> user(object(success(response,201,null,null))));
    }

    public CompletableFuture<SessionUser> login(String username,String password) {
        JsonObject body = new JsonObject();body.addProperty("username",username);body.addProperty("password",password);
        var context=session.context();String origin=context.serverUrl();long revision=context.revision();
        return http.request(origin,"/api/sessions","POST",body.toString(),null,null).thenApply(response -> {
            JsonObject result=object(success(response,201,null,null));
            try {
                SessionUser user=user(result.getAsJsonObject("user"));
                if (!session.establishIfUnchanged(revision,origin,string(result,"token"),Instant.parse(string(result,"expiresAt")),user)) {
                    throw new CancellationException("The sign-in context changed.");
                }
                return user;
            } catch (CancellationException error) { throw error; }
            catch (RuntimeException error) { throw unexpected(); }
        });
    }

    public CompletableFuture<SessionUser> me() {
        var snapshot=requireSession();String token=snapshot.token();String origin=snapshot.serverUrl();
        return http.request(origin,"/api/me","GET",null,token,null)
                .thenApply(response -> user(object(success(response,200,origin,token))));
    }

    /** Local logout happens immediately; a failed future means remote revocation was not confirmed. */
    public CompletableFuture<Void> logout() {
        var captured=session.snapshot();
        if (captured.isEmpty()) { session.clear();return CompletableFuture.completedFuture(null); }
        String origin=captured.orElseThrow().serverUrl();String token=captured.orElseThrow().token();
        session.clearIfToken(origin,token);
        return http.request(origin,"/api/session","DELETE",null,token,null).thenApply(response -> {
            success(response,204,origin,token);return null;
        });
    }

    public CompletableFuture<List<SessionUser>> search(String username) {
        if (username==null || !username.strip().matches("[A-Za-z0-9_]{3,32}")) throw new IllegalArgumentException("Enter an exact username.");
        var snapshot=requireSession();String token=snapshot.token();String origin=snapshot.serverUrl();
        return http.request(origin,"/api/users?username="+username.strip(),"GET",null,token,null).thenApply(response -> {
            var result=object(success(response,200,origin,token));
            try {
                var items=result.getAsJsonArray("items");List<SessionUser> users=new ArrayList<>();
                for (var item:items) users.add(user(item.getAsJsonObject()));
                return List.copyOf(users);
            } catch (RuntimeException error) { throw unexpected(); }
        });
    }

    private ClientSession.Snapshot requireSession() { return session.snapshot().orElseThrow(() -> new ApiException(401,"UNAUTHENTICATED","Sign in again to continue.")); }
    private HttpResponse<String> success(HttpResponse<String> response,int expected,String requestOrigin,String requestToken) {
        if (response.statusCode()!=expected) {
            if (response.statusCode()==401 && requestToken!=null) session.clearIfToken(requestOrigin,requestToken);
            throw ApiException.fromResponse(response);
        }
        return response;
    }
    private static JsonObject object(HttpResponse<String> response) {
        try { return JsonParser.parseString(response.body()).getAsJsonObject(); }
        catch (RuntimeException error) { throw unexpected(); }
    }
    private static SessionUser user(JsonObject object) {
        try {
            String id=string(object,"id");
            if (!id.matches("[1-9][0-9]{0,18}") || Long.parseLong(id)<=0) throw new IllegalArgumentException();
            return new SessionUser(id,string(object,"username"),object.has("email")?string(object,"email"):null,string(object,"displayName"));
        } catch (RuntimeException error) { throw unexpected(); }
    }
    private static String string(JsonObject object,String field) {
        var value=object.get(field);
        if (value==null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) throw new IllegalArgumentException();
        return value.getAsString();
    }
    private static ApiException unexpected() { return new ApiException(502,"UNEXPECTED_RESPONSE","The server returned an invalid account response."); }
}
