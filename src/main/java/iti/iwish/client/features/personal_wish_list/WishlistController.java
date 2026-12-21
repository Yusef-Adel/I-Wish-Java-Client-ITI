package iti.iwish.client.features.personal_wish_list;

import iti.iwish.client.common.http.ApiException;
import iti.iwish.client.features.catalog.CatalogApi;
import iti.iwish.client.features.catalog.CatalogApiException;
import iti.iwish.client.features.catalog.CatalogItem;
import iti.iwish.client.features.catalog.CatalogPage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

public final class WishlistController implements AutoCloseable {
    private static final int COLUMNS = 3;
    private static final int SEGMENTS = 5;
    private static final String[] SEGMENT_COLORS = {"segment-peach-20", "segment-peach-30", "segment-peach-40", "segment-coral", "segment-magenta"};
    private static final int NOTE_MAX = 500;
    private static final int PRIORITIES = 5;
    private static final int DEFAULT_PRIORITY = 0;
    private static final String[] CARD_SHAPES = {"wish-card-shape-a", "wish-card-shape-b", "wish-card-shape-c", "wish-card-shape-d"};

    private final WishlistApi api;
    private final CatalogApi catalogApi;
    private final String serverUrl;

    private boolean hasList;
    private boolean closed;
    private final List<Stage> dialogs = new ArrayList<>();
    private List<WishItem> wishes = new ArrayList<>();

    @FXML private Label wishCountLabel;
    @FXML private Button deleteListButton;
    @FXML private ToggleGroup wishFilterGroup;
    @FXML private ToggleButton filterAll;
    @FXML private ToggleButton filterWaiting;
    @FXML private ToggleButton filterChipping;
    @FXML private ToggleButton filterReady;
    @FXML private VBox wishLoadingState;
    @FXML private VBox wishErrorState;
    @FXML private Label wishErrorMessage;
    @FXML private GridPane wishGrid;
    @FXML private Label emptyWishState;

    public WishlistController(WishlistApi api, CatalogApi catalogApi, String serverUrl) {
        this.api = api;
        this.catalogApi = catalogApi;
        this.serverUrl = serverUrl;
    }

    @Override
    public void close() {
        closed = true;
        for (Stage dialog : new ArrayList<>(dialogs)) dialog.close();
    }

    private void ui(Runnable action) {
        Platform.runLater(() -> {
            if (!closed) action.run();
        });
    }

    @FXML
    private void initialize() {
        loadWishes();
    }

    @FXML
    private void handleRefreshWishes() {
        loadWishes();
    }

    private void loadWishes() {
        show(wishLoadingState, true);
        show(wishErrorState, false);

        api.getList()
                .thenApply(list -> true)
                .exceptionally(error -> {
                    if (status(error) == 404) return false;
                    throw rethrow(error);
                })
                .thenCompose(listExists -> {
                    hasList = listExists;
                    return listExists ? loadAllItems(null, new ArrayList<>()) : CompletableFuture.<List<WishItem>>completedFuture(new ArrayList<>());
                })
                .whenComplete((items, error) -> ui(() -> {
                    show(wishLoadingState, false);
                    if (error != null) {
                        wishErrorMessage.setText(message(error));
                        show(wishErrorState, true);
                        return;
                    }
                    wishes = items;
                    showWishes();
                }));
    }

    private CompletableFuture<List<WishItem>> loadAllItems(String afterId, List<WishItem> collected) {
        return api.listItems(afterId, 100).thenCompose(page -> {
            collected.addAll(page.items());
            return page.nextAfterId() == null ? CompletableFuture.completedFuture(collected) : loadAllItems(page.nextAfterId(), collected);
        });
    }

    @FXML
    private void handleFilterChanged() {
        if (wishFilterGroup.getSelectedToggle() == null) filterAll.setSelected(true);
        showWishes();
    }

