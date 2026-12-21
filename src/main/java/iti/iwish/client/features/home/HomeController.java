package iti.iwish.client.features.home;

import iti.iwish.client.common.http.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

public final class HomeController implements AutoCloseable {
    private final HomeApi api;
    private final Runnable openWishlist, openFriends, openNotifications, openMessages;
    private final Consumer<String> openGift;
    private final ScheduledExecutorService searchTimer = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "home-search"); thread.setDaemon(true); return thread;
    });
    private ScheduledFuture<?> pendingSearch;
    private long requestId;
    private boolean closed, allGifts, birthdaysVisible;
    private Home current;
    @FXML private Label greeting, status;
    @FXML private Button retryButton, seeAllButton;
    @FXML private TextField searchField;
    @FXML private HBox header;
    @FXML private VBox dashboard, searchPanel, searchResults, birthdayList, activityList, firstWishBox;
    @FXML private FlowPane summaryCards, giftCards;

    public HomeController(HomeApi api, Runnable openWishlist, Runnable openFriends, Runnable openNotifications,
                          Consumer<String> openGift, Runnable openMessages) {
        this.api = Objects.requireNonNull(api);
        this.openWishlist = Objects.requireNonNull(openWishlist);
        this.openFriends = Objects.requireNonNull(openFriends);
        this.openNotifications = Objects.requireNonNull(openNotifications);
        this.openGift = Objects.requireNonNull(openGift);
        this.openMessages = Objects.requireNonNull(openMessages);
    }

    @FXML private void initialize() {
        header.widthProperty().addListener((observable, before, width) ->
                searchField.setPrefWidth(width.doubleValue() < 700 ? 240 : 280));
        searchField.textProperty().addListener((observable, before, value) -> {
            if (pendingSearch != null) pendingSearch.cancel(false);
            clearSearchResults();
            String query = value.strip();
            if (query.codePointCount(0, query.length()) > 80) {
                status.setText("Search must be 80 characters or fewer.");
                status.setVisible(true); status.setManaged(true);
                retryButton.setVisible(false); retryButton.setManaged(false);
                requestId++;
                return;
            }
            status.setVisible(false); status.setManaged(false);
            retryButton.setVisible(false); retryButton.setManaged(false);
            long id = ++requestId;
            pendingSearch = searchTimer.schedule(() -> Platform.runLater(() -> load(query, id)), 300, TimeUnit.MILLISECONDS);
        });
        Platform.runLater(() -> load("", ++requestId));
    }

    @FXML private void retry() { load(searchField.getText().strip(), ++requestId); }

    private void load(String query, long id) {
        if (closed || id != requestId) return;
        status.setText(query.isBlank() ? "Loading your dashboard…" : "Searching…");
        status.setVisible(true); status.setManaged(true);
        retryButton.setVisible(false); retryButton.setManaged(false);
        try {
            api.get(query).whenComplete((result, error) -> Platform.runLater(() -> {
                if (closed || id != requestId) return;
                if (error != null) {
                    status.setText(message(error));
                    retryButton.setVisible(true); retryButton.setManaged(true);
                    if (current == null) { dashboard.setVisible(false); dashboard.setManaged(false); }
                    return;
                }
                current = result;
                status.setVisible(false); status.setManaged(false);
                render(result);
                renderSearch(result, query);
            }));
        } catch (RuntimeException error) {
            status.setText(message(error));
            retryButton.setVisible(true); retryButton.setManaged(true);
        }
    }

    private void render(Home home) {
        greeting.setText("Hi, " + safe(home.displayName(), "friend"));
        dashboard.setVisible(true); dashboard.setManaged(true);
        summaryCards.getChildren().setAll(
                summary("My Wishes", home.wishCount(), "Open wishlist", openWishlist),
                summary("Friends' Birthdays soon", home.upcomingBirthdayCount(), "View birthdays", this::toggleBirthdays),
                summary("Gifts in progress", home.giftsInProgressCount(), "View gifts", this::openAllGifts));
        List<Home.ProgressGift> gifts = list(home.giftsInProgress());
        int limit = allGifts ? gifts.size() : Math.min(3, gifts.size());
        giftCards.getChildren().clear();
        for (int i = 0; i < limit; i++) giftCards.getChildren().add(gift(gifts.get(i)));
        if (gifts.isEmpty()) giftCards.getChildren().add(empty("No gifts in progress yet.", "Explore friends", openFriends));
        seeAllButton.setVisible(gifts.size() > 3); seeAllButton.setManaged(gifts.size() > 3);
        seeAllButton.setText(allGifts ? "Show less" : "See all");
        birthdayList.getChildren().clear();
        for (Home.Birthday birthday : list(home.birthdays())) {
            birthdayList.getChildren().add(new Label(safe(birthday.displayName(), "Friend") + " · "
                    + (birthday.daysUntil() == 0 ? "Today" : birthday.daysUntil() + " days remaining")));
        }
        if (birthdayList.getChildren().isEmpty()) birthdayList.getChildren().add(empty(
                "No upcoming birthdays yet.", "View friends", openFriends));
        birthdayList.setVisible(birthdaysVisible); birthdayList.setManaged(birthdaysVisible);
        activityList.getChildren().clear();
        for (Home.Activity activity : list(home.recentActivity())) activityList.getChildren().add(activity(activity));
        if (activityList.getChildren().isEmpty()) activityList.getChildren().add(empty(
                "No recent activity yet.", "View notifications", openNotifications));
        firstWishBox.getChildren().clear();
        firstWishBox.setVisible(home.wishCount() == 0); firstWishBox.setManaged(home.wishCount() == 0);
        if (home.wishCount() == 0) {
            VBox first = empty("Nothing here yet! Add your first wish ✨", "Add wish", openWishlist);
            ((Label) first.getChildren().get(0)).setId("firstWishMessage");
            firstWishBox.getChildren().add(first);
        }
    }

    private VBox summary(String name, long count, String actionLabel, Runnable action) {
        Label title = label(name, "muted"); title.setWrapText(true); title.setPrefWidth(150);
        Label number = label(Long.toString(count), "home-count");
        Button button = new Button(actionLabel); button.getStyleClass().add("home-text-button");
        button.setOnAction(event -> action.run());
        VBox box = new VBox(2, title, number, button); box.getStyleClass().add("home-summary");
        return box;
    }

    private VBox gift(Home.ProgressGift gift) {
        Image fallback = new Image(Objects.requireNonNull(getClass().getResource(
                "/iti/iwish/client/features/personal_wish_list/gift-filled.png")).toExternalForm());
        ImageView image = new ImageView(fallback);
        image.setFitWidth(86); image.setFitHeight(86); image.setPreserveRatio(true);
        String url = gift.imageUrl();
        if (url != null && url.matches("features/catalog/[a-zA-Z0-9_-]+[.]png")) {
            var resource = getClass().getResource("/iti/iwish/client/" + url);
            if (resource != null) {
                var photo = new Image(resource.toExternalForm(), 86, 86, true, true);
                if (!photo.isError()) image.setImage(photo);
            }
        }
        StackPane art = new StackPane(image); art.getStyleClass().add("home-gift-image");
        Label name = label(safe(gift.name(), "Gift"), "card-title"); name.setWrapText(true);
        Label recipient = label("For " + safe(gift.recipientName(), "friend"), "muted");
        BigDecimal funded = money(gift.fundedAmount()), target = money(gift.targetAmount());
        double progress = target.signum() > 0 ? funded.divide(target, 4, RoundingMode.HALF_UP).doubleValue() : 0;
        ProgressBar bar = new ProgressBar(Math.max(0, Math.min(1, progress))); bar.setMaxWidth(Double.MAX_VALUE);
        String currency = safe(gift.currency(), "EGP");
        Label amount = label(funded.toPlainString() + " / " + target.toPlainString() + " " + currency, "amount");
        Button friend = new Button("View friend"); friend.getStyleClass().add("home-text-button"); friend.setOnAction(e -> openFriends.run());
        VBox box = new VBox(9, art, name, recipient, bar, amount, friend); box.getStyleClass().add("home-gift");
        return box;
    }

    private Node activity(Home.Activity item) {
        Label text = label(safe(item.text(), "Gift activity"), ""); text.setWrapText(true);
        Label date = label(safe(item.createdAt(), ""), "muted");
        VBox copy = new VBox(3, text, date);
        Region spacer = new Region(); HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
        HBox row = new HBox(12, copy, spacer); row.getStyleClass().add("home-activity-row");
        if (item.giftId() != null && !item.giftId().isBlank()) {
            Button open = new Button("Open gift"); open.setOnAction(e -> openGift.accept(item.giftId())); row.getChildren().add(open);
        } else if ("GIFT_RECEIVED".equals(item.kind()) || "GIFT_COMPLETED".equals(item.kind())
                || "GIFT_FUNDED".equals(item.kind())) {
            Button open = new Button("Notifications"); open.setOnAction(e -> openNotifications.run()); row.getChildren().add(open);
        } else if ("FRIEND_ACCEPTED".equals(item.kind()) || "CONTRIBUTION".equals(item.kind())) {
            Button open = new Button("Friends"); open.setOnAction(e -> openFriends.run()); row.getChildren().add(open);
        } else if (item.kind() != null && item.kind().contains("MESSAGE")) {
            Button open = new Button("Messages"); open.setOnAction(e -> openMessages.run()); row.getChildren().add(open);
        }
        return row;
    }

    private void renderSearch(Home home, String query) {
        searchPanel.setVisible(!query.isBlank()); searchPanel.setManaged(!query.isBlank());
        searchResults.getChildren().clear();
        if (query.isBlank()) return;
        for (Home.SearchResult result : list(home.searchResults())) {
            Button button = new Button(safe(result.label(), "Result") + " · " + safe(result.detail(), ""));
            button.getStyleClass().add("home-search-result");
            button.setOnAction(e -> { if ("FRIEND".equals(result.kind())) openFriends.run(); else openWishlist.run(); });
            searchResults.getChildren().add(button);
        }
        if (searchResults.getChildren().isEmpty()) searchResults.getChildren().add(label("No matches found.", "muted"));
    }

    private void clearSearchResults() {
        searchResults.getChildren().clear();
        searchPanel.setVisible(false);
        searchPanel.setManaged(false);
    }

    @FXML private void showAllGifts() { allGifts = !allGifts; if (current != null) render(current); }
    private void openAllGifts() { allGifts = true; if (current != null) render(current); }
    @FXML private void toggleBirthdays() { birthdaysVisible = !birthdaysVisible; birthdayList.setVisible(birthdaysVisible); birthdayList.setManaged(birthdaysVisible); }
    private VBox empty(String text, String action, Runnable onAction) {
        Label message = label(text, "muted"); message.setWrapText(true);
        Button button = new Button(action); button.getStyleClass().add("home-text-button"); button.setOnAction(e -> onAction.run());
        VBox box = new VBox(8, message, button); box.getStyleClass().add("home-empty"); return box;
    }
    private static Label label(String text, String style) { Label label = new Label(text); if (!style.isEmpty()) label.getStyleClass().add(style); return label; }
    private static String safe(String value, String fallback) { return value == null || value.isBlank() ? fallback : value; }
    private static <T> List<T> list(List<T> items) { return items == null ? List.of() : items; }
    private static BigDecimal money(String value) { try { return new BigDecimal(value); } catch (RuntimeException error) { return BigDecimal.ZERO; } }
    private static String message(Throwable error) {
        while (error instanceof CompletionException && error.getCause() != null) error = error.getCause();
        return error instanceof ApiException || error instanceof IllegalArgumentException ? error.getMessage()
                : "Could not load your dashboard. Check the server connection and try again.";
    }
    @Override public void close() { closed = true; requestId++; if (pendingSearch != null) pendingSearch.cancel(false); searchTimer.shutdownNow(); }
}
