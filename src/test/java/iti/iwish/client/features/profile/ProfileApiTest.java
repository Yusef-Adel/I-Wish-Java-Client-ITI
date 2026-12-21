package iti.iwish.client.features.profile;

import com.sun.net.httpserver.HttpServer;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.auth.SessionUser;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.http.ApiException;
import java.awt.image.BufferedImage;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProfileApiTest {
    private static final String PROFILE="{\"id\":\"3\",\"username\":\"sara\",\"email\":\"sara@example.test\",\"displayName\":\"Sara\",\"phone\":null,\"birthDate\":null,\"hasPhoto\":false,\"wishCount\":0,\"friendCount\":0,\"giftsChippedInCount\":0}";
    @Test void routesAndSessionRevocation() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var received=new AtomicReference<String>();var passwordCode=new java.util.concurrent.atomic.AtomicInteger(403);
        server.createContext("/api/me/profile",exchange->{
            String path=exchange.getRequestURI().getPath(),method=exchange.getRequestMethod();
            String body=new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);
            received.set(method+" "+path+" "+body+" "+exchange.getRequestHeaders().getFirst("Authorization"));
            int code=200;String response=PROFILE;
            if(path.endsWith("/password")){code=passwordCode.get();response=code==403?"{\"error\":{\"code\":\"INVALID_CURRENT_PASSWORD\",\"message\":\"Current password is wrong.\"}}":"";}
            else if(path.endsWith("/photo")){if(method.equals("GET")){code=404;response="{\"error\":{\"code\":\"NO_PROFILE_PHOTO\",\"message\":\"No photo.\"}}";}else {code=204;response="";}}
            byte[] bytes=response.getBytes(StandardCharsets.UTF_8);exchange.sendResponseHeaders(code,code==204?-1:bytes.length);
            if(code!=204)exchange.getResponseBody().write(bytes);exchange.close();
        });server.start();
        try(var http=new ApiClient()) {
            String origin="http://127.0.0.1:"+server.getAddress().getPort();var session=new ClientSession(origin);
            session.establish(origin,"a".repeat(43),Instant.now().plusSeconds(3600),new SessionUser("3","sara","sara@example.test","Sara"));
            var api=new ProfileApi(http,session);
            assertEquals(0,api.get().join().wishCount());assertTrue(received.get().contains("Bearer "+"a".repeat(43)));
            assertNull(api.save("Sara",null,null).join().birthDate());
            assertTrue(received.get().contains("\"phone\":null"));assertTrue(received.get().contains("\"birthDate\":null"));
            assertThrows(CompletionException.class,()->api.photo().join());
            api.removePhoto().join();assertTrue(received.get().startsWith("DELETE /api/me/profile/photo"));
            var image=Files.createTempFile("upload-",".png");
            try {ImageIO.write(new BufferedImage(80,80,BufferedImage.TYPE_INT_RGB),"png",image.toFile());
                api.upload(image).join();assertTrue(received.get().startsWith("PUT /api/me/profile/photo"));
                assertTrue(received.get().contains("\"contentType\":\"image/jpeg\""));
                assertFalse(received.get().contains(image.toString()));
            } finally {Files.deleteIfExists(image);}
            var bad=assertThrows(CompletionException.class,()->api.changePassword("wrong","newpassword").join());
            assertEquals("INVALID_CURRENT_PASSWORD",((ApiException)bad.getCause()).code());assertTrue(session.snapshot().isPresent());
            passwordCode.set(204);api.changePassword("old","newpassword").join();
            assertTrue(received.get().contains("\"currentPassword\":\"old\""));assertTrue(session.snapshot().isEmpty());
        }finally{server.stop(0);}
    }
    @Test void malformedProfileAndUnauthorizedClearCapturedSession() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var unauthorized=new java.util.concurrent.atomic.AtomicBoolean(false);
        server.createContext("/api/me/profile",exchange->{
            int code=unauthorized.get()?401:200;
            String body=unauthorized.get()?"{\"error\":{\"code\":\"UNAUTHENTICATED\",\"message\":\"Sign in again.\"}}":"{\"id\":3}";
            byte[] bytes=body.getBytes(StandardCharsets.UTF_8);exchange.sendResponseHeaders(code,bytes.length);
            exchange.getResponseBody().write(bytes);exchange.close();
        });server.start();
        try(var http=new ApiClient()) {
            String origin="http://127.0.0.1:"+server.getAddress().getPort();var session=new ClientSession(origin);
            session.establish(origin,"a".repeat(43),Instant.now().plusSeconds(3600),new SessionUser("3","sara","sara@example.test","Sara"));
            var api=new ProfileApi(http,session);
            var malformed=assertThrows(CompletionException.class,()->api.get().join());
            assertEquals("UNEXPECTED_RESPONSE",((ApiException)malformed.getCause()).code());
            assertTrue(session.snapshot().isPresent());
            unauthorized.set(true);
            var expired=assertThrows(CompletionException.class,()->api.get().join());
            assertEquals("UNAUTHENTICATED",((ApiException)expired.getCause()).code());
            assertTrue(session.snapshot().isEmpty());
        }finally{server.stop(0);}
    }
    @Test void normalizesPhotoAndRejectsOversizeSource() throws Exception {
        var image=Files.createTempFile("profile-photo-",".png");
        try {
            BufferedImage pixels=new BufferedImage(600,400,BufferedImage.TYPE_INT_RGB);ImageIO.write(pixels,"png",image.toFile());
            byte[] result=ProfileApi.normalizePhoto(image);assertTrue(result.length<=45000);
            BufferedImage normalized=ImageIO.read(new java.io.ByteArrayInputStream(result));
            assertEquals(256,normalized.getWidth());assertEquals(171,normalized.getHeight());
            Files.write(image,new byte[8*1024*1024+1]);
            assertThrows(IllegalArgumentException.class,()->ProfileApi.normalizePhoto(image));
        }finally{Files.deleteIfExists(image);}
    }
}
