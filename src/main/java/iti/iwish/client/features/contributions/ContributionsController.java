package iti.iwish.client.features.contributions;

import iti.iwish.client.common.components.Avatar;
import iti.iwish.client.common.components.StateView;
import iti.iwish.client.common.http.ApiException;
import iti.iwish.client.common.styles.AppTheme;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

/** Browse an accepted friend's active wishlist and chip in toward their wishes (F05 / F07). */
public final class ContributionsController implements AutoCloseable {
    private static final String[] CARD_SHAPES = {
        "wish-card-shape-a", "wish-card-shape-b", "wish-card-shape-c", "wish-card-shape-d"
    };

    @FXML private Avatar friendAvatar;
    @FXML private Label friendName;
    @FXML private Label friendHandle;
    @FXML private Label wishlistTitle;
    @FXML private Button refreshButton;
    @FXML private HBox banner;
    @FXML private Label bannerText;
    @FXML private Button bannerAction;
    @FXML private StateView stateView;
    @FXML private FlowPane itemsGrid;
    @FXML private Button loadMoreButton;

    private final ContributionsApi api;
    private final String friendUserId;
    private final String displayName;
    private final String username;
    private final Runnable onBack;
    private final Runnable onOpenNotifications;
    private final Consumer<String> onSecretChat;
    private final List<Contribution.FriendWishItem> items = new ArrayList<>();

    private String nextAfterId;
    private long requestToken;
    private long sessionRevision;
    private boolean closed;

    public ContributionsController(
            ContributionsApi api,
            String friendUserId,
            String displayName,
            String username,
            Runnable onBack,
            Runnable onOpenNotifications
    ) {
        this(api, friendUserId, displayName, username, onBack, onOpenNotifications, wishItemId -> {});
    }

    /** @param onSecretChat opens the secret group chat of a wish, given its item ID (F11) */
    public ContributionsController(
            ContributionsApi api,
            String friendUserId,
            String displayName,
            String username,
            Runnable onBack,
            Runnable onOpenNotifications,
            Consumer<String> onSecretChat
    ) {
        this.api = api;
        this.friendUserId = friendUserId;
        this.displayName = displayName;
        this.username = username;
        this.onBack = onBack;
        this.onOpenNotifications = onOpenNotifications;
        this.onSecretChat = Objects.requireNonNull(onSecretChat);
    }

    @FXML
    private void initialize() {
        sessionRevision = api.revision();
        friendAvatar.setSize(48);
        friendAvatar.setPerson(displayName, username);
        friendName.setText(displayName + "'s wishes");
        friendHandle.setText("@" + username);
        wishlistTitle.setText("Friend wishlist");
        bannerAction.setOnAction(event -> onOpenNotifications.run());
        hideBanner();
        reload();
    }

    @FXML private void back() { onBack.run(); }

    @FXML private void refresh() { reload(); }

    @FXML private void dismissBanner() { hideBanner(); }

    @FXML
    private void loadMore() {
        if (nextAfterId != null) fetchItems(nextAfterId, true, ++requestToken);
    }

    private void reload() {
        if (closed) return;
        long token = ++requestToken;
        nextAfterId = null;
        items.clear();
        itemsGrid.getChildren().clear();
        loadMoreButton.setVisible(false);
        loadMoreButton.setManaged(false);
        refreshButton.setDisable(true);
        stateView.showLoading("Loading " + firstName(displayName) + "'s wishlist…");

        try {
            api.getFriendWishlist(friendUserId).whenComplete((list, error) -> Platform.runLater(() -> {
                if (stale(token)) return;
                if (error != null) {
                    Throwable cause = unwrap(error);
                    if (cause instanceof CancellationException) return;
                    refreshButton.setDisable(false);
                    if (cause instanceof ApiException apiError && apiError.status() == 404) {
                        wishlistTitle.setText("No list yet");
                        stateView.showEmpty(
                                firstName(displayName) + " hasn't started a wish list yet",
                                "Check back once they add a wish.");
                        return;
                    }
                    stateView.showError(friendlyError(cause), this::reload);
                    return;
                }
                wishlistTitle.setText(list.title());
                fetchItems(null, false, token);
            }));
        } catch (RuntimeException error) {
            refreshButton.setDisable(false);
            stateView.showError(friendlyError(error), this::reload);
        }
    }

