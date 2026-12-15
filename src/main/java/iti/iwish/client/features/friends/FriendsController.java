package iti.iwish.client.features.friends;

import iti.iwish.client.features.accounts.AccountsApi;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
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
    @FXML private Label friendsCount;
    @FXML private GridPane friendsGrid;
    @FXML private Label emptyFriendsState;
    @FXML private VBox friendsLoadingState;
    @FXML private VBox friendsErrorState;
    @FXML private Label friendsErrorMessage;

    @FXML private Label requestCount;
    @FXML private VBox incomingRequests;
    @FXML private Label noRequestsMessage;
    @FXML private VBox incomingLoadingState;
    @FXML private VBox incomingErrorState;
    @FXML private Label incomingErrorMessage;

    @FXML private Label outgoingRequestCount;
    @FXML private VBox outgoingRequests;
    @FXML private Label noOutgoingRequestsMessage;
    @FXML private VBox outgoingLoadingState;
    @FXML private VBox outgoingErrorState;
    @FXML private Label outgoingErrorMessage;

    private final FriendsApi friendsApi;
    private final FriendRequestsApi friendRequestsApi;
    private final AccountsApi accountsApi;

    private final List<Friend> allFriends = new ArrayList<>();
    private final List<Friendship> allIncomingRequests = new ArrayList<>();
    private final List<Friendship> allOutgoingRequests = new ArrayList<>();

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
        loadFriends();
        loadIncomingRequests();
        loadOutgoingRequests();
    }

    @FXML
    private void handleRefreshFriends() {
        loadFriends();
    }

    @FXML
    private void handleRefreshIncoming() {
        loadIncomingRequests();
    }

    @FXML
    private void handleRefreshOutgoing() {
        loadOutgoingRequests();
    }

    @FXML
    private void handleSearch() {
        String searchText = friendSearchField.getText()
                .trim()
                .toLowerCase();

        List<Friend> filtered = allFriends.stream()
                .filter(friend ->
                        friend.friend().displayName().toLowerCase()
                                .contains(searchText)
                        || friend.friend().username().toLowerCase()
                                .contains(searchText))
                .toList();

        displayFriends(filtered);
    }

    @FXML
    private void handleAddFriend() {
        Dialog<Void> dialog = new Dialog<>();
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

        Label message = new Label();
        message.getStyleClass().add("dialog-error-message");
        message.setWrapText(true);

        VBox content = new VBox(
                12,
                title,
                description,
                usernameField,
                message
        );
        content.getStyleClass().add("dialog-content");

        ButtonType searchType = new ButtonType(
                "Search",
                ButtonBar.ButtonData.OK_DONE
        );

        ButtonType cancelType = new ButtonType(
                "Cancel",
                ButtonBar.ButtonData.CANCEL_CLOSE
        );

        pane.getButtonTypes().addAll(searchType, cancelType);
        pane.setContent(content);

        Button searchButton = (Button) pane.lookupButton(searchType);
        searchButton.getStyleClass().add("dialog-primary-button");
        pane.lookupButton(cancelType).getStyleClass()
                .add("dialog-cancel-button");

        searchButton.addEventFilter(
                javafx.event.ActionEvent.ACTION,
                event -> {
                    String username = usernameField.getText().trim();

                    if (username.isEmpty()) {
                        message.setText("Please enter a username.");
                        event.consume();
                        return;
                    }

                    if (username.chars().anyMatch(Character::isWhitespace)) {
                        message.setText("Username cannot contain spaces.");
                        event.consume();
                        return;
                    }

                    event.consume();
                    searchButton.setDisable(true);
                    searchButton.setText("Searching...");
                    message.setText("");

                    searchUser(
                            username,
                            dialog,
                            searchButton,
                            message
                    );
                }
        );

        dialog.show();
    }

    private void searchUser(
            String username,
            Dialog<Void> dialog,
            Button searchButton,
            Label message
    ) {
        try {
            accountsApi.search(username).whenComplete((users, error) ->
                    Platform.runLater(() -> {
                        searchButton.setDisable(false);
                        searchButton.setText("Search");

                        if (error != null) {
                            message.setText(getErrorMessage(error));
                            return;
                        }

                        if (users == null || users.isEmpty()) {
                            message.setText(
                                    "No user found with this username."
                            );
                            return;
                        }

                        var user = users.stream()
                                .filter(candidate ->
                                        candidate.username()
                                                .equalsIgnoreCase(username))
                                .findFirst()
                                .orElse(null);

                        if (user == null) {
                            message.setText(
                                    "No user found with this username."
                            );
                            return;
                        }

                        if (allFriends.stream().anyMatch(friend ->
                                friend.friend().id().equals(user.id()))) {
                            message.setText(
                                    "You are already friends with this user."
                            );
                            return;
                        }

                        boolean alreadyOutgoing = allOutgoingRequests.stream()
                                .anyMatch(request ->
                                        request.recipient().id().equals(user.id())
                                        && "PENDING".equals(request.status()));

                        if (alreadyOutgoing) {
                            message.setText(
                                    "You already sent this user a friend request."
                            );
                            return;
                        }

                        boolean alreadyIncoming = allIncomingRequests.stream()
                                .anyMatch(request ->
                                        request.requester().id().equals(user.id())
                                        && "PENDING".equals(request.status()));

                        if (alreadyIncoming) {
                            message.setText(
                                    "This user has already sent you a request."
                            );
                            return;
                        }

                        dialog.close();

                        if (showStyledConfirmation(
                                "Send friend request",
                                "Send a friend request to "
                                        + user.displayName()
                                        + " (@" + user.username() + ")?",
                                "Send request"
                        )) {
                            sendRequest(user.id());
                        }
                    })
            );
        } catch (RuntimeException error) {
            searchButton.setDisable(false);
            searchButton.setText("Search");
            message.setText(getErrorMessage(error));
        }
    }

    private void sendRequest(String userId) {
        try {
            friendsApi.sendFriendRequest(userId)
                    .whenComplete((result, error) ->
                            Platform.runLater(() -> {
                                if (error != null) {
                                    showMessage(getErrorMessage(error));
                                    return;
                                }

                                showMessage(
                                        "Friend request sent successfully."
                                );
                                loadOutgoingRequests();
                            })
                    );
        } catch (RuntimeException error) {
            showMessage(getErrorMessage(error));
        }
    }

    private void loadFriends() {
        showFriendsLoading();

        try {
            friendsApi.listFriends().whenComplete((friends, error) ->
                    Platform.runLater(() -> {
                        if (error != null) {
                            showFriendsError(error);
                            return;
                        }

                        allFriends.clear();
                        allFriends.addAll(friends);

                        friendsCount.setText(
                                String.valueOf(allFriends.size())
                        );

                        handleSearch();
                        showFriendsContent();
                    })
            );
        } catch (RuntimeException error) {
            showFriendsError(error);
        }
    }

    private void loadIncomingRequests() {
        showIncomingLoading();

        try {
            friendRequestsApi.listIncomingRequests()
                    .whenComplete((requests, error) ->
                            Platform.runLater(() -> {
                                if (error != null) {
                                    showIncomingError(error);
                                    return;
                                }

                                allIncomingRequests.clear();
                                allIncomingRequests.addAll(requests);

                                displayIncomingRequests();
                                showIncomingContent();
                            })
                    );
        } catch (RuntimeException error) {
            showIncomingError(error);
        }
    }

    private void loadOutgoingRequests() {
        showOutgoingLoading();

        try {
            friendRequestsApi.listOutgoingRequests()
                    .whenComplete((requests, error) ->
                            Platform.runLater(() -> {
                                if (error != null) {
                                    showOutgoingError(error);
                                    return;
                                }

                                allOutgoingRequests.clear();
                                allOutgoingRequests.addAll(requests);

                                displayOutgoingRequests();
                                showOutgoingContent();
                            })
                    );
        } catch (RuntimeException error) {
            showOutgoingError(error);
        }
    }

    private void displayIncomingRequests() {
        List<Friendship> visible = allIncomingRequests.stream()
                .filter(request -> "PENDING".equals(request.status()))
                .toList();

        incomingRequests.getChildren().clear();
        requestCount.setText(String.valueOf(visible.size()));

        boolean hasRequests = !visible.isEmpty();

        incomingRequests.setVisible(hasRequests);
        incomingRequests.setManaged(hasRequests);
        noRequestsMessage.setVisible(!hasRequests);
        noRequestsMessage.setManaged(!hasRequests);

        for (Friendship request : visible) {
            incomingRequests.getChildren().add(
                    createRequestCard(request, true)
            );
        }
    }

    private void displayOutgoingRequests() {
        List<Friendship> visible = allOutgoingRequests.stream()
                .filter(request -> "PENDING".equals(request.status()))
                .toList();

        outgoingRequests.getChildren().clear();
        outgoingRequestCount.setText(String.valueOf(visible.size()));

        boolean hasRequests = !visible.isEmpty();

        outgoingRequests.setVisible(hasRequests);
        outgoingRequests.setManaged(hasRequests);
        noOutgoingRequestsMessage.setVisible(!hasRequests);
        noOutgoingRequestsMessage.setManaged(!hasRequests);

        for (Friendship request : visible) {
            outgoingRequests.getChildren().add(
                    createRequestCard(request, false)
            );
        }
    }

    private VBox createRequestCard(
            Friendship request,
            boolean incoming
    ) {
        Friend.FriendUser otherUser = incoming
                ? request.requester()
                : request.recipient();

        Label name = new Label(otherUser.displayName());
        name.getStyleClass().add("request-name");

        Label username = new Label("@" + otherUser.username());
        username.getStyleClass().add("request-description");

        VBox details = new VBox(4, name, username);
        HBox actions = new HBox(8);

        if (incoming) {
            Button accept = new Button("Accept");
            accept.getStyleClass().add("accept-button");
            accept.setOnAction(event -> acceptRequest(request));

            Button decline = new Button("Decline");
            decline.getStyleClass().add("decline-button");
            decline.setOnAction(event -> declineRequest(request));

            actions.getChildren().addAll(accept, decline);
        } else {
            Button cancel = new Button("Cancel");
            cancel.getStyleClass().add("decline-button");
            cancel.setOnAction(event -> confirmCancel(request));
            actions.getChildren().add(cancel);
        }

        VBox card = new VBox(10, details, actions);
        card.getStyleClass().add("request-card");
        card.setPadding(new Insets(14));

        return card;
    }

    private void acceptRequest(Friendship request) {
        try {
            friendRequestsApi.acceptRequest(request.id())
                    .whenComplete((result, error) ->
                            Platform.runLater(() -> {
                                if (error != null) {
                                    showMessage(getErrorMessage(error));
                                    return;
                                }

                                showMessage("Friend request accepted.");
                                loadIncomingRequests();
                                loadFriends();
                            })
                    );
        } catch (RuntimeException error) {
            showMessage(getErrorMessage(error));
        }
    }

    private void declineRequest(Friendship request) {
        try {
            friendRequestsApi.declineRequest(request.id())
                    .whenComplete((result, error) ->
                            Platform.runLater(() -> {
                                if (error != null) {
                                    showMessage(getErrorMessage(error));
                                    return;
                                }

                                showMessage("Friend request declined.");
                                loadIncomingRequests();
                            })
                    );
        } catch (RuntimeException error) {
            showMessage(getErrorMessage(error));
        }
    }

    private void confirmCancel(Friendship request) {
        if (!showStyledConfirmation(
                "Cancel friend request",
                "Cancel the friend request sent to "
                        + request.recipient().displayName()
                        + " (@" + request.recipient().username() + ")?",
                "Cancel request"
        )) {
            return;
        }

        try {
            friendRequestsApi.cancelRequest(request.id())
                    .whenComplete((result, error) ->
                            Platform.runLater(() -> {
                                if (error != null) {
                                    showMessage(getErrorMessage(error));
                                    return;
                                }

                                showMessage("Friend request cancelled.");
                                loadOutgoingRequests();
                            })
                    );
        } catch (RuntimeException error) {
            showMessage(getErrorMessage(error));
        }
    }

    private void displayFriends(List<Friend> friends) {
        friendsGrid.getChildren().clear();

        int column = 0;
        int row = 0;

        for (Friend friend : friends) {
            friendsGrid.add(
                    createFriendCard(friend),
                    column,
                    row
            );

            column++;

            if (column == 4) {
                column = 0;
                row++;
            }
        }

        boolean hasFriends = !friends.isEmpty();
        boolean hasSearchText = friendSearchField != null
                && !friendSearchField.getText().isBlank();

        if (!hasFriends) {
            emptyFriendsState.setText(
                    allFriends.isEmpty()
                            ? "Your friend circle is waiting to grow."
                            : hasSearchText
                                    ? "No friends match your search."
                                    : "Your friend circle is waiting to grow."
            );
        }

        friendsGrid.setVisible(hasFriends);
        friendsGrid.setManaged(hasFriends);
        emptyFriendsState.setVisible(!hasFriends);
        emptyFriendsState.setManaged(!hasFriends);
    }

    private VBox createFriendCard(Friend friend) {
        Label avatar = new Label(
                getInitials(friend.friend().displayName())
        );
        avatar.getStyleClass().addAll("avatar", "avatar-violet");

        Label name = new Label(friend.friend().displayName());
        name.getStyleClass().add("friend-name");

        Label username = new Label(
                "@" + friend.friend().username()
        );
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

            Parent content = loader.load();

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

            Scene scene = new Scene(content);
            scene.getStylesheets().add(
                    getClass().getResource("friends.css").toExternalForm()
            );
            dialog.setScene(scene);

            cancelButton.setOnAction(event -> dialog.close());

            confirmButton.setOnAction(event -> {
                confirmButton.setDisable(true);
                confirmButton.setText("Removing...");

                try {
                    friendsApi.removeFriend(friend.friend().id())
                            .whenComplete((result, error) ->
                                    Platform.runLater(() -> {
                                        if (error != null) {
                                            removeMessage.setText(
                                                    getErrorMessage(error)
                                            );
                                            confirmButton.setDisable(false);
                                            confirmButton.setText(
                                                    "Remove friend"
                                            );
                                            return;
                                        }

                                        dialog.close();
                                        showMessage(
                                                "Friend removed successfully."
                                        );
                                        loadFriends();
                                    })
                            );
                } catch (RuntimeException error) {
                    removeMessage.setText(getErrorMessage(error));
                    confirmButton.setDisable(false);
                    confirmButton.setText("Remove friend");
                }
            });

            dialog.show();
        } catch (IOException | RuntimeException error) {
            showMessage(
                    "Could not open the remove friend dialog."
            );
        }
    }

    private boolean showStyledConfirmation(
            String titleText,
            String descriptionText,
            String confirmText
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

        ButtonType confirm = new ButtonType(
                confirmText,
                ButtonBar.ButtonData.OK_DONE
        );

        ButtonType cancel = new ButtonType(
                "Cancel",
                ButtonBar.ButtonData.CANCEL_CLOSE
        );

        pane.getButtonTypes().addAll(confirm, cancel);
        pane.setContent(content);
        pane.lookupButton(confirm).getStyleClass()
                .add("dialog-primary-button");
        pane.lookupButton(cancel).getStyleClass()
                .add("dialog-cancel-button");

        return dialog.showAndWait()
                .filter(button -> button == confirm)
                .isPresent();
    }

    private String getInitials(String name) {
        if (name == null || name.isBlank()) {
            return "?";
        }

        String[] parts = name.trim().split("\\s+");

        if (parts.length == 1) {
            return parts[0].substring(0, 1).toUpperCase();
        }

        return (
                parts[0].substring(0, 1)
                + parts[1].substring(0, 1)
        ).toUpperCase();
    }

    private void showFriendsLoading() {
        friendsLoadingState.setVisible(true);
        friendsLoadingState.setManaged(true);
        friendsErrorState.setVisible(false);
        friendsErrorState.setManaged(false);
        friendsGrid.setVisible(false);
        friendsGrid.setManaged(false);
        emptyFriendsState.setVisible(false);
        emptyFriendsState.setManaged(false);
    }

    private void showFriendsContent() {
        friendsLoadingState.setVisible(false);
        friendsLoadingState.setManaged(false);
        friendsErrorState.setVisible(false);
        friendsErrorState.setManaged(false);
    }

    private void showFriendsError(Throwable error) {
        friendsLoadingState.setVisible(false);
        friendsLoadingState.setManaged(false);
        friendsErrorMessage.setText(getErrorMessage(error));
        friendsErrorState.setVisible(true);
        friendsErrorState.setManaged(true);
    }

    private void showIncomingLoading() {
        incomingLoadingState.setVisible(true);
        incomingLoadingState.setManaged(true);
        incomingErrorState.setVisible(false);
        incomingErrorState.setManaged(false);
        incomingRequests.setVisible(false);
        incomingRequests.setManaged(false);
        noRequestsMessage.setVisible(false);
        noRequestsMessage.setManaged(false);
    }

    private void showIncomingContent() {
        incomingLoadingState.setVisible(false);
        incomingLoadingState.setManaged(false);
        incomingErrorState.setVisible(false);
        incomingErrorState.setManaged(false);
    }

    private void showIncomingError(Throwable error) {
        incomingLoadingState.setVisible(false);
        incomingLoadingState.setManaged(false);
        incomingErrorMessage.setText(getErrorMessage(error));
        incomingErrorState.setVisible(true);
        incomingErrorState.setManaged(true);
    }

    private void showOutgoingLoading() {
        outgoingLoadingState.setVisible(true);
        outgoingLoadingState.setManaged(true);
        outgoingErrorState.setVisible(false);
        outgoingErrorState.setManaged(false);
        outgoingRequests.setVisible(false);
        outgoingRequests.setManaged(false);
        noOutgoingRequestsMessage.setVisible(false);
        noOutgoingRequestsMessage.setManaged(false);
    }

    private void showOutgoingContent() {
        outgoingLoadingState.setVisible(false);
        outgoingLoadingState.setManaged(false);
        outgoingErrorState.setVisible(false);
        outgoingErrorState.setManaged(false);
    }

    private void showOutgoingError(Throwable error) {
        outgoingLoadingState.setVisible(false);
        outgoingLoadingState.setManaged(false);
        outgoingErrorMessage.setText(getErrorMessage(error));
        outgoingErrorState.setVisible(true);
        outgoingErrorState.setManaged(true);
    }

    private String getErrorMessage(Throwable error) {
        Throwable cause = error;

        while ((cause instanceof CompletionException
                || cause instanceof ExecutionException)
                && cause.getCause() != null) {
            cause = cause.getCause();
        }

        return cause.getMessage() == null
                ? "Please try again."
                : cause.getMessage();
    }

    private void showMessage(String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Friends");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}