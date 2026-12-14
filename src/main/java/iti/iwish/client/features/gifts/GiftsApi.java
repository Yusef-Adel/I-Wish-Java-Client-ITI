package iti.iwish.client.features.gifts;

import com.google.gson.Gson;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.http.ApiException;
import java.net.http.HttpResponse;
import java.nio.file.*;
import java.util.concurrent.*;

public class GiftsApi {
    private static final Gson JSON=new Gson();
    private final ApiClient http;
    private final ClientSession session;
    public GiftsApi(ApiClient http,ClientSession session){this.http=http;this.session=session;}
    public long revision(){return session.revision();}
    boolean isRecipient(Gift gift) {
        return session.user().map(user -> user.id().equals(gift.recipientId())).orElse(false);
    }
    public CompletableFuture<Gift> find(String gift) {
        var auth=authenticated();
        return http.request(auth.serverUrl(),"/api/gifts/"+id(gift),"GET",null,auth.token(),null)
                .thenApply(response->{check(auth,response);return gift(response.body());});
    }
    public CompletableFuture<Gift> upload(String gift,Path file) {
        var auth=authenticated();
        return http.upload(auth.serverUrl(),"/api/gifts/"+id(gift)+"/video",file,auth.token())
                .thenApply(response->{check(auth,response);return gift(response.body());});
    }
    public CompletableFuture<Path> download(Gift.Video video,Path destination) {
        var auth=authenticated();
        if(video==null||!("/api/media/"+id(video.id())).equals(video.url()))
            throw new IllegalArgumentException("Invalid media response");
        return http.download(auth.serverUrl(),video.url(),auth.token(),destination).thenApply(response->{
            if(response.statusCode()==401)session.clearIfToken(auth.serverUrl(),auth.token());
            if(session.revision()!=auth.revision()) {
                try{Files.deleteIfExists(destination);}catch(java.io.IOException ignored){}
                throw new CancellationException("Session changed");
            }
            if(response.statusCode()!=200)throw new ApiException(response.statusCode(),"MEDIA_UNAVAILABLE","Cannot download this greeting video. Refresh the gift and try again.");
            return response.body();
        });
    }
    private void check(ClientSession.Snapshot auth,HttpResponse<String> response) {
        if(response.statusCode()==401)session.clearIfToken(auth.serverUrl(),auth.token());
        if(session.revision()!=auth.revision())throw new CancellationException("Session changed");
        if(response.statusCode()<200||response.statusCode()>299)throw ApiException.fromResponse(response);
    }
    private Gift gift(String text) {
        try {
            Gift gift=JSON.fromJson(text,Gift.class);
            if(gift==null||gift.contributors()==null||!("PENDING".equals(gift.videoStatus())||"READY".equals(gift.videoStatus())))throw new IllegalArgumentException();
            id(gift.id());id(gift.wishItemId());
            return gift;
        }catch(RuntimeException invalid){throw new ApiException(502,"UNEXPECTED_RESPONSE","The gift response was invalid.");}
    }
    private static String id(String id) {
        if(id==null||!id.matches("[1-9][0-9]{0,18}"))throw new IllegalArgumentException("Invalid resource id");
        try{Long.parseLong(id);return id;}catch(NumberFormatException invalid){throw new IllegalArgumentException("Invalid resource id");}
    }
    private ClientSession.Snapshot authenticated(){return session.snapshot().orElseThrow(()->new ApiException(401,"UNAUTHENTICATED","Sign in again to view this gift."));}
}
