package iti.iwish.client.features.accounts;

import com.sun.net.httpserver.HttpServer;
import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.styles.AppTheme;
import iti.iwish.client.common.styles.ConfettiBackground;
import java.awt.image.BufferedImage;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.imageio.ImageIO;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import static org.junit.jupiter.api.Assertions.*;

/** Run separately: ./mvnw -Dtest=AccountsUiSmokeTest -Diwish.accountsUiTest=true test */
@EnabledIfSystemProperty(named="iwish.accountsUiTest",matches="true")
class AccountsUiSmokeTest {
    @Test void accountFormsRenderAndHandleRegistrationErrorsAndSignIn() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var requests=new AtomicInteger();var failLogin=new AtomicBoolean(true);
        server.createContext("/api/",exchange->{
            requests.incrementAndGet();String body;int code;
            if(exchange.getRequestURI().getPath().equals("/api/accounts")) {
                code=201;body="{\"id\":\"2\",\"username\":\"sara\",\"email\":\"sara@example.test\",\"displayName\":\"Sara\"}";
            } else if(failLogin.get()) {
                code=401;body="{\"error\":{\"code\":\"UNAUTHENTICATED\",\"message\":\"Username or password is incorrect.\"}}";
            } else {
                code=201;body="{\"token\":\""+"a".repeat(43)+"\",\"expiresAt\":\""+Instant.now().plusSeconds(3600)+"\",\"user\":{\"id\":\"2\",\"username\":\"sara\",\"email\":\"sara@example.test\",\"displayName\":\"Sara\"}}";
            }
            byte[] bytes=body.getBytes(StandardCharsets.UTF_8);exchange.sendResponseHeaders(code,bytes.length);exchange.getResponseBody().write(bytes);exchange.close();
        });server.start();
        Platform.startup(()->{});
        var signedIn=new CountDownLatch(1);var created=new CountDownLatch(1);var rejected=new CountDownLatch(1);
        Stage[] stage=new Stage[1];AccountsController[] controller=new AccountsController[1];
        try(var http=new ApiClient()) {
            var session=new ClientSession("http://127.0.0.1:"+server.getAddress().getPort());var api=new AccountsApi(http,session);
            onFx(()->{
                controller[0]=new AccountsController(api,session,signedIn::countDown);
                stage[0]=load(controller[0],1280,800);
                var status=(Label)stage[0].getScene().lookup("#status");
                status.textProperty().addListener((o,old,text)->{if(text.startsWith("Account created"))created.countDown();if(text.startsWith("Username or password"))rejected.countDown();});
                assertSame(stage[0].getScene().lookup("#username"),((Label)stage[0].getScene().lookup("#usernameLabel")).getLabelFor());
                snapshot(stage[0],"target/accounts-login.png");
                Button motion=(Button)stage[0].getScene().lookup(".confetti-toggle");
                assertNotNull(motion);
                assertEquals(Boolean.getBoolean("iwish.reduceMotion") ? "Play confetti" : "Pause confetti", motion.getText());
                motion.fire();
                assertEquals(Boolean.getBoolean("iwish.reduceMotion") ? "Pause confetti" : "Play confetti", motion.getText());
                motion.fire();
                ((Button)stage[0].getScene().lookup("#submitButton")).fire();
                assertEquals(0,requests.get());assertTrue(status.getText().startsWith("Enter your username"));
                ((Hyperlink)stage[0].getScene().lookup("#modeToggle")).fire();
                snapshot(stage[0],"target/accounts-register.png");
                var month=choice(stage[0],"birthMonth");var day=choice(stage[0],"birthDay");var year=choice(stage[0],"birthYear");
                assertNull(month.getValue());assertNull(day.getValue());assertNull(year.getValue());
                assertTrue(month.isVisible());assertTrue(month.getItems().contains(2));
                assertTrue(year.getItems().contains(1900));assertEquals(LocalDate.now().getYear(),year.getItems().getFirst());
                TextField masked=(TextField)field(stage[0],"password");
                TextField confirmation=(TextField)field(stage[0],"confirmPassword");
                TextField normal=(TextField)field(stage[0],"username");
                assertTrue(masked.getFont().getSize()<normal.getFont().getSize());
                assertEquals(masked.getFont().getSize(),confirmation.getFont().getSize());
                assertTrue(masked.getHeight()>=44);
                var smallerController=new AccountsController(api,session,()->{});var smaller=load(smallerController,900,640);
                snapshot(smaller,"target/accounts-login-small.png");
                smallerController.showRegistration();snapshot(smaller,"target/accounts-register-small.png");smallerController.close();smaller.close();
                field(stage[0],"username").setText("sara");field(stage[0],"displayName").setText("Sara");field(stage[0],"email").setText("sara@example.test");
                field(stage[0],"password").setText("password");field(stage[0],"confirmPassword").setText("different-password");
                ((Button)stage[0].getScene().lookup("#submitButton")).fire();assertTrue(status.getText().contains("do not match"));assertEquals(0,requests.get());
                field(stage[0],"confirmPassword").setText("password");((Button)stage[0].getScene().lookup("#submitButton")).fire();
                assertTrue(status.getText().contains("Select your birthdate"));assertEquals(0,requests.get());
                year.setValue(2000);month.setValue(2);assertTrue(day.getItems().contains(29));day.setValue(29);
                year.setValue(2001);assertFalse(day.getItems().contains(29));assertNull(day.getValue());
                year.setValue(2000);day.setValue(29);
                LocalDate future=LocalDate.now().plusDays(1);year.setValue(future.getYear());month.setValue(future.getMonthValue());day.setValue(future.getDayOfMonth());
                ((Button)stage[0].getScene().lookup("#submitButton")).fire();assertTrue(status.getText().contains("future"));assertEquals(0,requests.get());
                year.setValue(2000);month.setValue(2);day.setValue(29);
                ((Button)stage[0].getScene().lookup("#submitButton")).fire();
            });
            assertTrue(created.await(10,TimeUnit.SECONDS));
            onFx(()->{assertEquals("",field(stage[0],"password").getText());assertNull(choice(stage[0],"birthMonth").getValue());assertEquals("Log in",((Button)stage[0].getScene().lookup("#submitButton")).getText());assertFalse(stage[0].getScene().lookup("#registrationFields").isVisible());field(stage[0],"password").setText("wrong-password-123");((Button)stage[0].getScene().lookup("#submitButton")).fire();});
            assertTrue(rejected.await(10,TimeUnit.SECONDS));failLogin.set(false);
            onFx(()->{assertEquals("",field(stage[0],"password").getText());field(stage[0],"password").setText("long-password-123");((Button)stage[0].getScene().lookup("#submitButton")).fire();});
            assertTrue(signedIn.await(10,TimeUnit.SECONDS));assertTrue(session.user().isPresent());
        } finally {
            onFx(()->{if(controller[0]!=null)controller[0].close();if(stage[0]!=null)stage[0].close();});Platform.exit();server.stop(0);
        }
    }
    private static TextInputControl field(Stage stage,String id){return (TextInputControl)stage.getScene().lookup("#"+id);}
    @SuppressWarnings("unchecked") private static ComboBox<Integer> choice(Stage stage,String id){return (ComboBox<Integer>)stage.getScene().lookup("#"+id);}
    private static Stage load(AccountsController controller,int width,int height) throws Exception {
        FXMLLoader loader=new FXMLLoader(AccountsController.class.getResource("accounts.fxml"));loader.setControllerFactory(type->controller);
        var stage=new Stage();var scene=new Scene(ConfettiBackground.wrap(loader.load()),width,height);AppTheme.apply(scene);stage.setScene(scene);stage.show();return stage;
    }
    private static void snapshot(Stage stage,String path) throws Exception {
        stage.getScene().getRoot().applyCss();stage.getScene().getRoot().layout();var image=stage.getScene().snapshot(null);
        BufferedImage png=new BufferedImage((int)image.getWidth(),(int)image.getHeight(),BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<png.getHeight();y++)for(int x=0;x<png.getWidth();x++)png.setRGB(x,y,image.getPixelReader().getArgb(x,y));
        Files.createDirectories(Path.of(path).getParent());ImageIO.write(png,"png",Path.of(path).toFile());
    }
    private static void onFx(Action action)throws Exception{
        var result=new CompletableFuture<Void>();Platform.runLater(()->{try{action.run();result.complete(null);}catch(Throwable t){result.completeExceptionally(t);}});result.get(15,TimeUnit.SECONDS);
    }
    @FunctionalInterface private interface Action{void run()throws Exception;}
}
