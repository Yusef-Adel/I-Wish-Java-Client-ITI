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
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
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
        AtomicInteger failedSearches=new AtomicInteger();
        CountDownLatch slowEntered = new CountDownLatch(1);
        CountDownLatch releaseSlow = new CountDownLatch(1);
        CountDownLatch slowCompleted = new CountDownLatch(1);
        ExecutorService fixtureExecutor=Executors.newCachedThreadPool(r->{Thread t=new Thread(r,"home-ui-fixture");t.setDaemon(true);return t;});
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.setExecutor(fixtureExecutor);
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
                if ("q=fail".equals(query) && failedSearches.getAndIncrement() == 0) { status = 503; body = "{\"error\":{\"code\":\"UNAVAILABLE\",\"message\":\"Search temporarily unavailable.\"}}"; }
                else if ("q=fail".equals(query)) body = searchBody(null);
                else if ("q=slow".equals(query)) {
                    slowEntered.countDown();
                    try { releaseSlow.await(5, TimeUnit.SECONDS); } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
                    body = searchBody("Slow result");
                } else if ("q=Omar".equals(query)) body = searchBody("Omar");
                else body = populated.get() ? """
                        {"displayName":"Demo User","wishCount":2,"upcomingBirthdayCount":1,"giftsInProgressCount":4,"birthdays":[{"id":"2","displayName":"Maya","daysUntil":5}],"giftsInProgress":[
                        {"wishItemId":"7","name":"Camera","recipientId":"2","recipientName":"Maya","imageUrl":"features/catalog/camera.png","fundedAmount":"25.00","targetAmount":"100.00","currency":"EGP"},
                        {"wishItemId":"8","name":"Camera 2","recipientId":"2","recipientName":"Maya","imageUrl":"features/catalog/camera.png","fundedAmount":"25.00","targetAmount":"100.00","currency":"EGP"},
                        {"wishItemId":"9","name":"Camera 3","recipientId":"2","recipientName":"Maya","imageUrl":"features/catalog/camera.png","fundedAmount":"25.00","targetAmount":"100.00","currency":"EGP"},
                        {"wishItemId":"10","name":"Camera 4","recipientId":"2","recipientName":"Maya","imageUrl":"features/catalog/camera.png","fundedAmount":"25.00","targetAmount":"100.00","currency":"EGP"}],
                        "recentActivity":[{"kind":"FRIEND_ACCEPTED","text":"Maya accepted your friend request","createdAt":"2026-12-21T12:00:00Z"},{"kind":"CONTRIBUTION","text":"You contributed to a gift","createdAt":"2026-12-21T12:00:00Z"},{"kind":"GIFT_FUNDED","text":"A gift was funded","createdAt":"2026-12-21T12:00:00Z"},{"kind":"GIFT_RECEIVED","text":"Your gift is ready","createdAt":"2026-12-21T12:00:00Z","giftId":"3"}],"searchResults":[]}
                        """ : """
                        {"displayName":"Demo User","wishCount":0,"upcomingBirthdayCount":0,"giftsInProgressCount":0,"birthdays":[],"giftsInProgress":[],"recentActivity":[],"searchResults":[]}
                        """;
            } else if (path.equals("/api/friends")) {
                body = """
                        {"items":[{"id":"7","friend":{"id":"2","username":"maya","displayName":"Maya Adel"}}],"nextAfterId":null,"totalCount":1}
                        """;
            } else if (path.equals("/api/friend-requests")) {
                body = """
                        {"items":[],"nextAfterId":null,"totalCount":0}
                        """;
            } else if(path.equals("/api/notifications")) {
                assertEquals("Bearer "+"a".repeat(43),e.getRequestHeaders().getFirst("Authorization"));
                body="{\"items\":[{\"id\":\"2\",\"kind\":\"GIFT_RECEIVED\",\"giftId\":\"3\",\"wishItemId\":\"4\",\"createdAt\":\"2026-12-08T12:00:00Z\",\"readAt\":null}],\"nextAfterId\":null}";
            } else if(path.equals("/api/session")||path.endsWith("/read")) status=204;
            else if(path.equals("/api/gifts/3")) body="{\"id\":\"3\",\"wishItemId\":\"4\",\"wishName\":\"A shared wish\",\"recipientId\":\"1\",\"completedAt\":\"2026-12-08T12:00:00Z\",\"contributors\":[{\"id\":\"2\",\"username\":\"friend\",\"displayName\":\"Demo Friend\"}],\"videoStatus\":\"PENDING\",\"canUploadVideo\":false}";
            else status=404;
            try(e){e.getResponseHeaders().set("Content-Type","application/json");byte[] bytes=body.getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(status,status==204?-1:bytes.length);if(status!=204)e.getResponseBody().write(bytes);}
            if ("q=slow".equals(e.getRequestURI().getRawQuery())) slowCompleted.countDown();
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
            resizeAndSnapshot(window[0], 1280, 800, "target/home-1280x800.png");
            resizeAndSnapshot(window[0], 900, 640, "target/home-900x640.png");
            fx(() -> {
                assertTrue(((Label) window[0].getScene().lookup("#firstWishMessage"))
                        .getText().startsWith("Nothing here yet!"));

                populated.set(true); button(window[0], "Home").fire();
            });
            await(() -> { var n = window[0].getScene().lookup(".home-count"); return n instanceof Label l && l.getText().equals("2"); });
            resizeAndSnapshot(window[0], 1280, 800, "target/home-populated-1280x800.png");
            resizeAndSnapshot(window[0], 900, 640, "target/home-populated-900x640.png");
            fx(() -> {
                var photos = window[0].getScene().getRoot().lookupAll(".home-gift-image");
                assertEquals(3, photos.size(), "The dashboard starts with three gifts");
                ImageView image = (ImageView) ((javafx.scene.layout.StackPane) photos.iterator().next()).getChildren().get(0);
                assertTrue(image.getImage().getUrl().endsWith("/features/catalog/camera.png"), "Catalog image should load from packaged resources");
                button(window[0], "View gifts").fire();
                assertEquals(4, window[0].getScene().getRoot().lookupAll(".home-gift").size(), "Summary action opens all gifts");
                button(window[0], "View gifts").fire();
                assertEquals(4, window[0].getScene().getRoot().lookupAll(".home-gift").size(), "Repeated summary action keeps all gifts expanded");
                button(window[0], "Show less").fire();
                assertEquals(3, window[0].getScene().getRoot().lookupAll(".home-gift").size(), "See all toggle can collapse the list");
                button(window[0], "See all").fire();
                assertEquals(4, window[0].getScene().getRoot().lookupAll(".home-gift").size(), "See all toggle can expand the list");
            });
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
            fx(() -> ((Button) window[0].getScene().lookup("#retryButton")).fire());
            await(() -> {
                var status = window[0].getScene().lookup("#status");
                var searchPanel = window[0].getScene().lookup("#searchPanel");
                var searchResults = window[0].getScene().lookup("#searchResults");
                return failedSearches.get() >= 2 && status instanceof Label label && !label.isVisible()
                        && searchPanel != null && searchPanel.isVisible()
                        && searchResults instanceof javafx.scene.layout.VBox results
                        && results.getChildren().stream().anyMatch(node -> node instanceof Label noMatches
                                && noMatches.getText().equals("No matches found."));
            });
            fx(() -> ((TextField) window[0].getScene().lookup("#searchField")).setText("slow"));
            assertTrue(slowEntered.await(5, TimeUnit.SECONDS), "Slow query should reach the fixture");
            fx(() -> ((TextField) window[0].getScene().lookup("#searchField")).setText("Omar"));
            await(() -> {
                var results = window[0].getScene().getRoot().lookupAll(".home-search-result");
                return results.size() == 1 && results.iterator().next() instanceof Button b && b.getText().startsWith("Omar");
            });
            releaseSlow.countDown();
            assertTrue(slowCompleted.await(5, TimeUnit.SECONDS), "Slow response should complete after the current query");
            fx(() -> assertTrue(((Button) window[0].getScene().lookup(".home-search-result")).getText().startsWith("Omar"),
                    "Late slow response must not replace the current query result"));
            fx(() -> {
                var rows = window[0].getScene().getRoot().lookupAll(".home-activity-row").toArray();
                ((Button) ((javafx.scene.layout.HBox) rows[0]).getChildren().get(2)).fire();
            });
            await(() -> window[0].getScene().lookup("#friendSearchField") != null);
            fx(() -> button(window[0], "Home").fire());
            await(() -> window[0].getScene().lookup(".home-activity-row") != null);
            fx(() -> {
                var rows = window[0].getScene().getRoot().lookupAll(".home-activity-row").toArray();
                ((Button) ((javafx.scene.layout.HBox) rows[1]).getChildren().get(2)).fire();
            });
            await(() -> window[0].getScene().lookup("#friendSearchField") != null);
            fx(() -> button(window[0], "Home").fire());
            await(() -> window[0].getScene().lookup(".home-activity-row") != null);
            fx(() -> {
                var rows = window[0].getScene().getRoot().lookupAll(".home-activity-row").toArray();
                ((Button) ((javafx.scene.layout.HBox) rows[2]).getChildren().get(2)).fire();
            });
            await(() -> button(window[0], "Open gift") != null);
            fx(() -> {

                assertNotNull(window[0].getScene().lookup(".confetti-toggle"));
                resizeScene(window[0], 1280, 800);
            });
            await(() -> window[0].getScene().getWidth() == 1280 && window[0].getScene().getHeight() == 800);
            fx(() -> {
                snapshot(window[0], "target/confetti-home.png");
                resizeScene(window[0], 900, 640);
            });
            await(() -> window[0].getScene().getWidth() == 900 && window[0].getScene().getHeight() == 640);
            fx(() -> {
                snapshot(window[0], "target/confetti-home-small.png");

                button(window[0], "Friends").fire();
                assertNotNull(window[0].getScene().lookup("#friendSearchField"), "Friends screen should open");
                assertNull(window[0].getScene().lookup(".confetti-toggle"));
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
        } finally {releaseSlow.countDown();fx(()->{app.stop();if(window[0]!=null)window[0].close();});server.stop(0);fixtureExecutor.shutdownNow();System.clearProperty("iwish.server.url");}
    }
    private static void login(Stage window)throws Exception {fx(()->{((TextField)window.getScene().lookup("#username")).setText("demo");((PasswordField)window.getScene().lookup("#password")).setText("a-long-demo-password");((Button)window.getScene().lookup("#submitButton")).fire();});}
    private static Button button(Stage window,String text){return window.getScene().getRoot().lookupAll(".button").stream().filter(n->n instanceof Button b&&b.getText().equals(text)).map(n->(Button)n).findFirst().orElse(null);}

    @SuppressWarnings("unchecked") private static void setIfPresent(Stage window, String id, int value) {
        var node = window.getScene().lookup("#" + id);
        if (node instanceof ComboBox<?> combo) ((ComboBox<Integer>) combo).setValue(value);
    }
    private static void snapshot(Stage window)throws Exception {snapshot(window, "target/app-navigation.png");}
    private static void snapshot(Stage window, String path)throws Exception {var image=window.getScene().snapshot(null);var out=new BufferedImage((int)image.getWidth(),(int)image.getHeight(),BufferedImage.TYPE_INT_ARGB);for(int y=0;y<out.getHeight();y++)for(int x=0;x<out.getWidth();x++)out.setRGB(x,y,image.getPixelReader().getArgb(x,y));ImageIO.write(out,"png",Path.of(path).toFile());}
    private static void resizeAndSnapshot(Stage window, int width, int height, String path) throws Exception {
        fx(() -> {
            double chromeHeight = window.getHeight() - window.getScene().getHeight();
            window.setWidth(width);
            window.setHeight(height + chromeHeight);
        });
        await(() -> Math.abs(window.getScene().getWidth() - width) < 1.1
                && Math.abs(window.getScene().getHeight() - height) < 1.1);
        fx(() -> {
            window.getScene().getRoot().applyCss();
            window.getScene().getRoot().layout();
            snapshot(window, path);
            var dimensions = ImageIO.read(Path.of(path).toFile());
            assertEquals(width, dimensions.getWidth(), "Snapshot width for " + path);
            assertEquals(height, dimensions.getHeight(), "Snapshot height for " + path);
        });
    }
    private static String searchBody(String label) {
        String results = label == null ? "[]" : "[{\"kind\":\"FRIEND\",\"id\":\"2\",\"label\":\"" + label + "\",\"detail\":\"fixture\"}]";
        return """
                {"displayName":"Demo User","wishCount":2,"upcomingBirthdayCount":1,"giftsInProgressCount":4,
                "birthdays":[{"id":"2","displayName":"Maya","daysUntil":5}],"giftsInProgress":[
                {"wishItemId":"7","name":"Camera","recipientId":"2","recipientName":"Maya","imageUrl":"features/catalog/camera.png","fundedAmount":"25.00","targetAmount":"100.00","currency":"EGP"},
                {"wishItemId":"8","name":"Camera 2","recipientId":"2","recipientName":"Maya","imageUrl":"features/catalog/camera.png","fundedAmount":"25.00","targetAmount":"100.00","currency":"EGP"},
                {"wishItemId":"9","name":"Camera 3","recipientId":"2","recipientName":"Maya","imageUrl":"features/catalog/camera.png","fundedAmount":"25.00","targetAmount":"100.00","currency":"EGP"},
                {"wishItemId":"10","name":"Camera 4","recipientId":"2","recipientName":"Maya","imageUrl":"features/catalog/camera.png","fundedAmount":"25.00","targetAmount":"100.00","currency":"EGP"}],
                "recentActivity":[{"kind":"FRIEND_ACCEPTED","text":"Maya accepted your friend request","createdAt":"2026-12-21T12:00:00Z"},
                {"kind":"CONTRIBUTION","text":"You contributed to a gift","createdAt":"2026-12-21T12:00:00Z"},
                {"kind":"GIFT_FUNDED","text":"A gift was funded","createdAt":"2026-12-21T12:00:00Z"},
                {"kind":"GIFT_RECEIVED","text":"Your gift is ready","createdAt":"2026-12-21T12:00:00Z","giftId":"3"}],
                "searchResults":%s}
                """.formatted(results);
    }
    private static void snapshot(Stage window)throws Exception {snapshot(window,"target/app-navigation.png");}
    private static void snapshot(Stage window,String path)throws Exception {window.getScene().getRoot().applyCss();window.getScene().getRoot().layout();var image=window.getScene().snapshot(null);var out=new BufferedImage((int)image.getWidth(),(int)image.getHeight(),BufferedImage.TYPE_INT_ARGB);for(int y=0;y<out.getHeight();y++)for(int x=0;x<out.getWidth();x++)out.setRGB(x,y,image.getPixelReader().getArgb(x,y));ImageIO.write(out,"png",Path.of(path).toFile());}
    private static void resizeScene(Stage window,int width,int height) {window.setWidth(window.getWidth()+width-window.getScene().getWidth());window.setHeight(window.getHeight()+height-window.getScene().getHeight());}

    private static void await(Callable<Boolean> condition)throws Exception {long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(15);while(System.nanoTime()<deadline){var result=new CompletableFuture<Boolean>();Platform.runLater(()->{try{result.complete(condition.call());}catch(Throwable error){result.completeExceptionally(error);}});if(result.get(5,TimeUnit.SECONDS))return;Thread.sleep(30);}fail("Expected screen state did not appear");}
    private static void fx(Action action)throws Exception {var result=new CompletableFuture<Void>();Platform.runLater(()->{try{action.run();result.complete(null);}catch(Throwable error){result.completeExceptionally(error);}});result.get(15,TimeUnit.SECONDS);}
    private interface Action{void run()throws Exception;}
}
