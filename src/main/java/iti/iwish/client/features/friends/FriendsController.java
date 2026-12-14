package iti.iwish.client.features.friends;

import iti.iwish.client.features.accounts.AccountsApi;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletableFuture;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

public final class FriendsController {

    @FXML private TextField friendSearchField;
    @FXML private Label requestCount;
    @FXML private VBox incomingRequests;
    @FXML private Label noRequestsMessage;
    @FXML private Label friendsCount;
    @FXML private GridPane friendsGrid;
    @FXML private Label emptyFriendsState;
    @FXML private VBox loadingState;
    @FXML private VBox errorState;
    @FXML private Label errorMessage;

    private final FriendsApi friendsApi;
    private final FriendRequestsApi friendRequestsApi;
    private final AccountsApi accountsApi;

    private final List<Friend> allFriends = new ArrayList<>();
    private final List<Friendship> allIncomingRequests = new ArrayList<>();

    public FriendsController(
            FriendsApi friendsApi,
            FriendRequestsApi friendRequestsApi,
            AccountsApi accountsApi
    ) {
        this.friendsApi = friendsApi;
        this.friendRequestsApi = friendRequestsApi;
        this.accountsApi = accountsApi;
    }

    @FXML
    private void initialize() {
        loadScreenData();
    }

    @FXML
    private void handleRefresh() {
        loadScreenData();
    }

    @FXML
    private void handleSearch() {
        String searchText = friendSearchField.getText().trim().toLowerCase();

        List<Friend> filteredFriends = allFriends.stream()
                .filter(friend ->
                        friend.friend().displayName().toLowerCase().contains(searchText)
                        || friend.friend().username().toLowerCase().contains(searchText))
                .toList();

        displayFriends(filteredFriends);
    }

    @FXML
    private void handleAddFriend() {
        Dialog<String> dialog = new Dialog<>();

        dialog.setTitle("Add a friend");
        dialog.initOwner(friendSearchField.getScene().getWindow());

        DialogPane pane = dialog.getDialogPane();
        pane.getStylesheets().add(
                getClass().getResource("friends.css").toExternalForm()
        );
        pane.getStyleClass().add("iwish-dialog");
        pane.setHeaderText(null);
        pane.setGraphic(null);

        Label title = new Label("Add a friend");
        title.getStyleClass().add("dialog-title");

        Label description = new Label(
                "Find someone to share your wishes with."
        );
        description.getStyleClass().add("dialog-description");

        TextField usernameField = new TextField();
        usernameField.setPromptText("Enter username");
        usernameField.getStyleClass().add("search-field");

        VBox content = new VBox(12, title, description, usernameField);
        content.getStyleClass().add("dialog-content");

        ButtonType addButton = new ButtonType(
                "Add friend", ButtonBar.ButtonData.OK_DONE
        );
        ButtonType cancelButton = new ButtonType(
                "Cancel", ButtonBar.ButtonData.CANCEL_CLOSE
        );

        pane.getButtonTypes().addAll(addButton, cancelButton);
        pane.setContent(content);

        pane.lookupButton(addButton).getStyleClass().add("dialog-primary-button");
        pane.lookupButton(cancelButton).getStyleClass().add("dialog-cancel-button");

        dialog.setResultConverter(button ->
                button == addButton ? usernameField.getText() : null
        );

        dialog.showAndWait().ifPresent(this::searchUser);
    }

    private void searchUser(String username) {
        String cleanUsername = username.trim();

        if (cleanUsername.isEmpty()) {
            showMessage("Please enter a username.");
            return;
        }

        accountsApi.search(cleanUsername).whenComplete((users, error) ->
                Platform.runLater(() -> {
                    if (error != null) {
                        showError(error);
                        return;
                    }

                    if (users.isEmpty()) {
                        showMessage("No user found with this username.");
                        return;
                    }

                    var user = users.get(0);

                    boolean alreadyFriend = allFriends.stream()
                            .anyMatch(friend ->
                                    friend.friend().id().equals(user.id()));

                    if (alreadyFriend) {
                        showMessage("You are already friends with this user.");
                        return;
                    }

                    if (showStyledConfirmation(
                            "Send friend request",
                            "Send a friend request to " + user.displayName()
                                    + " (@" + user.username() + ")?",
                            "Send request",
                            "dialog-primary-button"
                    )) {
                        sendRequest(user.id());
                    }
                })
        );
    }