    private void fetchItems(String afterId, boolean append, long token) {
        if (append) {
            loadMoreButton.setDisable(true);
            loadMoreButton.setText("Loading…");
        }
        try {
            api.listFriendWishItems(friendUserId, afterId).whenComplete((page, error) -> Platform.runLater(() -> {
                if (stale(token)) return;
                refreshButton.setDisable(false);
                loadMoreButton.setDisable(false);
                loadMoreButton.setText("Load more");
                if (error != null) {
                    Throwable cause = unwrap(error);
                    if (cause instanceof CancellationException) return;
                    if (!append) {
                        stateView.showError(friendlyError(cause), this::reload);
                    } else {
                        showBanner(friendlyError(cause), false, false);
                    }
                    return;
                }
                if (!append) items.clear();
                items.addAll(page.items());
                nextAfterId = page.nextAfterId();
                renderItems();
                loadMoreButton.setVisible(nextAfterId != null);
                loadMoreButton.setManaged(nextAfterId != null);
            }));
        } catch (RuntimeException error) {
            refreshButton.setDisable(false);
            loadMoreButton.setDisable(false);
            loadMoreButton.setText("Load more");
            if (!append) stateView.showError(friendlyError(error), this::reload);
            else showBanner(friendlyError(error), false, false);
        }
    }

    private void renderItems() {
        itemsGrid.getChildren().clear();
        if (items.isEmpty()) {
            stateView.showEmpty(
                    "No active wishes right now",
                    "Every wish here is either funded or waiting to be added.");
            return;
        }
        stateView.hide();
        for (int i = 0; i < items.size(); i++) {
            itemsGrid.getChildren().add(buildCard(items.get(i), i));
        }
    }

    private Parent buildCard(Contribution.FriendWishItem item, int index) {
        VBox card = new VBox(12);
        card.getStyleClass().addAll("wish-card", "contrib-card", CARD_SHAPES[index % CARD_SHAPES.length]);
        card.setPrefWidth(292);
        card.setMinWidth(260);
        card.setMaxWidth(320);

        StackPane imageBox = new StackPane();
        imageBox.getStyleClass().add("contrib-image-box");
        imageBox.setMinHeight(112);
        imageBox.setPrefHeight(112);
        imageBox.setMaxHeight(112);

        Image image = loadCatalogImage(item.catalogItem().imageUrl());
        if (image != null) {
            ImageView view = new ImageView(image);
            view.setFitHeight(92);
            view.setFitWidth(180);
            view.setPreserveRatio(true);
            imageBox.getChildren().add(view);
        } else {
            Label placeholder = new Label("Gift");
            placeholder.getStyleClass().addAll("badge", "attention");
            imageBox.getChildren().add(placeholder);
        }

        if (item.priority() > 0) {
            Label priorityBadge = new Label("Priority " + item.priority() + "/5");
            priorityBadge.getStyleClass().addAll("badge", "contrib-priority-badge");
            StackPane.setAlignment(priorityBadge, Pos.TOP_RIGHT);
            StackPane.setMargin(priorityBadge, new javafx.geometry.Insets(8, 8, 0, 0));
            imageBox.getChildren().add(priorityBadge);
        }

        HBox titleRow = new HBox(8);
        titleRow.setAlignment(Pos.TOP_LEFT);
        Label title = new Label(item.catalogItem().name());
        title.getStyleClass().add("card-title");
        title.setWrapText(true);
        HBox.setHgrow(title, Priority.ALWAYS);
        Label target = new Label(formatMoney(item.targetAmount(), item.currency()));
        target.getStyleClass().addAll("amount", "contrib-target");
        target.setMinWidth(Region.USE_PREF_SIZE);
        titleRow.getChildren().addAll(title, target);

        card.getChildren().addAll(imageBox, titleRow);

        if (item.note() != null && !item.note().isBlank()) {
            Label note = new Label(item.note());
            note.getStyleClass().addAll("muted", "contrib-note");
            note.setWrapText(true);
            card.getChildren().add(note);
        }

        BigDecimal targetVal = parseMoney(item.targetAmount());
        BigDecimal fundedVal = parseMoney(item.fundedAmount());
        BigDecimal remainingVal = parseMoney(item.remainingAmount());
        double progress = targetVal.signum() > 0
                ? fundedVal.divide(targetVal, 4, RoundingMode.HALF_UP).doubleValue()
                : 0.0;

        ProgressBar bar = new ProgressBar(Math.max(0.0, Math.min(1.0, progress)));
        bar.setMaxWidth(Double.MAX_VALUE);

        HBox amountsRow = new HBox(8);
        amountsRow.setAlignment(Pos.CENTER_LEFT);
        Label fundedLabel = new Label(formatMoney(item.fundedAmount(), item.currency()) + " funded");
        fundedLabel.getStyleClass().addAll("amount", "muted", "contrib-meta");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label remainingLabel = new Label(formatMoney(item.remainingAmount(), item.currency()) + " left");
        remainingLabel.getStyleClass().addAll("amount", "contrib-remaining");
        amountsRow.getChildren().addAll(fundedLabel, spacer, remainingLabel);

        Button contributeButton = new Button("Contribute");
        contributeButton.getStyleClass().addAll("button", "primary");
        contributeButton.setMaxWidth(Double.MAX_VALUE);
        boolean canFund = remainingVal.signum() > 0 && "ACTIVE".equals(item.status());
        contributeButton.setDisable(!canFund);
        contributeButton.setOnAction(event -> openContributeDialog(item));

        Button secretChatButton = new Button("Secret chat");
        secretChatButton.getStyleClass().addAll("button", "contrib-secret-chat");
        secretChatButton.setMaxWidth(Double.MAX_VALUE);
        secretChatButton.setAccessibleText("Secret chat about " + item.catalogItem().name() + ", hidden from " + displayName);
        secretChatButton.setOnAction(event -> onSecretChat.accept(item.id()));

        card.getChildren().addAll(bar, amountsRow, contributeButton, secretChatButton);
        return card;
    }

