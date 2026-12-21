package iti.iwish.client.features.profile;

import com.sun.net.httpserver.HttpServer;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.auth.SessionUser;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.navigation.AppShellController;
import iti.iwish.client.common.styles.AppTheme;
import java.awt.image.BufferedImage;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named="iwish.profileUiTest",matches="true")
class ProfileUiSmokeTest {
    @BeforeAll static void startJavaFx(){Platform.startup(()->Platform.setImplicitExit(false));}
    @AfterAll static void stopJavaFx(){Platform.exit();}
    @Test void savePhotoFailureAndPasswordActionsKeepAuthoritativeState() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var image=Files.createTempFile("profile-ui-", ".png");
        ImageIO.write(new BufferedImage(80,80,BufferedImage.TYPE_INT_RGB),"png",image.toFile());
        var failFirstPhotoRead=new java.util.concurrent.atomic.AtomicBoolean(true);
        var hasPhoto=new java.util.concurrent.atomic.AtomicBoolean(true);
        var failNextUpload=new java.util.concurrent.atomic.AtomicBoolean(true);
        var saveFails=new java.util.concurrent.atomic.AtomicBoolean(false);
        var profile=new java.util.concurrent.atomic.AtomicReference<>("{\"id\":\"3\",\"username\":\"sara\",\"email\":\"sara@example.test\",\"displayName\":\"Sara\",\"phone\":null,\"birthDate\":null,\"hasPhoto\":true,\"wishCount\":2,\"friendCount\":4,\"giftsChippedInCount\":1}");
        server.createContext("/api/me/profile",exchange->{
            String method=exchange.getRequestMethod(),path=exchange.getRequestURI().getPath();
            exchange.getRequestBody().readAllBytes();
            if(path.endsWith("/password")){exchange.sendResponseHeaders(204,-1);exchange.close();return;}
            if(path.endsWith("/photo")) {
                if(method.equals("GET")){
                    if(failFirstPhotoRead.compareAndSet(true,false)){exchange.sendResponseHeaders(500,-1);exchange.close();return;}
                    byte[] bytes=("{\"contentType\":\"image/png\",\"data\":\""+java.util.Base64.getEncoder().encodeToString(Files.readAllBytes(image))+"\"}").getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(200,bytes.length);exchange.getResponseBody().write(bytes);exchange.close();return;
                }
                if(method.equals("PUT")&&failNextUpload.compareAndSet(true,false)){exchange.sendResponseHeaders(503,-1);exchange.close();return;}
                hasPhoto.set(method.equals("PUT"));exchange.sendResponseHeaders(204,-1);exchange.close();return;
            }
            if(method.equals("PUT")&&saveFails.get()){exchange.sendResponseHeaders(500,-1);exchange.close();return;}
            if(method.equals("PUT")) profile.set(profile.get().replace("\"displayName\":\"Sara\"","\"displayName\":\"Sarai\"").replace("\"hasPhoto\":true","\"hasPhoto\":"+hasPhoto.get()));
            byte[] bytes=profile.get().getBytes(StandardCharsets.UTF_8);exchange.sendResponseHeaders(200,bytes.length);exchange.getResponseBody().write(bytes);exchange.close();
        });server.start();
        Stage[] stage=new Stage[1];ProfileController[] controller=new ProfileController[1];var logoutCalls=new java.util.concurrent.atomic.AtomicInteger();
        try(var http=new ApiClient()) {
            String origin="http://127.0.0.1:"+server.getAddress().getPort();var session=new ClientSession(origin);
            session.establish(origin,"a".repeat(43),Instant.now().plusSeconds(3600),new SessionUser("3","sara","sara@example.test","Sara"));
            onFx(()->{
                stage[0]=new Stage();
                controller[0]=new ProfileController(new ProfileApi(http,session),session,logoutCalls::incrementAndGet,name->{});
                controller[0].setPhotoPicker(owner->image);
                FXMLLoader loader=new FXMLLoader(ProfileController.class.getResource("profile.fxml"));loader.setControllerFactory(type->controller[0]);
                stage[0].setScene(new Scene(loader.load(),1280,800));stage[0].show();
            });
            awaitFx(()->!((Button)stage[0].getScene().lookup("#removePhoto")).isDisable());
            onFx(()->{assertNotNull(stage[0].getScene().lookup("#summary"));((Button)stage[0].getScene().lookup("#changePhoto")).fire();});
            awaitStatus(stage[0],"The server returned an unexpected response (HTTP 503).");
            onFx(()->{
                assertFalse(((Button)stage[0].getScene().lookup("#save")).isDisable());
                assertFalse(((Button)stage[0].getScene().lookup("#changePhoto")).isDisable());
                assertFalse(((Button)stage[0].getScene().lookup("#password")).isDisable());
                assertFalse(((Button)stage[0].getScene().lookup("#removePhoto")).isDisable());
                ((Button)stage[0].getScene().lookup("#changePhoto")).fire();
            });
            awaitStatus(stage[0],"Photo updated.");
            onFx(()->{assertFalse(((Button)stage[0].getScene().lookup("#removePhoto")).isDisable());((Button)stage[0].getScene().lookup("#removePhoto")).fire();});
            awaitStatus(stage[0],"Photo removed.");
            onFx(()->{assertTrue(((Button)stage[0].getScene().lookup("#removePhoto")).isDisable());((TextField)stage[0].getScene().lookup("#displayName")).setText("Sarai");((Button)stage[0].getScene().lookup("#save")).fire();});
            awaitStatus(stage[0],"Changes saved.");
            saveFails.set(true);
            onFx(()->{((TextField)stage[0].getScene().lookup("#displayName")).setText("Unsaved name");((Button)stage[0].getScene().lookup("#save")).fire();});
            awaitStatus(stage[0],"The server returned an unexpected response (HTTP 500).");
            onFx(()->assertEquals("Unsaved name",((TextField)stage[0].getScene().lookup("#displayName")).getText()));
            onFx(()->{
                ((Button)stage[0].getScene().lookup("#password")).fire();
                var window=javafx.stage.Window.getWindows().stream().filter(w->w!=stage[0]&&w.isShowing()).findFirst().orElseThrow();
                DialogPane pane=(DialogPane)window.getScene().getRoot();
                var fields=pane.lookupAll(".password-field").stream().map(PasswordField.class::cast).toList();
                fields.get(0).setText("old password");fields.get(1).setText("new password");fields.get(2).setText("new password");
                ((Button)pane.lookupButton(pane.getButtonTypes().get(0))).fire();
            });
            long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);while(session.snapshot().isPresent()&&System.nanoTime()<until)Thread.sleep(20);
            assertTrue(session.snapshot().isEmpty(),"password success should revoke the local session");
            onFx(()->((Button)stage[0].getScene().lookup(".profile-signout")).fire());
            assertEquals(1,logoutCalls.get(),"sign out action should reach the application callback");
        } finally {onFx(()->{if(controller[0]!=null)controller[0].close();if(stage[0]!=null)stage[0].close();});Files.deleteIfExists(image);server.stop(0);}
    }
    @Test void rendersAtBothSizesAndValidatesForm() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        String profile="{\"id\":\"3\",\"username\":\"sara\",\"email\":\"sara@example.test\",\"displayName\":\"Sara\",\"phone\":null,\"birthDate\":null,\"hasPhoto\":false,\"wishCount\":2,\"friendCount\":4,\"giftsChippedInCount\":1}";
        server.createContext("/api/me/profile",exchange->{byte[] bytes=profile.getBytes(StandardCharsets.UTF_8);exchange.sendResponseHeaders(200,bytes.length);exchange.getResponseBody().write(bytes);exchange.close();});server.start();
        Stage[] stages=new Stage[2];ProfileController[] controllers=new ProfileController[2];
        try(var http=new ApiClient()){
            String origin="http://127.0.0.1:"+server.getAddress().getPort();
            var session=new ClientSession(origin);session.establish(origin,"a".repeat(43),Instant.now().plusSeconds(3600),new SessionUser("3","sara","sara@example.test","Sara"));
            var loaded=new CountDownLatch(2);
            onFx(()->{
                for(int i=0;i<2;i++){
                    final int index=i;
                    controllers[i]=new ProfileController(new ProfileApi(http,session),session,()->{},name->{});
                    FXMLLoader loader=new FXMLLoader(ProfileController.class.getResource("profile.fxml"));
                    loader.setControllerFactory(type->controllers[index]);
                    javafx.scene.Parent content=loader.load();
                    AppShellController shell=new AppShellController("Sara",()->{});
                    FXMLLoader shellLoader=new FXMLLoader(AppShellController.class.getResource("app-shell.fxml"));
                    shellLoader.setControllerFactory(type->shell);
                    stages[i]=new Stage();Scene scene=new Scene(shellLoader.load(),i==0?1280:900,i==0?800:640);AppTheme.apply(scene);
                    shell.show("Profile",content);stages[i].setScene(scene);stages[i].show();
                    Label status=(Label)scene.lookup("#profileStatus");status.textProperty().addListener((obs,old,value)->{if(value.isEmpty())loaded.countDown();});
                }
            });
            assertTrue(loaded.await(10,TimeUnit.SECONDS));
            onFx(()->{
                for(int i=0;i<2;i++){
                    Scene scene=stages[i].getScene();scene.getRoot().applyCss();scene.getRoot().layout();
                    assertEquals("sara@example.test",((TextField)scene.lookup("#email")).getText());
                    assertFalse(((TextField)scene.lookup("#email")).isEditable());
                    assertFalse(((TextField)scene.lookup("#username")).isEditable());
                    assertEquals("Month",((ComboBox<?>)scene.lookup("#month")).getPromptText());
                    assertTrue(scene.lookup("#save").isFocusTraversable());
                    assertTrue(scene.lookup("#password").isFocusTraversable());
                    assertTrue(scene.lookup("#month").isFocusTraversable());
                    assertNotNull(scene.lookup("#profileStatus"));
                    var scroll=(ScrollPane)scene.lookup(".profile-scroll");
                    assertTrue(scroll.isFitToWidth());
                    if(i==1)assertTrue(scroll.getContent().getLayoutBounds().getHeight()>scroll.getViewportBounds().getHeight(),"narrow profile should remain scrollable");
                    snapshot(stages[i],"target/profile-"+(i==0?"1280x800":"900x640")+".png");
                }
                ((TextField)stages[0].getScene().lookup("#displayName")).clear();
                ((Button)stages[0].getScene().lookup("#save")).fire();
                assertTrue(((Label)stages[0].getScene().lookup("#profileStatus")).getText().contains("display name"));
                ((TextField)stages[0].getScene().lookup("#displayName")).setText("Sara");
                ((ComboBox<java.time.Month>)stages[0].getScene().lookup("#month")).setValue(java.time.Month.FEBRUARY);
                ((ComboBox<Integer>)stages[0].getScene().lookup("#day")).setValue(30);
                ((ComboBox<Integer>)stages[0].getScene().lookup("#year")).setValue(2024);
                ((Button)stages[0].getScene().lookup("#save")).fire();
                assertTrue(((Label)stages[0].getScene().lookup("#profileStatus")).getText().contains("valid birthdate"));
                ((Button)stages[0].getScene().lookup("#password")).fire();
                var passwordWindow=javafx.stage.Window.getWindows().stream().filter(w->w!=stages[0]&&w!=stages[1]&&w.isShowing()).findFirst().orElseThrow();
                assertTrue(passwordWindow.getScene().getRoot() instanceof DialogPane);
                DialogPane pane=(DialogPane)passwordWindow.getScene().getRoot();
                assertEquals(3,pane.lookupAll(".password-field").size());
                ((Button)pane.lookupButton(ButtonType.CANCEL)).fire();
            });
        }finally{onFx(()->{for(int i=0;i<2;i++){if(controllers[i]!=null)controllers[i].close();if(stages[i]!=null)stages[i].close();}});server.stop(0);}
    }
    private static void snapshot(Stage stage,String path)throws Exception{
        var image=stage.getScene().snapshot(null);BufferedImage png=new BufferedImage((int)image.getWidth(),(int)image.getHeight(),BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<png.getHeight();y++)for(int x=0;x<png.getWidth();x++)png.setRGB(x,y,image.getPixelReader().getArgb(x,y));
        Files.createDirectories(Path.of(path).getParent());ImageIO.write(png,"png",Path.of(path).toFile());
    }
    private static void onFx(Action work)throws Exception{var done=new CompletableFuture<Void>();Platform.runLater(()->{try{work.run();done.complete(null);}catch(Throwable ex){done.completeExceptionally(ex);}});done.get(15,TimeUnit.SECONDS);}
    private static void awaitFx(Callable<Boolean> condition)throws Exception{long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);while(System.nanoTime()<until){var result=new CompletableFuture<Boolean>();Platform.runLater(()->{try{result.complete(condition.call());}catch(Throwable ex){result.completeExceptionally(ex);}});if(result.get(5,TimeUnit.SECONDS))return;Thread.sleep(20);}fail("Timed out waiting for JavaFX state");}
    private static void awaitStatus(Stage stage,String expected)throws Exception{long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);String value="";while(System.nanoTime()<until){value=((Label)stage.getScene().lookup("#profileStatus")).getText();if(value.equals(expected))return;Thread.sleep(20);}fail("Timed out waiting for status: "+expected+"; actual: "+value);}
    @FunctionalInterface private interface Action{void run()throws Exception;}
}
