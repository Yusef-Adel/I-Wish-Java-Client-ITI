package iti.iwish.client.features.friends;

import iti.iwish.client.features.accounts.AccountsApi;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Side;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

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

    private static final String[] AVATAR_CLASSES = {"avatar-coral", "avatar-violet", "avatar-yellow", "avatar-mint"};
    private static final String[] LID_CLASSES = {"lid-violet", "lid-coral", "lid-mint"};

    private int searchToken;

    public FriendsController(FriendsApi friendsApi, FriendRequestsApi friendRequestsApi, AccountsApi accountsApi) {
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
        String searchText = friendSearchField.getText().trim().toLowerCase().replaceFirst("^@", "");

        List<Friend> filtered = allFriends.stream()
                .filter(friend -> friend.friend().username().toLowerCase().startsWith(searchText.toLowerCase()))
                .toList();

        displayFriends(filtered);
    }

    @FXML
    private void handleAddFriend() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("add-friend-dialog.fxml"));
            Parent content = loader.load();
            var namespace = loader.getNamespace();

            TextField usernameField = (TextField) namespace.get("usernameField");
            Label dialogMessage = (Label) namespace.get("dialogMessage");
            VBox resultsBox = (VBox) namespace.get("resultsBox");
            Button closeButton = (Button) namespace.get("closeButton");
            Button findButton = (Button) namespace.get("findButton");

            Stage dialog = createDialogStage(content, "Add a friend");
            closeButton.setOnAction(event -> dialog.close());

            findButton.setOnAction(event ->
                    searchUsers(usernameField.getText(), resultsBox, dialogMessage));
            usernameField.setOnAction(event ->
                    searchUsers(usernameField.getText(), resultsBox, dialogMessage));

            dialog.show();
            usernameField.requestFocus();
        } catch (IOException | RuntimeException error) {
            showMessage("Could not open the add friend dialog.");
        }
    }

    private void searchUsers(String rawText, VBox resultsBox, Label dialogMessage) {
        String username = rawText.trim().replaceFirst("^@", "");
        int token = ++searchToken;

        resultsBox.getChildren().clear();

        if (username.isEmpty()) {
            dialogMessage.setText("Enter an exact username.");
            return;
        }

        if (username.chars().anyMatch(Character::isWhitespace)) {
            dialogMessage.setText("Username cannot contain spaces.");
            return;
        }

        dialogMessage.setText("Searching...");

        try {
            accountsApi.search(username).whenComplete((users, error) -> Platform.runLater(() -> {
                if (token != searchToken) {
                    return; // a newer search has started
                }

                if (error != null) {
                    dialogMessage.setText(getErrorMessage(error));
                    return;
                }

                if (users == null || users.isEmpty()) {
                    dialogMessage.setText("No user found with this username.");
                    return;
                }

                var match = users.get(0);

                dialogMessage.setText("");
                resultsBox.getChildren().add(createUserResultRow(
                        match.id(),
                        match.displayName(),
                        match.username(),
                        0,
                        dialogMessage));
            }));
        } catch (RuntimeException error) {
            dialogMessage.setText(getErrorMessage(error));
        }
    }

    private Parent createUserResultRow(String userId, String displayName, String username,
                                       int index, Label dialogMessage) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("user-result-row.fxml"));
            Parent row = loader.load();
            var namespace = loader.getNamespace();

            Label avatar = (Label) namespace.get("resultAvatar");
            Label name = (Label) namespace.get("resultName");
            Label usernameLabel = (Label) namespace.get("resultUsername");
            Button action = (Button) namespace.get("resultActionButton");

            avatar.getStyleClass().removeIf(c -> c.startsWith("avatar-"));
            avatar.getStyleClass().add(AVATAR_CLASSES[index % AVATAR_CLASSES.length]);
            avatar.setText(getInitials(displayName));
            name.setText(displayName);
            usernameLabel.setText("@" + username);

            if (allFriends.stream().anyMatch(f -> f.friend().id().equals(userId))) {
                showResultStatus(action, "Already friends", "status-friends");
            } else if (allOutgoingRequests.stream().anyMatch(r ->
                    r.recipient().id().equals(userId) && "PENDING".equals(r.status()))) {
                showResultStatus(action, "Request sent", "status-sent");
            } else if (allIncomingRequests.stream().anyMatch(r ->
                    r.requester().id().equals(userId) && "PENDING".equals(r.status()))) {
                showResultStatus(action, "Sent you a request", "status-sent");
            } else {
                action.setOnAction(event -> sendRequestFromDialog(userId, action, dialogMessage));
            }

            return row;
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private void showResultStatus(Button button, String text, String statusClass) {
        button.setText(text);
        button.getStyleClass().remove("accept-button");
        button.getStyleClass().addAll("status-pill", statusClass);
        button.setDisable(true);
    }

    private void sendRequestFromDialog(String userId, Button button, Label dialogMessage) {
        button.setDisable(true);
        button.setText("Sending...");
        dialogMessage.setText("");

        try {
            friendsApi.sendFriendRequest(userId).whenComplete((result, error) -> Platform.runLater(() -> {
                if (error != null) {
                    button.setDisable(false);
                    button.setText("Add");
                    dialogMessage.setText(getErrorMessage(error));
                    return;
                }

                showResultStatus(button, "Request sent", "status-sent");
                loadOutgoingRequests();
            }));
        } catch (RuntimeException error) {
            button.setDisable(false);
            button.setText("Add");
            dialogMessage.setText(getErrorMessage(error));
        }
    }

    private void loadFriends() {
        showFriendsLoading();

        try {
            friendsApi.listFriends().whenComplete((friends, error) -> Platform.runLater(() -> {
                if (error != null) {
                    showFriendsError(error);
                    return;
                }

                allFriends.clear();
                allFriends.addAll(friends);
                friendsCount.setText(String.valueOf(allFriends.size()));
                handleSearch();
                showFriendsContent();
            }));
        } catch (RuntimeException error) {
            showFriendsError(error);
        }
    }

    private void loadIncomingRequests() {
        showIncomingLoading();

        try {
            friendRequestsApi.listIncomingRequests().whenComplete((requests, error) -> Platform.runLater(() -> {
                if (error != null) {
                    showIncomingError(error);
                    return;
                }

                allIncomingRequests.clear();
                allIncomingRequests.addAll(requests);
                displayIncomingRequests();
                showIncomingContent();
            }));
        } catch (RuntimeException error) {
            showIncomingError(error);
        }
    }

    private void loadOutgoingRequests() {
        showOutgoingLoading();

        try {
            friendRequestsApi.listOutgoingRequests().whenComplete((requests, error) -> Platform.runLater(() -> {
                if (error != null) {
                    showOutgoingError(error);
                    return;
                }

                allOutgoingRequests.clear();
                allOutgoingRequests.addAll(requests);
                displayOutgoingRequests();
                showOutgoingContent();
            }));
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

        for (int i = 0; i < visible.size(); i++) {
            incomingRequests.getChildren().add(createRequestCard(visible.get(i), true, i));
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

        for (int i = 0; i < visible.size(); i++) {
            outgoingRequests.getChildren().add(createRequestCard(visible.get(i), false, i));
        }
    }

    private Parent createRequestCard(Friendship request, boolean incoming, int index) {
        Friend.FriendUser otherUser = incoming ? request.requester() : request.recipient();

        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("request-card.fxml"));
            Parent card = loader.load();
            var namespace = loader.getNamespace();

            Region lid = (Region) namespace.get("requestLid");
            Label avatar = (Label) namespace.get("requestAvatar");
            Label name = (Label) namespace.get("requestName");
            Label username = (Label) namespace.get("requestUsername");
            Button accept = (Button) namespace.get("acceptButton");
            Button decline = (Button) namespace.get("declineButton");

            lid.getStyleClass().removeIf(c -> c.startsWith("lid-"));
            lid.getStyleClass().add(LID_CLASSES[index % LID_CLASSES.length]);
            avatar.getStyleClass().removeIf(c -> c.startsWith("avatar-"));
            avatar.getStyleClass().add(AVATAR_CLASSES[index % AVATAR_CLASSES.length]);

            avatar.setText(getInitials(otherUser.displayName()));
            name.setText(otherUser.displayName());
            username.setText(incoming ? "wants to be your friend" : "@" + otherUser.username());

            if (incoming) {
                accept.setOnAction(event -> acceptRequest(request));
                decline.setOnAction(event -> declineRequest(request));
            } else {
                accept.setText("Cancel");
                accept.getStyleClass().remove("accept-button");
                accept.getStyleClass().add("decline-button");
                accept.setOnAction(event -> confirmCancel(request));
                decline.setVisible(false);
                decline.setManaged(false);
            }

            return card;
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private void acceptRequest(Friendship request) {
        try {
            friendRequestsApi.acceptRequest(request.id()).whenComplete((result, error) -> Platform.runLater(() -> {
                if (error != null) {
                    showMessage(getErrorMessage(error));
                    return;
                }

                showMessage("Friend request accepted.");
                loadIncomingRequests();
                loadFriends();
            }));
        } catch (RuntimeException error) {
            showMessage(getErrorMessage(error));
        }
    }

    private void declineRequest(Friendship request) {
        try {
            friendRequestsApi.declineRequest(request.id()).whenComplete((result, error) -> Platform.runLater(() -> {
                if (error != null) {
                    showMessage(getErrorMessage(error));
                    return;
                }

                showMessage("Friend request declined.");
                loadIncomingRequests();
            }));
        } catch (RuntimeException error) {
            showMessage(getErrorMessage(error));
        }
    }

    private void confirmCancel(Friendship request) {
        if (!showStyledConfirmation("Cancel friend request",
                "Cancel the friend request sent to " + request.recipient().displayName()
                        + " (@" + request.recipient().username() + ")?",
                "Cancel request")) {
            return;
        }

        try {
            friendRequestsApi.cancelRequest(request.id()).whenComplete((result, error) -> Platform.runLater(() -> {
                if (error != null) {
                    showMessage(getErrorMessage(error));
                    return;
                }

                showMessage("Friend request cancelled.");
                loadOutgoingRequests();
            }));
        } catch (RuntimeException error) {
            showMessage(getErrorMessage(error));
        }
    }

    private void displayFriends(List<Friend> friends) {
        friendsGrid.getChildren().clear();

        int column = 0;
        int row = 0;

        for (Friend friend : friends) {
            friendsGrid.add(createFriendCard(friend, row * 4 + column), column, row);
            column++;

            if (column == 4) {
                column = 0;
                row++;
            }
        }

        boolean hasFriends = !friends.isEmpty();
        boolean hasSearchText = friendSearchField != null && !friendSearchField.getText().isBlank();

        if (!hasFriends) {
            emptyFriendsState.setText(allFriends.isEmpty()
                    ? "Your friend circle is waiting to grow."
                    : hasSearchText
                            ? "No friends match your search."
                            : "Your friend circle is waiting to grow.");
        }

        friendsGrid.setVisible(hasFriends);
        friendsGrid.setManaged(hasFriends);
        emptyFriendsState.setVisible(!hasFriends);
        emptyFriendsState.setManaged(!hasFriends);
    }

    private Parent createFriendCard(Friend friend, int index) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("friend-card.fxml"));
            Parent card = loader.load();
            var ns = loader.getNamespace();

            Label avatar = (Label) ns.get("friendAvatar");
            Label name = (Label) ns.get("friendName");
            Label username = (Label) ns.get("friendUsername");
            Label birthday = (Label) ns.get("friendBirthday");
            Button moreButton = (Button) ns.get("moreButton");

            avatar.getStyleClass().removeIf(c -> c.startsWith("avatar-"));
            avatar.getStyleClass().add(AVATAR_CLASSES[index % AVATAR_CLASSES.length]);
            avatar.setText(getInitials(friend.friend().displayName()));
            name.setText(friend.friend().displayName());
            username.setText("@" + friend.friend().username());

            if (birthday != null) {
                String text = birthdayText(friend.friend().birthDate());
                birthday.setText(text);
                birthday.setVisible(text != null);
                birthday.setManaged(text != null);
            }

            MenuItem removeItem = new MenuItem("Remove friend");
            removeItem.setOnAction(event -> confirmRemove(friend));
            ContextMenu menu = new ContextMenu(removeItem);
            menu.getStyleClass().add("friend-menu");
            menu.setOnShowing(event -> {
                String css = getClass().getResource("friends.css").toExternalForm();
                var sheets = menu.getScene().getStylesheets();
                if (!sheets.contains(css)) {
                    sheets.add(css);
                }
            });
            moreButton.setOnAction(event -> menu.show(moreButton, Side.BOTTOM, 0, 4));

            return card;
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private static String birthdayText(String birthDate) {
        if (birthDate == null || birthDate.isBlank()) {
            return null;
        }

        try {
            LocalDate today = LocalDate.now();
            LocalDate birth = LocalDate.parse(birthDate);
            LocalDate next = birth.withYear(today.getYear());

            if (next.isBefore(today)) {
                next = birth.withYear(today.getYear() + 1);
            }

            long days = ChronoUnit.DAYS.between(today, next);

            if (days == 0) {
                return "Birthday today";
            }

            if (days < 31) {
                return "Birthday in " + days + (days == 1 ? " day" : " days");
            }

            long months = ChronoUnit.MONTHS.between(today, next);
            return "Birthday in " + months + (months == 1 ? " month" : " months");
        } catch (DateTimeParseException error) {
            return null;
        }
    }

    private void confirmRemove(Friend friend) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("remove-friend-dialog.fxml"));
            Parent content = loader.load();
            var ns = loader.getNamespace();

            Label avatar = (Label) ns.get("removeAvatar");
            Label title = (Label) ns.get("removeFriendName");
            Label removeMessage = (Label) ns.get("removeMessage");
            Button closeButton = (Button) ns.get("closeRemoveButton");
            Button cancelButton = (Button) ns.get("cancelRemoveButton");
            Button confirmButton = (Button) ns.get("confirmRemoveButton");

            String displayName = friend.friend().displayName();

            avatar.getStyleClass().removeIf(c -> c.startsWith("avatar-"));
            avatar.getStyleClass().add("avatar-coral");
            avatar.setText(getInitials(displayName));
            title.setText("Remove " + firstName(displayName) + "?");
            removeMessage.setText("");

            Stage dialog = createDialogStage(content, "Remove friend");
            closeButton.setOnAction(event -> dialog.close());
            cancelButton.setOnAction(event -> dialog.close());

            confirmButton.setOnAction(event -> {
                confirmButton.setDisable(true);
                confirmButton.setText("Removing...");

                try {
                    friendsApi.removeFriend(friend.friend().id()).whenComplete((result, error) -> Platform.runLater(() -> {
                        if (error != null) {
                            removeMessage.setText(getErrorMessage(error));
                            confirmButton.setDisable(false);
                            confirmButton.setText("Remove");
                            return;
                        }

                        dialog.close();
                        showMessage("Friend removed successfully.");
                        loadFriends();
                    }));
                } catch (RuntimeException error) {
                    removeMessage.setText(getErrorMessage(error));
                    confirmButton.setDisable(false);
                    confirmButton.setText("Remove");
                }
            });

            dialog.show();
        } catch (IOException | RuntimeException error) {
            showMessage("Could not open the remove friend dialog.");
        }
    }

    private Stage createDialogStage(Parent content, String title) {
        Stage stage = new Stage(StageStyle.TRANSPARENT);
        stage.initOwner(friendSearchField.getScene().getWindow());
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle(title);

        // Extra space around the card so its shadow is not clipped.
        StackPane wrapper = new StackPane(content);
        wrapper.setPadding(new Insets(20));
        wrapper.setStyle("-fx-background-color: transparent;");

        Scene scene = new Scene(wrapper);
        scene.setFill(Color.TRANSPARENT);
        scene.getStylesheets().add(getClass().getResource("friends.css").toExternalForm());
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                stage.close();
            }
        });

        stage.setScene(scene);
        return stage;
    }

    private boolean showStyledConfirmation(String titleText, String descriptionText, String confirmText) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle(titleText);
        dialog.initOwner(friendSearchField.getScene().getWindow());

        DialogPane pane = dialog.getDialogPane();
        pane.getStylesheets().add(getClass().getResource("friends.css").toExternalForm());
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

        ButtonType confirm = new ButtonType(confirmText, ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);

        pane.getButtonTypes().addAll(confirm, cancel);
        pane.setContent(content);
        pane.lookupButton(confirm).getStyleClass().add("dialog-primary-button");
        pane.lookupButton(cancel).getStyleClass().add("dialog-cancel-button");

        return dialog.showAndWait().filter(button -> button == confirm).isPresent();
    }

    private String getInitials(String name) {
        if (name == null || name.isBlank()) {
            return "?";
        }

        String[] parts = name.trim().split("\\s+");

        if (parts.length == 1) {
            return parts[0].substring(0, 1).toUpperCase();
        }

        return (parts[0].substring(0, 1) + parts[1].substring(0, 1)).toUpperCase();
    }

    private String firstName(String name) {
        if (name == null || name.isBlank()) {
            return "this friend";
        }

        return name.trim().split("\\s+")[0];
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

        while ((cause instanceof CompletionException || cause instanceof ExecutionException)
                && cause.getCause() != null) {
            cause = cause.getCause();
        }

        return cause.getMessage() == null ? "Please try again." : cause.getMessage();
    }

    private void showMessage(String message) {
        // The user may have left this page before the server answered.
        if (friendSearchField.getScene() == null) {
            return;
        }

        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Friends");
        dialog.initOwner(friendSearchField.getScene().getWindow());

        DialogPane pane = dialog.getDialogPane();
        pane.getStylesheets().add(getClass().getResource("friends.css").toExternalForm());
        pane.getStyleClass().add("iwish-dialog");
        pane.setHeaderText(null);
        pane.setGraphic(null);

        Label title = new Label("Friends");
        title.getStyleClass().add("dialog-title");

        Label description = new Label(message);
        description.getStyleClass().add("dialog-description");
        description.setWrapText(true);

        VBox content = new VBox(12, title, description);
        content.getStyleClass().add("dialog-content");

        ButtonType ok = new ButtonType("OK", ButtonBar.ButtonData.OK_DONE);
        pane.getButtonTypes().add(ok);
        pane.setContent(content);
        pane.lookupButton(ok).getStyleClass().add("dialog-primary-button");

        dialog.showAndWait();
    }
}