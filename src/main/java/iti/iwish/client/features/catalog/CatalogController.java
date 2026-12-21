/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package iti.iwish.client.features.catalog;

/**
 *
 * @author User
 */


import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;

import java.util.function.Consumer;

public class CatalogController implements AutoCloseable {

    @FXML
    private FlowPane itemsContainer;

    @FXML
    private Label statusLabel;

    @FXML
    private Button loadMoreButton;

    private final CatalogApi api;
    private final String serverUrl;
    private final Consumer<CatalogItem> onSelect;

    private String nextAfterId;

    private boolean loading;
    private boolean closed;

    private static final int PAGE_SIZE = 20;

    public CatalogController(
            CatalogApi api,
            String serverUrl,
            Consumer<CatalogItem> onSelect
    ) {
        this.api = api;
        this.serverUrl = serverUrl;
        this.onSelect = onSelect;
    }

    @FXML
    private void initialize() {
        loadFirstPage();
    }

    @FXML
    private void refresh() {
        loadFirstPage();
    }

    @FXML
    private void loadMore() {
        if (nextAfterId != null) {
            loadPage(nextAfterId);
        }
    }

    private void loadFirstPage() {

        if (loading || closed) {
            return;
        }

        itemsContainer.getChildren().clear();
        nextAfterId = null;

        loadPage(null);
    }

    private void loadPage(String afterId) {

        if (loading || closed) {
            return;
        }

        loading = true;

        statusLabel.setText("Loading catalog...");

        loadMoreButton.setDisable(true);

        api.getCatalog(
                serverUrl,
                afterId,
                PAGE_SIZE
        ).whenComplete((page, error) ->

                Platform.runLater(() -> {

                    if (closed) {
                        return;
                    }

                    loading = false;
                    loadMoreButton.setDisable(false);

                    if (error != null) {

                        statusLabel.setText(
                                "Unable to load the catalog. "
                                + "Check your connection and retry."
                        );

                        return;
                    }

                    for (CatalogItem item : page.items()) {
                        itemsContainer.getChildren().add(
                                createCard(item)
                        );
                    }

                    nextAfterId = page.nextAfterId();

                    boolean hasMore = nextAfterId != null;

                    loadMoreButton.setVisible(hasMore);
                    loadMoreButton.setManaged(hasMore);

                    if (itemsContainer.getChildren().isEmpty()) {

                        statusLabel.setText(
                                "No catalog products are currently available."
                        );

                    } else {

                        statusLabel.setText(
                                "Catalog products loaded successfully."
                        );
                    }
                })
        );
    }

    private VBox createCard(CatalogItem item) {

        VBox card = new VBox(12);

        card.getStyleClass().add("catalog-card");

        Label name = new Label(item.name());
        name.getStyleClass().add("product-name");
        name.setWrapText(true);

        Label description = new Label(
                item.description()
        );

        description.getStyleClass().add(
                "product-description"
        );

        description.setWrapText(true);

        Label price = new Label(
                item.price() + " " + item.currency()
        );

        price.getStyleClass().add("product-price");

        card.getChildren().addAll(
                name,
                description,
                price
        );

        if (onSelect != null) {

            Button selectButton =
                    new Button("Select for wishlist");

            selectButton.getStyleClass().add("primary");

            selectButton.setMaxWidth(Double.MAX_VALUE);

            selectButton.setOnAction(event ->
                    onSelect.accept(item)
            );

            card.getChildren().add(selectButton);
        }

        return card;
    }

    @Override
    public void close() {
        closed = true;
    }
}
