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
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named="iwish.profileUiTest",matches="true")
class ProfileUiSmokeTest {
    @Test void rendersAtBothSizesAndValidatesForm() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        String profile="{\"id\":\"3\",\"username\":\"sara\",\"email\":\"sara@example.test\",\"displayName\":\"Sara\",\"phone\":null,\"birthDate\":null,\"hasPhoto\":false,\"wishCount\":2,\"friendCount\":4,\"giftsChippedInCount\":1}";
        server.createContext("/api/me/profile",exchange->{byte[] bytes=profile.getBytes(StandardCharsets.UTF_8);exchange.sendResponseHeaders(200,bytes.length);exchange.getResponseBody().write(bytes);exchange.close();});server.start();
        Platform.startup(()->{});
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
        }finally{onFx(()->{for(int i=0;i<2;i++){if(controllers[i]!=null)controllers[i].close();if(stages[i]!=null)stages[i].close();}});Platform.exit();server.stop(0);}
    }
    private static void snapshot(Stage stage,String path)throws Exception{
        var image=stage.getScene().snapshot(null);BufferedImage png=new BufferedImage((int)image.getWidth(),(int)image.getHeight(),BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<png.getHeight();y++)for(int x=0;x<png.getWidth();x++)png.setRGB(x,y,image.getPixelReader().getArgb(x,y));
        Files.createDirectories(Path.of(path).getParent());ImageIO.write(png,"png",Path.of(path).toFile());
    }
    private static void onFx(Action work)throws Exception{var done=new CompletableFuture<Void>();Platform.runLater(()->{try{work.run();done.complete(null);}catch(Throwable ex){done.completeExceptionally(ex);}});done.get(15,TimeUnit.SECONDS);}
    @FunctionalInterface private interface Action{void run()throws Exception;}
}