    private void showWishes() {
        wishCountLabel.setText(wishes.size() == 1 ? "1 wish" : wishes.size() + " wishes");
        show(deleteListButton, hasList);

        Toggle filter = wishFilterGroup.getSelectedToggle();
        wishGrid.getChildren().clear();

        int shown = 0;
        for (WishItem wish : wishes) {
            if (!matches(wish, filter)) continue;
            Node card = buildCard(wish, shown);
            GridPane.setColumnIndex(card, shown % COLUMNS);
            GridPane.setRowIndex(card, shown / COLUMNS);
            wishGrid.getChildren().add(card);
            shown++;
        }

        emptyWishState.setText(wishes.isEmpty() ? "Your wishlist is empty. Make your first wish!" : "No wishes in this filter.");
        show(emptyWishState, shown == 0);
    }

    private boolean matches(WishItem wish, Toggle filter) {
        boolean funded = isFunded(wish);
        boolean partly = hasMoney(wish) && !funded;
        if (filter == filterWaiting) return !hasMoney(wish);
        if (filter == filterChipping) return partly;
        if (filter == filterReady) return funded;
        return true;
    }

    private Node buildCard(WishItem wish, int index) {
        Loaded card = load("wish-card.fxml");
        VBox root = (VBox) card.root();
        root.getStyleClass().add(CARD_SHAPES[index % CARD_SHAPES.length]);

        ((Label) card.get("wishTitle")).setText(wish.catalogItem().name());
        ((Label) card.get("wishPrice")).setText(wish.targetAmount() + " " + wish.currency());
        ((Label) card.get("progressLabel")).setText(wish.fundedAmount() + " of " + wish.targetAmount() + " " + wish.currency());

        String noteText = wish.note() == null ? "" : wish.note();
        Label noteLabel = card.get("wishNote");
        noteLabel.setText(noteText);
        show(noteLabel, !noteText.isBlank());

        showWishImage(card.get("wishImage"), card.get("wishImageBox"), wish, 96, isFunded(wish));
        showCardPriority(card.get("priorityBoxes"), wish);

        fillSegments(card.get("progressSegments"), wish);
        show(card.get("readyBadge"), isFunded(wish));
        show(card.get("lockedNotice"), hasMoney(wish));

        Button edit = card.get("editButton");
        Button delete = card.get("deleteButton");
        edit.setDisable(isFunded(wish));
        delete.setDisable(hasMoney(wish));
        edit.setOnAction(event -> handleEditWish(wish));
        delete.setOnAction(event -> handleDeleteWish(wish));
        return root;
    }

    private void showCardPriority(HBox box, WishItem wish) {
        showPriority(box, wish.priority(), 16, value -> {
            box.setDisable(true);
            api.updatePriority(wish.id(), value).whenComplete((updated, error) -> ui(() -> {
                if (error != null) {
                    box.setDisable(false);
                    showCardPriority(box, wish);
                    wishErrorMessage.setText(message(error));
                    show(wishErrorState, true);
                    return;
                }
                wishes.replaceAll(item -> item.id().equals(updated.id()) ? updated : item);
                showWishes();
            }));
        });
    }

    private void fillSegments(HBox box, WishItem wish) {
        int filled = (int) Math.floor(progress(wish) * SEGMENTS);
        if (hasMoney(wish) && filled == 0) filled = 1;

        for (int i = 0; i < SEGMENTS; i++) {
            Region segment = new Region();
            segment.getStyleClass().addAll("progress-segment", i < filled ? SEGMENT_COLORS[i] : "segment-empty");
            segment.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(segment, Priority.ALWAYS);
            box.getChildren().add(segment);
        }
    }