    private void openContributeDialog(Contribution.FriendWishItem item) {
        try {
            FXMLLoader loader = new FXMLLoader(
                    Objects.requireNonNull(getClass().getResource("contribute-dialog.fxml")));
            Parent content = loader.load();
            var ns = loader.getNamespace();

            Label itemName = (Label) ns.get("itemName");
            Label itemSubtitle = (Label) ns.get("itemSubtitle");
            Label fundedText = (Label) ns.get("fundedText");
            Label remainingText = (Label) ns.get("remainingText");
            ProgressBar previewBar = (ProgressBar) ns.get("previewBar");
            TextField amountField = (TextField) ns.get("amountField");
            Button q25 = (Button) ns.get("quarterButton");
            Button q50 = (Button) ns.get("halfButton");
            Button qFull = (Button) ns.get("fullButton");
            Label feedback = (Label) ns.get("feedback");
            Button closeButton = (Button) ns.get("closeButton");
            Button cancelButton = (Button) ns.get("cancelButton");
            Button submitButton = (Button) ns.get("submitButton");

            BigDecimal target = parseMoney(item.targetAmount());
            BigDecimal funded = parseMoney(item.fundedAmount());
            BigDecimal remaining = parseMoney(item.remainingAmount());
            String currency = item.currency() == null ? "EGP" : item.currency();

            itemName.setText(item.catalogItem().name());
            itemSubtitle.setText("For " + displayName + " · Target " + formatMoney(item.targetAmount(), currency));
            fundedText.setText(formatMoney(item.fundedAmount(), currency) + " funded");
            remainingText.setText(formatMoney(item.remainingAmount(), currency) + " remaining");

            Runnable updatePreview = () -> {
                BigDecimal typed = tryParsePositive(amountField.getText());
                BigDecimal total = funded.add(typed == null ? BigDecimal.ZERO : typed);
                double ratio = target.signum() > 0
                        ? total.divide(target, 4, RoundingMode.HALF_UP).doubleValue()
                        : 0.0;
                previewBar.setProgress(Math.max(0.0, Math.min(1.0, ratio)));
            };
            updatePreview.run();
            amountField.textProperty().addListener((obs, oldVal, newVal) -> {
                feedback.setText("");
                updatePreview.run();
            });

            q25.setOnAction(e -> amountField.setText(scaleQuarter(remaining, new BigDecimal("0.25"))));
            q50.setOnAction(e -> amountField.setText(scaleQuarter(remaining, new BigDecimal("0.50"))));
            qFull.setOnAction(e -> amountField.setText(remaining.setScale(2, RoundingMode.HALF_UP).toPlainString()));

            Stage dialog = new Stage(StageStyle.TRANSPARENT);
            dialog.initModality(Modality.APPLICATION_MODAL);
            if (itemsGrid.getScene() != null && itemsGrid.getScene().getWindow() != null) {
                dialog.initOwner(itemsGrid.getScene().getWindow());
            }
            dialog.setTitle("Contribute to " + item.catalogItem().name());
            Scene scene = new Scene(content);
            scene.setFill(Color.TRANSPARENT);
            AppTheme.apply(scene);
            String componentsCss = Objects.requireNonNull(
                    getClass().getResource("/iti/iwish/client/common/components/components.css")).toExternalForm();
            String localCss = Objects.requireNonNull(getClass().getResource("contributions.css")).toExternalForm();
            scene.getStylesheets().addAll(componentsCss, localCss);
            dialog.setScene(scene);

            // Reuse the same idempotency key when retrying the exact same amount after a failure.
            String[] lastKey = new String[1];
            String[] lastAmount = new String[1];

            closeButton.setOnAction(e -> dialog.close());
            cancelButton.setOnAction(e -> dialog.close());

            Runnable submit = () -> {
                BigDecimal amount = validateAmount(amountField.getText(), remaining, currency, feedback);
                if (amount == null) return;
                String normalized = amount.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
                if (!normalized.equals(lastAmount[0])) {
                    lastAmount[0] = normalized;
                    lastKey[0] = UUID.randomUUID().toString();
                }
                submitButton.setDisable(true);
                cancelButton.setDisable(true);
                closeButton.setDisable(true);
                amountField.setDisable(true);
                submitButton.setText("Sending…");
                feedback.setText("");

                long token = requestToken;
                try {
                    api.contribute(
                            List.of(new Contribution.AllocationRequest(item.id(), normalized)),
                            lastKey[0]
                    ).whenComplete((receipt, error) -> Platform.runLater(() -> {
                        if (closed || sessionRevision != api.revision()) {
                            dialog.close();
                            return;
                        }
                        if (error != null) {
                            Throwable cause = unwrap(error);
                            submitButton.setDisable(false);
                            cancelButton.setDisable(false);
                            closeButton.setDisable(false);
                            amountField.setDisable(false);
                            submitButton.setText("Send contribution");
                            feedback.setText(friendlyError(cause));
                            return;
                        }
                        dialog.close();
                        if (token != requestToken) return;
                        boolean completed = receipt.completedWishItemIds().contains(item.id());
                        if (completed) {
                            showBanner(
                                    "Gift funded! " + item.catalogItem().name() + " reached 100%. "
                                            + "Everyone has been notified — open Notifications to unwrap it.",
                                    true,
                                    true);
                        } else {
                            showBanner(
                                    "Chipped in " + formatMoney(normalized, currency)
                                            + " toward " + item.catalogItem().name()
                                            + " (Receipt #" + receipt.id() + ").",
                                    true,
                                    false);
                        }
                        reload();
                    }));
                } catch (RuntimeException error) {
                    submitButton.setDisable(false);
                    cancelButton.setDisable(false);
                    closeButton.setDisable(false);
                    amountField.setDisable(false);
                    submitButton.setText("Send contribution");
                    feedback.setText(friendlyError(error));
                }
            };

            submitButton.setOnAction(e -> submit.run());
            amountField.setOnAction(e -> submit.run());
            dialog.show();
            amountField.requestFocus();
        } catch (IOException | RuntimeException error) {
            showBanner("Could not open the contribution dialog. Please try again.", false, false);
        }
    }