    private void sendRequest(String userId) {
        friendsApi.sendFriendRequest(userId).whenComplete((result, error) ->
                Platform.runLater(() -> {
                    if (error != null) {
                        showError(error);
                        return;
                    }

                    showMessage("Friend request sent successfully.");
                })
        );
    }

    private void loadScreenData() {
        if (Boolean.getBoolean("iwish.uiPreview")) {
            allFriends.clear();

            allFriends.addAll(List.of(
                    new Friend("f1", new Friend.FriendUser("2", "maya", "Maya Hassan")),
                    new Friend("f2", new Friend.FriendUser("3", "sara", "Sara Ahmed")),
                    new Friend("f3", new Friend.FriendUser("4", "nour", "Nour Ali")),
                    new Friend("f4", new Friend.FriendUser("5", "laila", "Laila Omar")),
                    new Friend("f5", new Friend.FriendUser("6", "jana", "Jana Mostafa"))
            ));

            Friend.FriendUser currentUser =
                    new Friend.FriendUser("1", "preview_user", "Ruqayya");

            allIncomingRequests.clear();

            allIncomingRequests.addAll(List.of(
                    new Friendship(
                            "r1",
                            new Friend.FriendUser("7", "malak", "Malak Ibrahim"),
                            currentUser,
                            "PENDING"
                    ),
                    new Friendship(
                            "r2",
                            new Friend.FriendUser("8", "farida", "Farida Mohamed"),
                            currentUser,
                            "PENDING"
                    )
            ));

            friendsCount.setText(String.valueOf(allFriends.size()));
            requestCount.setText(String.valueOf(allIncomingRequests.size()));

            displayFriends(allFriends);
            displayIncomingRequests();
            showContent();
            return;
        }

        showLoading();

        CompletableFuture<List<Friend>> friendsFuture =
                friendsApi.listFriends();

        CompletableFuture<List<Friendship>> requestsFuture =
                friendRequestsApi.listIncomingRequests();

        CompletableFuture.allOf(friendsFuture, requestsFuture)
                .whenComplete((result, error) ->
                        Platform.runLater(() -> {
                            if (error != null) {
                                showError(error);
                                return;
                            }

                            allFriends.clear();
                            allFriends.addAll(friendsFuture.join());

                            allIncomingRequests.clear();
                            allIncomingRequests.addAll(requestsFuture.join());

                            friendsCount.setText(String.valueOf(allFriends.size()));
                            requestCount.setText(String.valueOf(allIncomingRequests.size()));

                            displayFriends(allFriends);
                            displayIncomingRequests();

                            showContent();
                        })
                );
    }

    private void displayIncomingRequests() {
        incomingRequests.getChildren().clear();

        boolean hasRequests = !allIncomingRequests.isEmpty();

        incomingRequests.setVisible(hasRequests);
        incomingRequests.setManaged(hasRequests);

        noRequestsMessage.setVisible(!hasRequests);
        noRequestsMessage.setManaged(!hasRequests);

        for (Friendship request : allIncomingRequests) {
            incomingRequests.getChildren().add(createRequestCard(request));
        }
    }

