package iti.iwish.client;

import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.http.ApiClient;
import iti.iwish.client.common.navigation.AppShellController;
import iti.iwish.client.common.styles.AppTheme;
import iti.iwish.client.features.accounts.AccountsApi;
import iti.iwish.client.features.accounts.AccountsController;
import iti.iwish.client.features.chat.direct.data.DirectChatApi;
import iti.iwish.client.features.chat.direct.logic.DirectChatService;
import iti.iwish.client.features.chat.direct.ui.ChatController;
import iti.iwish.client.features.chat.secret.data.SecretChatApi;
import iti.iwish.client.features.chat.secret.logic.SecretChatService;
import iti.iwish.client.features.chat.secret.ui.SecretChatController;
import iti.iwish.client.features.chat.seen.data.SeenApi;
import iti.iwish.client.features.chat.seen.logic.SeenService;
import iti.iwish.client.features.chat.shared.data.ChatApi;
import iti.iwish.client.features.chat.shared.data.OutboxFile;
import iti.iwish.client.features.chat.shared.logic.ConversationService;
import iti.iwish.client.features.chat.shared.logic.MessageSender;
import iti.iwish.client.features.chat.shared.logic.OutgoingMessageQueue;
import iti.iwish.client.features.chat.shared.model.ChatUser;
import iti.iwish.client.features.connection.ConnectionApi;
import iti.iwish.client.features.connection.ConnectionController;
import iti.iwish.client.features.contributions.ContributionsApi;
import iti.iwish.client.features.contributions.ContributionsController;
import iti.iwish.client.features.friends.Friend;
import iti.iwish.client.features.friends.FriendRequestsApi;
import iti.iwish.client.features.friends.FriendsApi;
import iti.iwish.client.features.friends.FriendsController;
import iti.iwish.client.features.gifts.GiftsApi;
import iti.iwish.client.features.gifts.GiftsController;
import iti.iwish.client.features.home.HomeApi;
import iti.iwish.client.features.home.HomeController;
import iti.iwish.client.features.notifications.NotificationsApi;
import iti.iwish.client.features.notifications.NotificationsController;
import iti.iwish.client.features.catalog.CatalogApi;
import iti.iwish.client.features.personal_wish_list.WishlistApi;
import iti.iwish.client.features.personal_wish_list.WishlistController;
import iti.iwish.client.features.profile.ProfileApi;
import iti.iwish.client.features.profile.ProfileController;
import java.io.IOException;
import java.util.Objects;
import javafx.application.Application;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Stage;
import javafx.util.Duration;

/** Composition root: owns shared dependencies, feature navigation and screen cleanup. */
public class ClientApplication extends Application {
    private final ApiClient apiClient = new ApiClient();
    private ClientSession session;
    private AccountsApi accounts;
    private AutoCloseable activeController;
    private AppShellController shell;
    /** Sends chat messages that are still in the signed-in user's outbox file. */
    private MessageSender chatSender;
    /** Retries waiting messages on every screen, so one written offline goes out without reopening its chat. */
    private final Timeline chatRetry = new Timeline(new KeyFrame(Duration.seconds(5), event -> {
        if (chatSender != null) chatSender.tick();
    }));
    private Scene scene;
    private Stage stage;
    private boolean stopped;

    @Override
    public void start(Stage stage) throws Exception {
        this.stage = stage;
        session = new ClientSession(System.getProperty("iwish.server.url",
                System.getenv().getOrDefault("IWISH_SERVER_URL", "http://localhost:9000")));
        accounts = new AccountsApi(apiClient, session);
        session.setOnInvalidated(() -> Platform.runLater(() -> {
            if (!stopped && shell != null && session.snapshot().isEmpty()) {
                navigate(this::showAccounts);
            }
        }));

        if (Boolean.getBoolean("iwish.connectionOnly")) {
            ConnectionController controller =
                    new ConnectionController(new ConnectionApi(apiClient));
            scene = new Scene(
                    load("features/connection/connection.fxml", controller),
                    680,
                    360
            );
            activeController = controller;
            stage.setMinWidth(560);
            stage.setMinHeight(320);
        } else {
            scene = new Scene(new javafx.scene.layout.StackPane(), 1280, 800);
            stage.setMinWidth(900);
            stage.setMinHeight(640);
            showSplash();
        }

        AppTheme.apply(scene);
        stage.setTitle("i-Wish");
        stage.setScene(scene);
        stage.show();
    }

    private void showSplash() throws IOException {
        var controller = new iti.iwish.client.features.welcome.SplashController(() -> navigate(this::showWelcome));
        Parent root = load("features/welcome/splash.fxml", controller);
        activeController = controller;
        scene.setRoot(root);
    }

    private void showWelcome() throws IOException {
        var controller = new iti.iwish.client.features.welcome.WelcomeController(
                () -> navigate(() -> showAccounts().showRegister()),
                () -> navigate(this::showAccounts));
        Parent root = load("features/welcome/welcome.fxml", controller);
        closeScreen();
        scene.setRoot(root);
    }

