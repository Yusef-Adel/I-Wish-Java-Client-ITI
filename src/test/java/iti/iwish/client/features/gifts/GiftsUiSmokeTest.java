package iti.iwish.client.features.gifts;

import com.sun.net.httpserver.HttpServer;
import iti.iwish.client.common.auth.*;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.styles.AppTheme;
import iti.iwish.client.features.notifications.*;
import java.awt.image.BufferedImage;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.media.MediaView;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named="iwish.giftsUiTest",matches="true")
class GiftsUiSmokeTest {
    @Test void loadsCompletedGiftAndPlaysBundledGreeting()throws Exception {
        assertNotNull(GiftsController.class.getResource("greeting.mp4"));
        var mediaRequests=new java.util.concurrent.atomic.AtomicInteger();
        var failLookup=new java.util.concurrent.atomic.AtomicBoolean();
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/api/gifts/1",e->{
            if(failLookup.get()) {
                byte[] error="{\"error\":{\"code\":\"DATABASE_UNAVAILABLE\",\"message\":\"Gift details are unavailable.\"}}".getBytes(StandardCharsets.UTF_8);
                e.getResponseHeaders().set("Content-Type","application/json");
                e.sendResponseHeaders(503,error.length);
                e.getResponseBody().write(error);
                e.close();
                return;
            }
            String json="""
                    {"id":"1","wishItemId":"4","wishName":"A fictional gift from your friends","recipientId":"1","completedAt":"2026-12-08T12:00:00Z",
                    "contributors":[{"id":"2","username":"friend","displayName":"Demo Friend"}],"videoStatus":"PENDING","canUploadVideo":true}
                    """;
            byte[] bytes=json.getBytes(StandardCharsets.UTF_8);e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);e.close();
        });
        server.createContext("/api/media",e->{mediaRequests.incrementAndGet();e.sendResponseHeaders(500,-1);e.close();});
        server.createContext("/api/notifications",e->{byte[] bytes="{\"items\":[],\"nextAfterId\":null}".getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);e.close();});
        server.start();Platform.startup(()->{});Stage[] stage=new Stage[1];GiftsController[] controller=new GiftsController[1];
        CountDownLatch loaded=new CountDownLatch(1),playback=new CountDownLatch(1);
        try(var http=new ApiClient()) {
            String origin="http://127.0.0.1:"+server.getAddress().getPort();var session=new ClientSession(origin);
            session.establish(origin,"a".repeat(43),Instant.now().plusSeconds(600),new SessionUser("1","demo","demo@example.test","Demo"));
            fx(()->{
                var inboxLoader=new FXMLLoader(NotificationsController.class.getResource("notifications.fxml"));
                var inbox=new NotificationsController(new NotificationsApi(http,session),ignored->{});inboxLoader.setControllerFactory(t->inbox);inboxLoader.load();inbox.close();
                var loader=new FXMLLoader(GiftsController.class.getResource("gift-reveal.fxml"));controller[0]=new GiftsController(new GiftsApi(http,session),"1",()->{});loader.setControllerFactory(t->controller[0]);
                Scene scene=new Scene(loader.load(),1000,760);AppTheme.apply(scene);stage[0]=new Stage();stage[0].setScene(scene);stage[0].show();
                ((Label)scene.lookup("#wishName")).textProperty().addListener((o,a,b)->{if(b.startsWith("A fictional"))loaded.countDown();});
            });
            assertTrue(loaded.await(15,TimeUnit.SECONDS));
            fx(()->{
                assertNull(stage[0].getScene().lookup("#uploadButton"));
                snapshot(stage[0],"target/f09-gift-reveal.png");
                Label status=(Label)stage[0].getScene().lookup("#status");
                status.textProperty().addListener((o,a,b)->{if(b.isEmpty()||b.startsWith("This computer cannot play"))playback.countDown();});
                ((Button)stage[0].getScene().lookup("#playButton")).fire();
            });
            assertTrue(playback.await(20,TimeUnit.SECONDS),"Media must become playable or report its platform decoder limitation");
            var advanced=new CountDownLatch(1);
            var playing=new java.util.concurrent.atomic.AtomicBoolean();
            fx(()->{
                var view=(MediaView)stage[0].getScene().lookup("#mediaView");
                var player=view.getMediaPlayer();
                if(player==null)return;
                playing.set(true);
                if(player.getCurrentTime().toMillis()>=350)advanced.countDown();
                player.currentTimeProperty().addListener((o,a,b)->{if(b.toMillis()>=350)advanced.countDown();});
            });
            if(playing.get())assertTrue(advanced.await(10,TimeUnit.SECONDS),"The bundled clip must advance past its first frames");
            fx(()->{
                Scene scene=stage[0].getScene();
                String status=((Label)scene.lookup("#status")).getText();
                if(playing.get()) {
                    var view=(MediaView)scene.lookup("#mediaView");
                    var parameters=new javafx.scene.SnapshotParameters();
                    parameters.setFill(javafx.scene.paint.Color.TRANSPARENT);
                    var frame=view.snapshot(parameters,null);
                    assertTrue(frame.getWidth()>1&&frame.getHeight()>1);
                    var center=frame.getPixelReader().getColor((int)frame.getWidth()/2,(int)frame.getHeight()/2);
                    assertTrue(center.getOpacity()>0.9,"The MediaView must render a decoded frame");
                    status="Bundled MP4 advanced and rendered a video frame.";
                } else {
                    assertTrue(status.startsWith("This computer cannot play"));
                }
                Files.writeString(Path.of("target/f09-playback-result.txt"),status);
                snapshot(stage[0],"target/f09-video-result.png");
            });
            var failed=new CountDownLatch(1);
            failLookup.set(true);
            fx(()->{
                Scene scene=stage[0].getScene();
                var status=(Label)scene.lookup("#status");
                status.textProperty().addListener((o,a,b)->{if(b.equals("Gift details are unavailable."))failed.countDown();});
                ((Button)scene.lookup("#refreshButton")).fire();
                assertFalse(scene.lookup("#giftDetails").isVisible());
                assertFalse(scene.lookup("#videoPane").isVisible());
            });
            assertTrue(failed.await(15,TimeUnit.SECONDS));
            fx(()->{
                Scene scene=stage[0].getScene();
                assertFalse(scene.lookup("#giftDetails").isVisible());
                assertFalse(scene.lookup("#videoPane").isVisible());
                assertFalse(((Button)scene.lookup("#refreshButton")).isDisabled());
            });
            assertEquals(0,mediaRequests.get());
        }finally{fx(()->{if(controller[0]!=null)controller[0].close();if(stage[0]!=null)stage[0].close();});Platform.exit();server.stop(0);}
    }
    private static void snapshot(Stage stage,String filename)throws Exception {
        var image=stage.getScene().snapshot(null);var pixels=image.getPixelReader();var out=new BufferedImage((int)image.getWidth(),(int)image.getHeight(),BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<out.getHeight();y++)for(int x=0;x<out.getWidth();x++)out.setRGB(x,y,pixels.getArgb(x,y));
        ImageIO.write(out,"png",Path.of(filename).toFile());
    }
    private static void fx(Action action)throws Exception{var done=new CompletableFuture<Void>();Platform.runLater(()->{try{action.run();done.complete(null);}catch(Throwable e){done.completeExceptionally(e);}});done.get(15,TimeUnit.SECONDS);}
    private interface Action{void run()throws Exception;}
}
