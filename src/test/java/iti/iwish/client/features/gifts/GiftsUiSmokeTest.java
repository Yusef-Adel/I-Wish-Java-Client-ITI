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
                Scene scene=new Scene(loader.load(),1000,760);AppTheme.apply(scene);stage[0]=new Stage(javafx.stage.StageStyle.UNDECORATED);stage[0].setScene(scene);stage[0].show();
                ((Label)scene.lookup("#wishName")).textProperty().addListener((o,a,b)->{if(b.startsWith("A fictional"))loaded.countDown();});
            });
            assertTrue(loaded.await(15,TimeUnit.SECONDS));
            fx(()->{
                Scene scene=stage[0].getScene();
                assertTrue(scene.lookup("#celebrationPane").isVisible());
                assertTrue(scene.lookup("#skipAnimationButton").isVisible());
                assertTrue(scene.lookup("#giftDetails").isVisible());
                assertTrue(scene.lookup("#videoPane").isVisible());
                resizeScene(stage[0],1280,800);
            });
            Thread.sleep(700);
            fx(()->{
                assertRevealFits(stage[0],1280,800);
                assertBurstVisible(stage[0]);
                snapshot(stage[0],"target/f09-reveal-1280x800.png");
                resizeScene(stage[0],900,640);
            });
            Thread.sleep(150);
            fx(()->{
                Scene scene=stage[0].getScene();
                assertRevealFits(stage[0],900,640);
                assertBurstVisible(stage[0]);
                snapshot(stage[0],"target/f09-reveal-900x640.png");
                ((Button)scene.lookup("#skipAnimationButton")).fire();
                assertFalse(scene.lookup("#skipAnimationButton").isVisible());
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
            failLookup.set(false);
            var refreshed=new CountDownLatch(1);
            fx(()->{
                Scene scene=stage[0].getScene();
                scene.lookup("#giftDetails").visibleProperty().addListener((o,a,b)->{if(b)refreshed.countDown();});
                ((Button)scene.lookup("#refreshButton")).fire();
            });
            assertTrue(refreshed.await(15,TimeUnit.SECONDS));
            fx(()->assertFalse(stage[0].getScene().lookup("#skipAnimationButton").isVisible(),"Refresh must not replay celebration"));
            var reopened=new CountDownLatch(1);
            fx(()->{
                controller[0].close();
                var loader=new FXMLLoader(GiftsController.class.getResource("gift-reveal.fxml"));
                controller[0]=new GiftsController(new GiftsApi(http,session),"1",()->{});
                loader.setControllerFactory(t->controller[0]);
                javafx.scene.Parent root=loader.load();
                ((javafx.scene.Node)loader.getNamespace().get("giftDetails")).visibleProperty().addListener((o,a,b)->{if(b)reopened.countDown();});
                Scene scene=new Scene(root,900,640);AppTheme.apply(scene);stage[0].setScene(scene);
            });
            assertTrue(reopened.await(15,TimeUnit.SECONDS));
            fx(()->{
                assertTrue(stage[0].getScene().lookup("#skipAnimationButton").isVisible(),"A new recipient view celebrates again");
                controller[0].close();
                assertFalse(stage[0].getScene().lookup("#skipAnimationButton").isVisible());
            });
            var contributorLoaded=new CountDownLatch(1);
            fx(()->{
                session.establish(origin,"b".repeat(43),Instant.now().plusSeconds(600),new SessionUser("2","friend","friend@example.test","Friend"));
                var loader=new FXMLLoader(GiftsController.class.getResource("gift-reveal.fxml"));
                controller[0]=new GiftsController(new GiftsApi(http,session),"1",()->{});
                loader.setControllerFactory(t->controller[0]);
                javafx.scene.Parent root=loader.load();
                ((javafx.scene.Node)loader.getNamespace().get("giftDetails")).visibleProperty().addListener((o,a,b)->{if(b)contributorLoaded.countDown();});
                Scene scene=new Scene(root,900,640);AppTheme.apply(scene);stage[0].setScene(scene);
            });
            assertTrue(contributorLoaded.await(15,TimeUnit.SECONDS));
            fx(()->{
                Scene scene=stage[0].getScene();
                assertTrue(scene.lookup("#giftDetails").isVisible());
                assertFalse(scene.lookup("#celebrationPane").isVisible());
                assertFalse(scene.lookup("#videoPane").isVisible());
                assertFalse(scene.lookup("#skipAnimationButton").isVisible());
                assertEquals("Gift completed",((Label)scene.lookup("#revealTitle")).getText());
            });
            System.setProperty("iwish.reduceMotion","true");
            var reducedMotionLoaded=new CountDownLatch(1);
            fx(()->{
                controller[0].close();
                session.establish(origin,"a".repeat(43),Instant.now().plusSeconds(600),new SessionUser("1","demo","demo@example.test","Demo"));
                var loader=new FXMLLoader(GiftsController.class.getResource("gift-reveal.fxml"));
                controller[0]=new GiftsController(new GiftsApi(http,session),"1",()->{});
                loader.setControllerFactory(t->controller[0]);
                javafx.scene.Parent root=loader.load();
                ((javafx.scene.Node)loader.getNamespace().get("giftDetails")).visibleProperty().addListener((o,a,b)->{if(b)reducedMotionLoaded.countDown();});
                Scene scene=new Scene(root,900,640);AppTheme.apply(scene);stage[0].setScene(scene);
            });
            assertTrue(reducedMotionLoaded.await(15,TimeUnit.SECONDS));
            fx(()->{
                Scene scene=stage[0].getScene();
                assertTrue(scene.lookup("#celebrationPane").isVisible());
                assertFalse(scene.lookup("#skipAnimationButton").isVisible());
                assertTrue(scene.lookup("#videoPane").isVisible());
            });
            assertEquals(0,mediaRequests.get());
        }finally{System.clearProperty("iwish.reduceMotion");fx(()->{if(controller[0]!=null)controller[0].close();if(stage[0]!=null)stage[0].close();});Platform.exit();server.stop(0);}
    }
    private static void snapshot(Stage stage,String filename)throws Exception {
        var image=stage.getScene().snapshot(null);var pixels=image.getPixelReader();var out=new BufferedImage((int)image.getWidth(),(int)image.getHeight(),BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<out.getHeight();y++)for(int x=0;x<out.getWidth();x++)out.setRGB(x,y,pixels.getArgb(x,y));
        ImageIO.write(out,"png",Path.of(filename).toFile());
    }
    private static void resizeScene(Stage stage,double width,double height) {
        stage.setWidth(stage.getWidth()+width-stage.getScene().getWidth());
        stage.setHeight(stage.getHeight()+height-stage.getScene().getHeight());
    }
    private static void assertRevealFits(Stage stage,double expectedWidth,double expectedHeight) {
        Scene scene=stage.getScene();
        scene.getRoot().applyCss();scene.getRoot().layout();
        var viewport=scene.lookup(".viewport");
        var stagePane=scene.lookup("#celebrationStage");
        var canvas=(javafx.scene.canvas.Canvas)scene.lookup("#celebrationCanvas");
        var viewportBounds=viewport.localToScene(viewport.getBoundsInLocal());
        var paneBounds=stagePane.localToScene(stagePane.getBoundsInLocal());
        var canvasBounds=canvas.localToScene(canvas.getBoundsInLocal());
        assertEquals(expectedWidth,scene.getWidth(),1.0,"The requested scene width must settle before capture");
        assertEquals(expectedHeight,scene.getHeight(),1.0,"The requested scene height must settle before capture");
        assertTrue(canvasBounds.getMinX()>=viewportBounds.getMinX()-1,"Celebration canvas must start inside viewport");
        assertTrue(canvasBounds.getMaxX()<=viewportBounds.getMaxX()+1,"Celebration canvas must fit viewport width");
        assertEquals((viewportBounds.getMinX()+viewportBounds.getMaxX())/2,
                (paneBounds.getMinX()+paneBounds.getMaxX())/2,2,"Artwork center must match viewport center");
        var video=(MediaView)scene.lookup("#mediaView");
        assertTrue(video.getFitWidth()<=Math.min(560,viewportBounds.getWidth()-48)+1,"Greeting video must fit the available content width");
    }
    private static void assertBurstVisible(Stage stage) {
        var canvas=(javafx.scene.canvas.Canvas)stage.getScene().lookup("#celebrationCanvas");
        var image=canvas.snapshot(null,null);int colored=0;
        for(int y=0;y<(int)image.getHeight();y+=3)for(int x=0;x<(int)image.getWidth();x+=3)
            if(image.getPixelReader().getColor(x,y).getOpacity()>0.1)colored++;
        assertTrue(colored>0,"The captured celebration must show particles after they spread");
    }
    private static void fx(Action action)throws Exception{var done=new CompletableFuture<Void>();Platform.runLater(()->{try{action.run();done.complete(null);}catch(Throwable e){done.completeExceptionally(e);}});done.get(15,TimeUnit.SECONDS);}
    private interface Action{void run()throws Exception;}
}
