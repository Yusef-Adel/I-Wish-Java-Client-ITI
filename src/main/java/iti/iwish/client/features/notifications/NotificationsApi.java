package iti.iwish.client.features.notifications;

import com.google.gson.Gson;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.http.ApiException;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;

public class NotificationsApi {
    private static final Gson JSON=new Gson();
    private final ApiClient http;
    private final ClientSession session;
    public NotificationsApi(ApiClient http,ClientSession session){this.http=http;this.session=session;}
    public record Page(List<Notification> items,String nextAfterId) {}
    public long revision(){return session.revision();}
    public CompletableFuture<Page> list(String afterId) {
        var auth=authenticated();
        String path="/api/notifications?limit=50"+(afterId==null?"":"&afterId="+id(afterId));
        return http.request(auth.serverUrl(),path,"GET",null,auth.token(),null).thenApply(response->{
            check(auth,response);
            try {
                Page page=JSON.fromJson(response.body(),Page.class);
                if(page==null||page.items()==null)throw new IllegalArgumentException();
                for(Notification item:page.items()){id(item.id());id(item.giftId());}
                if(page.nextAfterId()!=null)id(page.nextAfterId());
                return page;
            }catch(RuntimeException bad){throw new ApiException(502,"UNEXPECTED_RESPONSE","The notification response was invalid.");}
        });
    }
    public CompletableFuture<Void> markRead(String id) {
        var auth=authenticated();
        return http.request(auth.serverUrl(),"/api/notifications/"+id(id)+"/read","PUT","{}",auth.token(),null)
                .thenApply(response->{check(auth,response);return null;});
    }
    private ClientSession.Snapshot authenticated(){return session.snapshot().orElseThrow(()->new ApiException(401,"UNAUTHENTICATED","Sign in again to view notifications."));}
    private void check(ClientSession.Snapshot auth,HttpResponse<String> response) {
        if(response.statusCode()==401)session.clearIfToken(auth.serverUrl(),auth.token());
        if(session.revision()!=auth.revision())throw new CancellationException("Session changed");
        if(response.statusCode()<200||response.statusCode()>299)throw ApiException.fromResponse(response);
    }
    public static String id(String id) {
        if(id==null||!id.matches("[1-9][0-9]{0,18}"))throw new IllegalArgumentException("Invalid resource id");
        try{Long.parseLong(id);return id;}catch(NumberFormatException invalid){throw new IllegalArgumentException("Invalid resource id");}
    }
}