    private BigDecimal validateAmount(String raw, BigDecimal remaining, String currency, Label feedback) {
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.isEmpty()) {
            feedback.setText("Enter an amount to contribute.");
            return null;
        }
        BigDecimal parsed;
        try {
            parsed = new BigDecimal(trimmed);
        } catch (NumberFormatException bad) {
            feedback.setText("Enter a valid number (for example 100 or 125.50).");
            return null;
        }
        if (parsed.scale() > 2) {
            feedback.setText("Use at most 2 decimal places.");
            return null;
        }
        if (parsed.signum() <= 0) {
            feedback.setText("Amount must be greater than 0.00.");
            return null;
        }
        BigDecimal scaled = parsed.setScale(2, RoundingMode.UNNECESSARY);
        if (scaled.compareTo(remaining) > 0) {
            feedback.setText("You can contribute up to " + formatMoney(remaining.toPlainString(), currency) + ".");
            return null;
        }
        return scaled;
    }

    private void showBanner(String message, boolean success, boolean showNotificationsButton) {
        banner.getStyleClass().removeAll("contrib-banner-success", "contrib-banner-error");
        banner.getStyleClass().add(success ? "contrib-banner-success" : "contrib-banner-error");
        bannerText.setText(message);
        bannerAction.setVisible(showNotificationsButton);
        bannerAction.setManaged(showNotificationsButton);
        banner.setVisible(true);
        banner.setManaged(true);
    }

    private void hideBanner() {
        banner.setVisible(false);
        banner.setManaged(false);
    }

    private boolean stale(long token) {
        return closed || token != requestToken || sessionRevision != api.revision();
    }

    private static BigDecimal parseMoney(String value) {
        if (value == null || value.isBlank()) return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        try {
            return new BigDecimal(value).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException bad) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
    }

    private static BigDecimal tryParsePositive(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            BigDecimal value = new BigDecimal(raw.trim());
            return value.signum() > 0 ? value : null;
        } catch (NumberFormatException bad) {
            return null;
        }
    }

    private static String scaleQuarter(BigDecimal remaining, BigDecimal fraction) {
        BigDecimal value = remaining.multiply(fraction).setScale(2, RoundingMode.HALF_UP);
        if (value.signum() <= 0) value = remaining.min(new BigDecimal("1.00"));
        return value.toPlainString();
    }

    private static String formatMoney(String amount, String currency) {
        String code = (currency == null || currency.isBlank()) ? "EGP" : currency;
        return parseMoney(amount).toPlainString() + " " + code;
    }

    private static Image loadCatalogImage(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) return null;
        if (!imageUrl.startsWith("features/catalog/") || imageUrl.contains("..")) return null;
        URL resource = ContributionsController.class.getResource("/iti/iwish/client/" + imageUrl);
        if (resource == null) return null;
        return new Image(resource.toExternalForm(), 180, 92, true, true, true);
    }

    private static String firstName(String name) {
        if (name == null || name.isBlank()) return "Your friend";
        return name.trim().split("\\s+")[0];
    }

    private static Throwable unwrap(Throwable error) {
        if (error instanceof CompletionException && error.getCause() != null) return error.getCause();
        return error;
    }

    private static String friendlyError(Throwable error) {
        if (error instanceof ApiException apiError) {
            return switch (apiError.code()) {
                case "OVERFUNDED" -> "Someone already contributed! Refresh to see the updated remaining amount.";
                case "WISH_LOCKED", "WISH_ITEM_UNAVAILABLE" -> "This wish is no longer accepting contributions.";
                case "WISHLIST_UNAVAILABLE" -> "This wish list is no longer available.";
                case "IDEMPOTENCY_CONFLICT" -> "This contribution conflicted with an earlier attempt. Try again.";
                case "FORBIDDEN" -> "You must be accepted friends to view or contribute to this wish list.";
                default -> apiError.getMessage();
            };
        }
        return "Could not reach the server. Check your connection and try again.";
    }

    @Override
    public void close() {
        closed = true;
        requestToken++;
    }
}