    private AccountsController showAccounts() throws IOException {
        AccountsController controller = new AccountsController(
                accounts,
                session,
                ignored -> navigate(this::showSignedIn)
        );

        Parent root = load("features/accounts/accounts.fxml", controller);

        closeScreen();
        stopChatSender();
        shell = null;
        activeController = controller;
        scene.setRoot(iti.iwish.client.common.styles.ConfettiBackground.wrap(root));
        return controller;
    }

    private void showSignedIn() throws IOException {
        var snapshot = session.snapshot();

        if (snapshot.isEmpty()) {
            showAccounts();
            return;
        }

        AppShellController controller = new AppShellController(
                snapshot.orElseThrow().user().displayName(),
                this::logout
        );

        Parent root = load("common/navigation/app-shell.fxml", controller);

        closeScreen();
        startChatSender(snapshot.orElseThrow().user().id());
        shell = controller;
        scene.setRoot(root);
        shell.addNavigation("Home", () -> navigate(this::showHome));
        shell.addNavigation("My wishlist", () -> navigate(this::showWishlist));
        shell.addNavigation("Friends", () -> navigate(this::showFriends));
        shell.addNavigation("Notifications", () -> navigate(this::showNotifications));
        shell.addNavigation("Messages", () -> navigate(this::showMessages));
        shell.addNavigation("Secret chats", () -> navigate(this::showSecretChats));
        shell.setProfileAction(() -> navigate(this::showProfile));
        showHome();
    }

    private void showHome() throws IOException {
        if (session.snapshot().isEmpty()) { showAccounts(); return; }
        HomeController controller = new HomeController(new HomeApi(apiClient, session),
                () -> navigate(this::showWishlist), () -> navigate(this::showFriends),
                () -> navigate(this::showNotifications), giftId -> navigate(() -> showGift(giftId)),
                () -> navigate(this::showMessages));
        openFeature("Home", load("features/home/home.fxml", controller), controller);
    }

    private void showFriends() throws IOException {
        if (session.snapshot().isEmpty()) {
            showAccounts();
            return;
        }

        FriendsController controller = new FriendsController(
                new FriendsApi(apiClient, session),
                new FriendRequestsApi(apiClient, session),
                accounts,
                friend -> navigate(() -> showFriendWishlist(friend)),
                friend -> navigate(() -> showChatWith(friend))
        );

        openFeature(
                "Friends",
                load("features/friends/friends.fxml", controller),
                null
        );
    }

    private void showFriendWishlist(Friend friend) throws IOException {
        if (session.snapshot().isEmpty()) {
            showAccounts();
            return;
        }

        ContributionsController controller = new ContributionsController(
                new ContributionsApi(apiClient, session),
                friend.friend().id(),
                friend.friend().displayName(),
                friend.friend().username(),
                () -> navigate(this::showFriends),
                () -> navigate(this::showNotifications),
                wishItemId -> navigate(() -> showSecretChatOf(wishItemId))
        );

        openFeature(
                "Friends",
                load("features/contributions/contributions.fxml", controller),
                controller
        );
    }

    private void showNotifications() throws IOException {
        if (session.snapshot().isEmpty()) {
            showAccounts();
            return;
        }

        NotificationsController controller = new NotificationsController(
                new NotificationsApi(apiClient, session),
                giftId -> navigate(() -> showGift(giftId))
        );

        openFeature(
                "Notifications",
                load("features/notifications/notifications.fxml", controller),
                controller
        );
    }
    
    private void showWishlist() throws IOException {
        if (session.snapshot().isEmpty()) {
            showAccounts();
            return;
        }

        WishlistController controller = new WishlistController(
                new WishlistApi(apiClient, session),
                new CatalogApi(apiClient),
                session.snapshot().orElseThrow().serverUrl()
        );

        openFeature(
                "My wishlist",
                load("features/personal_wish_list/wishlist.fxml", controller),
                controller
        );
    }

    private void showChatWith(Friend friend) throws IOException {
        ChatController controller = showMessages();
        if (controller == null) return;
        var user = friend.friend();
        controller.openChatWith(new ChatUser(user.id(), user.username(), user.displayName()));
    }

    private ChatController showMessages() throws IOException {
        var snapshot = session.snapshot();
        if (snapshot.isEmpty() || chatSender == null) { showAccounts(); return null; }
        var user = snapshot.orElseThrow().user();
        ChatApi chatApi = new ChatApi(apiClient, session);
        ChatController controller = new ChatController(new ConversationService(chatApi),
                new DirectChatService(new DirectChatApi(chatApi)), chatSender, new SeenService(new SeenApi(chatApi)),
                new ChatUser(user.id(), user.username(), user.displayName()));
        openFeature("Messages", load("features/chat/direct/ui/chat.fxml", controller), controller);
        return controller;
    }

    private void showSecretChatOf(String wishItemId) throws IOException {
        SecretChatController controller = showSecretChats();
        if (controller != null) controller.openSecretChat(wishItemId);
    }

