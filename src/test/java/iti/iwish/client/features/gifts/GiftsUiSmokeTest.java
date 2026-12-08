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
    @Test void loadsRealFeatureFxmlAndAttemptsPrivateVideoPlayback()throws Exception {
        byte[] clip=getClass().getResourceAsStream("greeting.mp4").readAllBytes();
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/api/gifts/1",e->{
            String json="""
                    {"id":"1","wishItemId":"4","wishName":"A fictional gift from your friends","recipientId":"1","completedAt":"2026-12-08T12:00:00Z",
                    "contributors":[{"id":"2","username":"friend","displayName":"Demo Friend"}],"videoStatus":"READY",
                    "video":{"id":"3","url":"/api/media/3","contentType":"video/mp4","byteSize":%d,"durationSeconds":3},"canUploadVideo":false}
                    """.formatted(clip.length);
            byte[] bytes=json.getBytes(StandardCharsets.UTF_8);e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);e.close();
        });
        server.createContext("/api/media/3",e->{e.getResponseHeaders().set("Content-Type","video/mp4");e.sendResponseHeaders(200,clip.length);e.getResponseBody().write(clip);e.close();});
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
                snapshot(stage[0],"target/f09-gift-reveal.png");
                Label status=(Label)stage[0].getScene().lookup("#status");
                status.textProperty().addListener((o,a,b)->{if(b.isEmpty()||b.startsWith("This computer cannot play"))playback.countDown();});
                ((Button)stage[0].getScene().lookup("#playButton")).fire();
            });
            assertTrue(playback.await(20,TimeUnit.SECONDS),"Media must become playable or report its platform decoder limitation");
            fx(()->{
                String status=((Label)stage[0].getScene().lookup("#status")).getText();
                Files.writeString(Path.of("target/f09-playback-result.txt"),status.isEmpty()?"JavaFX MediaPlayer ready; real MP4 played.":status);
                if(status.isEmpty())assertNotNull(((MediaView)stage[0].getScene().lookup("#mediaView")).getMediaPlayer());
                snapshot(stage[0],"target/f09-video-result.png");
            });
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