    private VBox createRequestCard(Friendship request) {
        Label name = new Label(request.requester().displayName());
        name.getStyleClass().add("request-name");

        Label username = new Label(
                "@" + request.requester().username());
        username.getStyleClass().add("request-description");

        Button acceptButton = new Button("Accept");
        acceptButton.getStyleClass().add("accept-button");
        acceptButton.setOnAction(event -> acceptRequest(request));

        Button declineButton = new Button("Decline");
        declineButton.getStyleClass().add("decline-button");
        declineButton.setOnAction(event -> declineRequest(request));

        VBox details = new VBox(4, name, username);
        HBox actions = new HBox(8, acceptButton, declineButton);

        VBox card = new VBox(10, details, actions);
        card.getStyleClass().add("request-card");
        card.setPadding(new Insets(14));

        return card;
    }

    private void acceptRequest(Friendship request) {
        friendRequestsApi.acceptRequest(request.id())
                .whenComplete((result, error) ->
                        Platform.runLater(() -> {
                            if (error != null) {
                                showError(error);
                                return;
                            }

                            showMessage("Friend request accepted.");
                            loadScreenData();
                        })
                );
    }

    private void declineRequest(Friendship request) {
        friendRequestsApi.declineRequest(request.id())
                .whenComplete((result, error) ->
                        Platform.runLater(() -> {
                            if (error != null) {
                                showError(error);
                                return;
                            }

                            showMessage("Friend request declined.");
                            loadScreenData();
                        })
                );
    }

    private void displayFriends(List<Friend> friends) {
        friendsGrid.getChildren().clear();

        int column = 0;
        int row = 0;

        for (Friend friend : friends) {
            VBox card = createFriendCard(friend);
            friendsGrid.add(card, column, row);

            column++;

            if (column == 4) {
                column = 0;
                row++;
            }
        }

        boolean hasFriends = !friends.isEmpty();

        friendsGrid.setVisible(hasFriends);
        friendsGrid.setManaged(hasFriends);

        emptyFriendsState.setVisible(!hasFriends && allFriends.isEmpty());
        emptyFriendsState.setManaged(!hasFriends && allFriends.isEmpty());
    }

    private VBox createFriendCard(Friend friend) {
        Label avatar = new Label(
                getInitials(friend.friend().displayName()));

        avatar.getStyleClass().addAll("avatar", "avatar-violet");

        Label name = new Label(friend.friend().displayName());
        name.getStyleClass().add("friend-name");

        Label username = new Label(
                "@" + friend.friend().username());
        username.getStyleClass().add("friend-birthday");

        Button removeButton = new Button("Remove");
        removeButton.getStyleClass().add("remove-button");
        removeButton.setOnAction(event -> confirmRemove(friend));

        VBox details = new VBox(4, name, username);
        HBox top = new HBox(10, avatar, details);

        VBox card = new VBox(12, top, removeButton);
        card.getStyleClass().add("friend-card");
        card.setPadding(new Insets(14));

        return card;
    }

    private void confirmRemove(Friend friend) {
        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("remove-friend-dialog.fxml")
            );

            Parent dialogContent = loader.load();

            Label friendName = (Label) loader.getNamespace()
                    .get("removeFriendName");

            Label removeMessage = (Label) loader.getNamespace()
                    .get("removeMessage");

            Button cancelButton = (Button) loader.getNamespace()
                    .get("cancelRemoveButton");

            Button confirmButton = (Button) loader.getNamespace()
                    .get("confirmRemoveButton");

            friendName.setText(friend.friend().displayName());
            removeMessage.setText("");

            Stage dialog = new Stage();
            dialog.initOwner(friendSearchField.getScene().getWindow());
            dialog.initModality(Modality.WINDOW_MODAL);
            dialog.setTitle("Remove friend");
            dialog.setResizable(false);

            Scene scene = new Scene(dialogContent);
            scene.getStylesheets().add(
                    getClass().getResource("friends.css").toExternalForm()
            );

            dialog.setScene(scene);

            cancelButton.setOnAction(event -> dialog.close());

