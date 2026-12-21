package iti.iwish.client.common.navigation;

import com.sun.net.httpserver.HttpServer;
import iti.iwish.client.ClientApplication;
import java.awt.image.BufferedImage;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.imageio.ImageIO;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import static org.junit.jupiter.api.Assertions.*;

/** Tests the real composition root, beyond the individual feature FXML tests. */
@EnabledIfSystemProperty(named="iwish.navigationUiTest",matches="true")
class AppNavigationUiTest {
    @Test void composesAccountsInboxGiftLogoutAndUnauthorizedNavigation() throws Exception {
        AtomicBoolean unauthorized=new AtomicBoolean();
        AtomicBoolean populated=new AtomicBoolean();
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/",e->{
            String path=e.getRequestURI().getPath(),body=""; int status=200;
            if(path.equals("/api/accounts")) {
                status=201;
                body="{\"id\":\"1\",\"username\":\"demo\",\"email\":\"demo@example.test\",\"displayName\":\"Demo User\"}";
            } else if(path.equals("/api/sessions")) {
                status=201;
                body="{\"token\":\""+"a".repeat(43)+"\",\"expiresAt\":\""+Instant.now().plusSeconds(600)+"\",\"user\":{\"id\":\"1\",\"username\":\"demo\",\"email\":\"demo@example.test\",\"displayName\":\"Demo User\"}}";
            } else if(unauthorized.get()) {
                status=401;body="{\"error\":{\"code\":\"UNAUTHENTICATED\",\"message\":\"Sign in again.\"}}";
            } else if (path.equals("/api/me/home")) {
                String query = e.getRequestURI().getRawQuery();
                if ("q=fail".equals(query)) { status = 503; body = "{\"error\":{\"code\":\"UNAVAILABLE\",\"message\":\"Search temporarily unavailable.\"}}"; }
                else if ("q=Omar".equals(query)) body = """
                        {"displayName":"Demo User","wishCount":2,"upcomingBirthdayCount":1,"giftsInProgressCount":1,"birthdays":[],"giftsInProgress":[],"recentActivity":[],"searchResults":[{"kind":"FRIEND","id":"2","label":"Omar","detail":"omar"}]}
                        """;
                else body = populated.get() ? """
                        {"displayName":"Demo User","wishCount":2,"upcomingBirthdayCount":1,"giftsInProgressCount":1,"birthdays":[{"id":"2","displayName":"Maya","daysUntil":5}],"giftsInProgress":[{"wishItemId":"7","name":"Camera","recipientId":"2","recipientName":"Maya","imageUrl":null,"fundedAmount":"25.00","targetAmount":"100.00","currency":"EGP"}],"recentActivity":[{"kind":"GIFT_RECEIVED","text":"Your gift is ready","createdAt":"2026-12-21T12:00:00Z","giftId":"3"}],"searchResults":[]}
                        """ : """
                        {"displayName":"Demo User","wishCount":0,"upcomingBirthdayCount":0,"giftsInProgressCount":0,"birthdays":[],"giftsInProgress":[],"recentActivity":[],"searchResults":[]}
                        """;
            } else if (path.equals("/api/friends")) {
                body = """
                        {"items":[{"id":"7","friend":{"id":"2","username":"maya","displayName":"Maya Adel"}}],"nextAfterId":null,"totalCount":1}
                        """;
            } else if (path.equals("/api/friend-requests")) {
                body = """
                        {"items":[],"nextAfterId":null}
                        """;
            } else if(path.equals("/api/notifications")) {
                assertEquals("Bearer "+"a".repeat(43),e.getRequestHeaders().getFirst("Authorization"));
                body="{\"items\":[{\"id\":\"2\",\"kind\":\"GIFT_RECEIVED\",\"giftId\":\"3\",\"wishItemId\":\"4\",\"createdAt\":\"2026-12-08T12:00:00Z\",\"readAt\":null}],\"nextAfterId\":null}";
            } else if(path.equals("/api/session")||path.endsWith("/read")) status=204;
            else if(path.equals("/api/gifts/3")) body="{\"id\":\"3\",\"wishItemId\":\"4\",\"wishName\":\"A shared wish\",\"recipientId\":\"1\",\"completedAt\":\"2026-12-08T12:00:00Z\",\"contributors\":[{\"id\":\"2\",\"username\":\"friend\",\"displayName\":\"Demo Friend\"}],\"videoStatus\":\"PENDING\",\"canUploadVideo\":false}";
            else status=404;
            try(e){e.getResponseHeaders().set("Content-Type","application/json");byte[] bytes=body.getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(status,status==204?-1:bytes.length);if(status!=204)e.getResponseBody().write(bytes);}
        });
        server.start();System.setProperty("iwish.server.url","http://127.0.0.1:"+server.getAddress().getPort());
        try { Platform.startup(()->{}); } catch (IllegalStateException alreadyStarted) { }
        Platform.setImplicitExit(false);
        ClientApplication app=new ClientApplication();Stage[] window=new Stage[1];
        try {
            fx(()->{window[0]=new Stage();app.start(window[0]);});
            fx(()->{
                ((Hyperlink)window[0].getScene().lookup("#modeToggle")).fire();
                ((TextField)window[0].getScene().lookup("#username")).setText("demo");
                ((TextField)window[0].getScene().lookup("#displayName")).setText("Demo User");
                ((TextField)window[0].getScene().lookup("#email")).setText("demo@example.test");
                ((PasswordField)window[0].getScene().lookup("#password")).setText("password");
                ((PasswordField)window[0].getScene().lookup("#confirmPassword")).setText("password");
                setIfPresent(window[0], "birthMonth", 2);
                setIfPresent(window[0], "birthDay", 29);
                setIfPresent(window[0], "birthYear", 2000);
                ((Button)window[0].getScene().lookup("#submitButton")).fire();
            });
            await(()->button(window[0],"Log in")!=null);
            login(window[0]);
            await(()->window[0].getScene().lookup("#firstWishMessage")!=null);
            fx(() -> { window[0].setWidth(1280); window[0].setHeight(800); snapshot(window[0], "target/home-1280x800.png"); });
            fx(() -> { window[0].setWidth(900); window[0].setHeight(640); });
            await(() -> window[0].getScene().getWidth() <= 905);
            fx(() -> snapshot(window[0], "target/home-900x640.png"));
            fx(() -> {
                assertTrue(((Label) window[0].getScene().lookup("#firstWishMessage"))
                        .getText().startsWith("Nothing here yet!"));
                populated.set(true); button(window[0], "Home").fire();
            });
            await(() -> { var n = window[0].getScene().lookup(".home-count"); return n instanceof Label l && l.getText().equals("2"); });
            fx(() -> { window[0].setWidth(1280); window[0].setHeight(800); snapshot(window[0], "target/home-populated-1280x800.png");
                window[0].setWidth(900); window[0].setHeight(640); });
            fx(() -> snapshot(window[0], "target/home-populated-900x640.png"));
            fx(() -> ((TextField) window[0].getScene().lookup("#searchField")).setText("Omar"));
            await(() -> window[0].getScene().lookup(".home-search-result") != null);
            fx(() -> {
                var field = (TextField) window[0].getScene().lookup("#searchField");
                field.setText("x".repeat(81));
                assertNull(window[0].getScene().lookup(".home-search-result"), "Old results must disappear immediately");
                assertTrue(((Label) window[0].getScene().lookup("#status")).isVisible(), "Invalid query should show its error");
                assertFalse(((Button) window[0].getScene().lookup("#retryButton")).isVisible(), "Invalid query cannot be retried");
                field.setText("fail");
                assertNull(window[0].getScene().lookup(".home-search-result"), "Results must stay cleared for a new query");
            });
            await(() -> {
                var retry = window[0].getScene().lookup("#retryButton");
                return retry instanceof Button button && button.isVisible();
            });
            fx(() -> {
                button(window[0], "Friends").fire();
                assertNotNull(window[0].getScene().lookup("#friendSearchField"), "Friends screen should open");
            });
            await(() -> {
                var label = window[0].getScene().lookup("#friendsCount");
                return label instanceof Label count && count.getText().equals("1");
            });
            fx(() -> button(window[0], "Notifications").fire());
            await(()->button(window[0],"Open gift")!=null);
            fx(()->{assertNotNull(window[0].getScene().lookup("#navigation"));button(window[0],"Open gift").fire();});
            await(()->{var label=window[0].getScene().lookup("#wishName");return label instanceof Label l&&l.getText().equals("A shared wish");});
            fx(()->{
                assertNull(window[0].getScene().lookup("#uploadButton"));
                assertFalse(((Button)window[0].getScene().lookup("#playButton")).isDisabled());
                snapshot(window[0]);button(window[0],"Sign out").fire();
            });
            await(()->window[0].getScene().lookup("#submitButton")!=null);
            fx(()->assertNull(window[0].getScene().lookup("#navigation")));
            login(window[0]);await(()->window[0].getScene().lookup("#greeting")!=null);
            fx(()->button(window[0],"Notifications").fire());await(()->button(window[0],"Open gift")!=null);
            unauthorized.set(true);fx(()->((Button)window[0].getScene().lookup("#refreshButton")).fire());
            await(()->window[0].getScene().lookup("#submitButton")!=null);
            fx(()->assertNull(window[0].getScene().lookup("#navigation")));
        } finally {fx(()->{app.stop();if(window[0]!=null)window[0].close();});server.stop(0);System.clearProperty("iwish.server.url");}
    }
    private static void login(Stage window)throws Exception {fx(()->{((TextField)window.getScene().lookup("#username")).setText("demo");((PasswordField)window.getScene().lookup("#password")).setText("a-long-demo-password");((Button)window.getScene().lookup("#submitButton")).fire();});}
    private static Button button(Stage window,String text){return window.getScene().getRoot().lookupAll(".button").stream().filter(n->n instanceof Button b&&b.getText().equals(text)).map(n->(Button)n).findFirst().orElse(null);}
    @SuppressWarnings("unchecked") private static void setIfPresent(Stage window, String id, int value) {
        var node = window.getScene().lookup("#" + id);
        if (node instanceof ComboBox<?> combo) ((ComboBox<Integer>) combo).setValue(value);
    }
    private static void snapshot(Stage window)throws Exception {snapshot(window, "target/app-navigation.png");}
    private static void snapshot(Stage window, String path)throws Exception {var image=window.getScene().snapshot(null);var out=new BufferedImage((int)image.getWidth(),(int)image.getHeight(),BufferedImage.TYPE_INT_ARGB);for(int y=0;y<out.getHeight();y++)for(int x=0;x<out.getWidth();x++)out.setRGB(x,y,image.getPixelReader().getArgb(x,y));ImageIO.write(out,"png",Path.of(path).toFile());}
    private static void await(Callable<Boolean> condition)throws Exception {long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(15);while(System.nanoTime()<deadline){var result=new CompletableFuture<Boolean>();Platform.runLater(()->{try{result.complete(condition.call());}catch(Throwable error){result.completeExceptionally(error);}});if(result.get(5,TimeUnit.SECONDS))return;Thread.sleep(30);}fail("Expected screen state did not appear");}
    private static void fx(Action action)throws Exception {var result=new CompletableFuture<Void>();Platform.runLater(()->{try{action.run();result.complete(null);}catch(Throwable error){result.completeExceptionally(error);}});result.get(15,TimeUnit.SECONDS);}
    private interface Action{void run()throws Exception;}
}