    @FXML
    private void handleAddWish() {
        Loaded dialog = load("add-wish-dialog.fxml");
        Stage stage = createDialogStage(dialog.root(), "Make a wish");

        GridPane grid = dialog.get("catalogGrid");
        TextField search = dialog.get("catalogSearchField");
        TextField note = dialog.get("noteField");
        Label catalogMessage = dialog.get("catalogMessage");
        Label message = dialog.get("dialogMessage");
        Button addButton = dialog.get("addButton");

        int[] priority = {DEFAULT_PRIORITY};
        showPriority(dialog.get("priorityBoxes"), DEFAULT_PRIORITY, 20, value -> priority[0] = value);

        List<CatalogItem> catalog = new ArrayList<>();
        CatalogItem[] selected = new CatalogItem[1];
        Runnable drawCatalog = () -> drawCatalog(grid, catalog, search.getText(), selected, catalogMessage);

        search.textProperty().addListener((o, old, text) -> drawCatalog.run());
        ((Button) dialog.get("closeButton")).setOnAction(event -> stage.close());
        ((Button) dialog.get("cancelButton")).setOnAction(event -> stage.close());

        addButton.setOnAction(event -> {
            if (selected[0] == null) {
                message.setText("Choose a gift from the catalog.");
                return;
            }
            if (note.getText() != null && note.getText().length() > NOTE_MAX) {
                message.setText("The note can have at most 500 characters.");
                return;
            }
            addButton.setDisable(true);
            message.setText("");

            ensureList().thenCompose(ignored -> api.addItem(selected[0].id(), note.getText(), priority[0]))
                    .whenComplete((added, error) -> ui(() -> {
                        if (error != null) {
                            message.setText(message(error));
                            addButton.setDisable(false);
                            return;
                        }
                        stage.close();
                        loadWishes();
                    }));
        });

        catalogMessage.setText("Loading the catalog...");
        loadCatalog(null, catalog).whenComplete((ignored, error) -> ui(() -> {
            if (error != null) catalogMessage.setText(message(error));
            else drawCatalog.run();
        }));

        stage.show();
        search.requestFocus();
    }

    private CompletableFuture<Void> ensureList() {
        if (hasList) return CompletableFuture.completedFuture(null);
        return api.createList("My wishes")
                .handle((list, error) -> {
                    if (error != null && status(error) != 409) throw rethrow(error);
                    hasList = true;
                    return null;
                });
    }

    private CompletableFuture<Void> loadCatalog(String afterId, List<CatalogItem> collected) {
        return catalogApi.getCatalog(serverUrl, afterId, 100).thenCompose((CatalogPage page) -> {
            collected.addAll(page.items());
            return page.nextAfterId() == null ? CompletableFuture.<Void>completedFuture(null) : loadCatalog(page.nextAfterId(), collected);
        });
    }

    private void drawCatalog(GridPane grid, List<CatalogItem> catalog, String searchText, CatalogItem[] selected, Label catalogMessage) {
        String text = searchText == null ? "" : searchText.strip().toLowerCase();
        grid.getChildren().clear();

        int shown = 0;
        for (CatalogItem item : catalog) {
            if (!item.name().toLowerCase().contains(text)) continue;
            Node tile = buildTile(item, grid, selected);
            GridPane.setColumnIndex(tile, shown % COLUMNS);
            GridPane.setRowIndex(tile, shown / COLUMNS);
            grid.getChildren().add(tile);
            shown++;
        }
        catalogMessage.setText(shown == 0 ? "No gifts found." : "");
    }

    private Node buildTile(CatalogItem item, GridPane grid, CatalogItem[] selected) {
        Loaded tile = load("catalog-tile.fxml");
        StackPane root = (StackPane) tile.root();

        ((Label) tile.get("tileName")).setText(item.name());
        ((Label) tile.get("tilePrice")).setText(item.price() + " " + item.currency());

        ImageView image = tile.get("tileImage");
        image.setPreserveRatio(true);
        Image photo = photo(item.imageUrl(), 80, true);
        image.setImage(photo != null ? photo : new Image(getClass().getResourceAsStream("gift-empty.png")));

        boolean isSelected = selected[0] != null && selected[0].id().equals(item.id());
        show(tile.get("checkBadge"), isSelected, false);
        if (isSelected) root.getStyleClass().add("catalog-tile-selected");

        root.setOnMouseClicked(event -> {
            selected[0] = item;
            for (Node other : grid.getChildren()) other.getStyleClass().remove("catalog-tile-selected");
            grid.getChildren().forEach(other -> other.lookup(".check-badge").setVisible(other == root));
            root.getStyleClass().add("catalog-tile-selected");
        });
        return root;
    }