    private SecretChatController showSecretChats() throws IOException {
        var snapshot = session.snapshot();
        if (snapshot.isEmpty() || chatSender == null) { showAccounts(); return null; }
        var user = snapshot.orElseThrow().user();
        ChatApi chatApi = new ChatApi(apiClient, session);
        ConversationService conversations = new ConversationService(chatApi);
        SecretChatController controller = new SecretChatController(conversations,
                new SecretChatService(new SecretChatApi(chatApi), conversations), chatSender,
                new ChatUser(user.id(), user.username(), user.displayName()));
        openFeature("Secret chats", load("features/chat/secret/ui/secret-chat.fxml", controller), controller);
        return controller;
    }

    private void showProfile() throws IOException {
        if (session.snapshot().isEmpty()) { showAccounts(); return; }
        ProfileController controller = new ProfileController(new ProfileApi(apiClient, session), session,
                this::logout, name -> { if (shell != null) shell.updateDisplayName(name); });
        openFeature("Profile", load("features/profile/profile.fxml", controller), controller);
    }

    /** Loads the user's outbox file after sign-in and sends what was left from last time. */
    private void startChatSender(String userId) {
        stopChatSender();
        OutgoingMessageQueue queue = new OutgoingMessageQueue(OutboxFile.forUser(userId));
        chatSender = new MessageSender(new ChatApi(apiClient, session), queue, Platform::runLater);
        chatSender.tick();
        chatRetry.setCycleCount(Animation.INDEFINITE);
        chatRetry.play();
    }

    /** Sign-out: stop sending. Unsent messages stay in the outbox file for the next sign-in. */
    private void stopChatSender() {
        chatRetry.stop();
        if (chatSender != null) chatSender.stop();
        chatSender = null;
    }

    private void showGift(String giftId) throws IOException {
        if (session.snapshot().isEmpty()) {
            showAccounts();
            return;
        }

        GiftsController controller = new GiftsController(
                new GiftsApi(apiClient, session),
                giftId,
                () -> navigate(this::showNotifications)
        );

        openFeature(
                "Your gift",
                load("features/gifts/gift-reveal.fxml", controller),
                controller
        );
    }

    private void openFeature(
            String title,
            Parent root,
            AutoCloseable owner
    ) throws IOException {
        if (session.snapshot().isEmpty()) {
            close(owner);
            showAccounts();
            return;
        }

        closeScreen();
        activeController = owner;
        shell.show(title, root);
    }

    private void logout() {
        // Revoke the captured token remotely; local identity is already cleared by AccountsApi.
        var revoked = accounts.logout();

        navigate(this::showAccounts);

        revoked.whenComplete((ignored, error) -> Platform.runLater(() -> {
            if (!stopped && error != null && session.snapshot().isEmpty()) {
                alert(
                        "Signed out on this device",
                        "The server could not confirm sign-out. "
                                + "Your local session was cleared. "
                                + "Try again when the server is available."
                );
            }
        }));
    }

    private Parent load(String path, Object controller) throws IOException {
        FXMLLoader loader = new FXMLLoader(
                Objects.requireNonNull(getClass().getResource(path), path)
        );

        loader.setControllerFactory(type -> {
            if (type.isInstance(controller)) {
                return controller;
            }

            throw new IllegalArgumentException(
                    "Unknown controller: " + type.getName()
            );
        });

        try {
            return loader.load();
        } catch (IOException | RuntimeException error) {
            if (controller instanceof AutoCloseable owner) {
                close(owner);
            }
            throw error;
        }
    }

    private void navigate(Navigation action) {
        if (stopped) {
            return;
        }

        try {
            action.run();
        } catch (IOException | RuntimeException error) {
            System.err.println(
                    "Screen navigation failed: "
                            + error.getClass().getSimpleName()
            );

            alert(
                    "Could not open this screen",
                    "Please try again. If the problem continues, restart i-Wish."
            );
        }
    }

    private void alert(String title, String message) {
        Alert dialog = new Alert(Alert.AlertType.WARNING);
        dialog.initOwner(stage);
        dialog.setTitle(title);
        dialog.setHeaderText(title);
        dialog.setContentText(message);
        AppTheme.apply(dialog.getDialogPane());
        dialog.show();
    }

    private void closeScreen() {
        close(activeController);
        activeController = null;
    }

    private static void close(AutoCloseable owner) {
        if (owner == null) {
            return;
        }

        try {
            owner.close();
        } catch (Exception error) {
            System.err.println(
                    "Screen cleanup failed: "
                            + error.getClass().getSimpleName()
            );
        }
    }

    @Override
    public void stop() {
        stopped = true;
        closeScreen();
        stopChatSender();

        if (session != null) {
            session.setOnInvalidated(() -> {});
            session.clear();
        }

        apiClient.close();
    }

    @FunctionalInterface
    private interface Navigation {
        void run() throws IOException;
    }
}
