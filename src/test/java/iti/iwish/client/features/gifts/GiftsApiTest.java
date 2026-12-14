package iti.iwish.client.features.gifts;

import com.sun.net.httpserver.HttpServer;
import iti.iwish.client.common.auth.*;
import iti.iwish.client.common.http.*;
import iti.iwish.client.features.notifications.NotificationsApi;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GiftsApiTest {
    @Test void sendsSessionReadsInboxAndRevealAndDoesNotLeakToForeignOrigins()throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var auth=new AtomicReference<String>();
        server.createContext("/api/",e->{
            auth.set(e.getRequestHeaders().getFirst("Authorization"));
            String body=e.getRequestURI().getPath().equals("/api/notifications")?"{\"items\":[{\"id\":\"2\",\"giftId\":\"1\"}],\"nextAfterId\":null}":
                    "{\"id\":\"1\",\"wishItemId\":\"4\",\"wishName\":\"A wish\",\"contributors\":[],\"videoStatus\":\"PENDING\",\"canUploadVideo\":true}";
            byte[] bytes=body.getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);e.close();
        });server.start();
        try(var http=new ApiClient()) {
            String origin="http://127.0.0.1:"+server.getAddress().getPort();var session=new ClientSession(origin);
            assertThrows(ApiException.class,()->new GiftsApi(http,session).find("1"));
            session.establish(origin,"a".repeat(43),Instant.now().plusSeconds(600),new SessionUser("1","demo","demo@example.test","Demo"));
            assertEquals(1,new NotificationsApi(http,session).list(null).get(5,TimeUnit.SECONDS).items().size());
            assertEquals("Bearer "+"a".repeat(43),auth.get());
            var api=new GiftsApi(http,session);assertEquals("PENDING",api.find("1").get(5,TimeUnit.SECONDS).videoStatus());
            assertThrows(IllegalArgumentException.class,()->new NotificationsApi(http,session).list("../4"));
            session.setServerUrl("http://localhost:"+server.getAddress().getPort());
            assertThrows(ApiException.class,()->api.find("1"));
        }finally{server.stop(0);}
    }
}