    private void handleEditWish(WishItem wish) {
        Loaded dialog = load("edit-wish-dialog.fxml");
        Stage stage = createDialogStage(dialog.root(), "Edit wish");

        TextField note = dialog.get("noteField");
        Label message = dialog.get("dialogMessage");
        Button saveButton = dialog.get("saveButton");

        ((Label) dialog.get("wishTitle")).setText(wish.catalogItem().name());
        ((Label) dialog.get("wishPrice")).setText(wish.targetAmount() + " " + wish.currency());
        showWishImage(dialog.get("wishImage"), dialog.get("wishImageBox"), wish, 64, false);
        show(dialog.get("lockedNotice"), hasMoney(wish));
        note.setText(wish.note());

        int[] priority = {wish.priority()};
        showPriority(dialog.get("priorityBoxes"), wish.priority(), 20, value -> priority[0] = value);

        ((Button) dialog.get("closeButton")).setOnAction(event -> stage.close());
        ((Button) dialog.get("cancelButton")).setOnAction(event -> stage.close());

        saveButton.setOnAction(event -> {
            if (note.getText() != null && note.getText().length() > NOTE_MAX) {
                message.setText("The note can have at most 500 characters.");
                return;
            }
            saveButton.setDisable(true);
            api.updateItem(wish.id(), note.getText(), priority[0]).whenComplete((updated, error) -> ui(() -> {
                if (error != null) {
                    message.setText(message(error));
                    saveButton.setDisable(false);
                    return;
                }
                stage.close();
                loadWishes();
            }));
        });

        stage.show();
        note.requestFocus();
    }

    private void handleDeleteWish(WishItem wish) {
        confirm("Remove this wish?", "\"" + wish.catalogItem().name() + "\" will be removed from your wishlist.", "Remove", () -> api.removeItem(wish.id()));
    }

    @FXML
    private void handleDeleteList() {
        confirm("Delete your wishlist?", "All your wishes will be removed. You can make a new wishlist later.", "Delete list", api::deleteList);
    }

    private void confirm(String title, String text, String buttonText, java.util.function.Supplier<CompletableFuture<Void>> action) {
        Loaded dialog = load("confirm-dialog.fxml");
        Stage stage = createDialogStage(dialog.root(), title);

        Button confirmButton = dialog.get("confirmButton");
        Label message = dialog.get("dialogMessage");
        ((Label) dialog.get("confirmTitle")).setText(title);
        ((Label) dialog.get("confirmText")).setText(text);
        confirmButton.setText(buttonText);

        ((Button) dialog.get("closeButton")).setOnAction(event -> stage.close());
        ((Button) dialog.get("cancelButton")).setOnAction(event -> stage.close());

        confirmButton.setOnAction(event -> {
            confirmButton.setDisable(true);
            action.get().whenComplete((ignored, error) -> ui(() -> {
                if (error != null) {
                    message.setText(message(error));
                    confirmButton.setDisable(false);
                    return;
                }
                stage.close();
                loadWishes();
            }));
        });
        stage.show();
    }

    private record Loaded(Parent root, Map<String, Object> ids) {
        @SuppressWarnings("unchecked")
        <T> T get(String id) {
            return (T) ids.get(id);
        }
    }