            confirmButton.setOnAction(event -> {
                confirmButton.setDisable(true);
                confirmButton.setText("Removing...");

                friendsApi.removeFriend(friend.friend().id())
                        .whenComplete((result, error) ->
                                Platform.runLater(() -> {
                                    if (error != null) {
                                        removeMessage.setText(
                                                "Could not remove friend. Please try again."
                                        );
                                        confirmButton.setDisable(false);
                                        confirmButton.setText("Remove friend");
                                        return;
                                    }

                                    dialog.close();
                                    showMessage("Friend removed successfully.");
                                    loadScreenData();
                                })
                        );
            });

            dialog.show();

        } catch (IOException | RuntimeException error) {
            error.printStackTrace();
            showMessage("Could not open the remove friend dialog.");
        }
    }

    private boolean showStyledConfirmation(
            String titleText,
            String descriptionText,
            String confirmText,
            String confirmStyle
    ) {
        Dialog<ButtonType> dialog = new Dialog<>();

        dialog.setTitle(titleText);
        dialog.initOwner(friendSearchField.getScene().getWindow());

        DialogPane pane = dialog.getDialogPane();
        pane.getStylesheets().add(
                getClass().getResource("friends.css").toExternalForm()
        );
        pane.getStyleClass().add("iwish-dialog");
        pane.setHeaderText(null);
        pane.setGraphic(null);

        Label title = new Label(titleText);
        title.getStyleClass().add("dialog-title");

        Label description = new Label(descriptionText);
        description.getStyleClass().add("dialog-description");
        description.setWrapText(true);

        VBox content = new VBox(12, title, description);
        content.getStyleClass().add("dialog-content");

        ButtonType confirmButton = new ButtonType(
                confirmText, ButtonBar.ButtonData.OK_DONE
        );
        ButtonType cancelButton = new ButtonType(
                "Cancel", ButtonBar.ButtonData.CANCEL_CLOSE
        );

        pane.getButtonTypes().addAll(confirmButton, cancelButton);
        pane.setContent(content);

        pane.lookupButton(confirmButton).getStyleClass().add(confirmStyle);
        pane.lookupButton(cancelButton).getStyleClass().add("dialog-cancel-button");

        return dialog.showAndWait()
                .filter(button -> button == confirmButton)
                .isPresent();
    }

    private void removeFriend(Friend friend) {
        friendsApi.removeFriend(friend.friend().id())
                .whenComplete((result, error) ->
                        Platform.runLater(() -> {
                            if (error != null) {
                                showError(error);
                                return;
                            }

                            showMessage("Friend removed successfully.");
                            loadScreenData();
                        })
                );
    }

    private String getInitials(String name) {
        if (name == null || name.isBlank()) {
            return "?";
        }

        String[] parts = name.trim().split("\\s+");

        if (parts.length == 1) {
            return parts[0].substring(0, 1).toUpperCase();
        }

        return (parts[0].substring(0, 1)
                + parts[1].substring(0, 1)).toUpperCase();
    }

    private void showLoading() {
        loadingState.setVisible(true);
        loadingState.setManaged(true);

        errorState.setVisible(false);
        errorState.setManaged(false);

        friendsGrid.setVisible(false);
        friendsGrid.setManaged(false);

        emptyFriendsState.setVisible(false);
        emptyFriendsState.setManaged(false);
    }

    private void showContent() {
        loadingState.setVisible(false);
        loadingState.setManaged(false);

        errorState.setVisible(false);
        errorState.setManaged(false);
    }

    private void showError(Throwable error) {
        Throwable cause = error;

        while (cause instanceof CompletionException
                && cause.getCause() != null) {
            cause = cause.getCause();
        }

        errorMessage.setText(
                cause.getMessage() == null
                        ? "Please try again."
                        : cause.getMessage());

        loadingState.setVisible(false);
        loadingState.setManaged(false);

        errorState.setVisible(true);
        errorState.setManaged(true);
    }

    private void showMessage(String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);

        alert.setTitle("Friends");
        alert.setHeaderText(null);
        alert.setContentText(message);

        alert.showAndWait();
    }
}