    private Loaded load(String fxmlFile) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(fxmlFile));
            Parent root = loader.load();
            return new Loaded(root, loader.getNamespace());
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private Stage createDialogStage(Parent content, String title) {
        Stage stage = new Stage(StageStyle.TRANSPARENT);
        stage.initOwner(wishGrid.getScene().getWindow());
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle(title);
        dialogs.add(stage);
        stage.setOnHidden(event -> dialogs.remove(stage));

        StackPane wrapper = new StackPane(content);
        wrapper.setPadding(new Insets(20));
        wrapper.setStyle("-fx-background-color: transparent;");

        Scene scene = new Scene(wrapper);
        scene.setFill(Color.TRANSPARENT);
        scene.getStylesheets().add(getClass().getResource("/iti/iwish/client/features/friends/friends.css").toExternalForm());
        scene.getStylesheets().add(getClass().getResource("wishlist.css").toExternalForm());
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) stage.close();
        });
        stage.setScene(scene);
        return stage;
    }

    private Image photo(String url, double height, boolean keepRatio) {
        if (url == null || url.isBlank()) return null;
        if (url.matches("https?://.+")) return new Image(url, 0, height, keepRatio, true, true);
        if (!url.startsWith("features/catalog/")) return null;
        var stream = getClass().getResourceAsStream("/iti/iwish/client/" + url);
        return stream == null ? null : new Image(stream, 0, height, keepRatio, true);
    }

    private void showWishImage(ImageView image, StackPane box, WishItem wish, double height, boolean funded) {
        Image photo = photo(wish.catalogItem().imageUrl(), height, true);
        if (photo != null) {
            image.setPreserveRatio(true);
            image.setFitHeight(height);
            image.setImage(photo);
        } else {
            image.setPreserveRatio(true);
            image.setFitHeight(height * 0.6);
            image.setImage(new Image(getClass().getResourceAsStream(funded ? "gift-filled.png" : "gift-empty.png")));
        }
    }

    private void showPriority(HBox box, int value, double size, java.util.function.IntConsumer onPick) {
        box.getChildren().clear();
        for (int i = 1; i <= PRIORITIES; i++) {
            ImageView icon = new ImageView(new Image(getClass().getResourceAsStream(i <= value ? "gift-filled.png" : "gift-empty.png")));
            icon.setFitWidth(size);
            icon.setFitHeight(size);
            icon.setPreserveRatio(true);

            if (onPick == null) {
                box.getChildren().add(icon);
                continue;
            }
            Button button = new Button();
            button.setGraphic(icon);
            button.getStyleClass().add("priority-button");
            int picked = i == value ? 0 : i;
            button.setOnAction(event -> {
                onPick.accept(picked);
                showPriority(box, picked, size, onPick);
            });
            box.getChildren().add(button);
        }
    }

    private static boolean isFunded(WishItem wish) {
        return wish.status().equals("FUNDED");
    }

    private static boolean hasMoney(WishItem wish) {
        return new BigDecimal(wish.fundedAmount()).signum() > 0;
    }

    private static double progress(WishItem wish) {
        BigDecimal target = new BigDecimal(wish.targetAmount());
        if (target.signum() == 0) return 0;
        return new BigDecimal(wish.fundedAmount()).divide(target, 4, RoundingMode.HALF_UP).min(BigDecimal.ONE).doubleValue();
    }

    private static void show(Node node, boolean visible) {
        show(node, visible, true);
    }

    private static void show(Node node, boolean visible, boolean managed) {
        node.setVisible(visible);
        if (managed) node.setManaged(visible);
    }

    private static int status(Throwable error) {
        Throwable cause = cause(error);
        if (cause instanceof ApiException api) return api.status();
        if (cause instanceof CatalogApiException catalog) return catalog.getStatusCode();
        return 0;
    }

    private static String message(Throwable error) {
        Throwable cause = cause(error);
        if (cause instanceof ApiException || cause instanceof CatalogApiException) return cause.getMessage();
        return "Could not reach the server. Try again.";
    }

    private static Throwable cause(Throwable error) {
        while (error instanceof CompletionException && error.getCause() != null) error = error.getCause();
        return error;
    }

    private static CompletionException rethrow(Throwable error) {
        return error instanceof CompletionException wrapped ? wrapped : new CompletionException(error);
    }
}
