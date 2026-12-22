package iti.iwish.client.features.friends;

import iti.iwish.client.features.accounts.AccountsApi;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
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
import javafx.scene.layout.HBox;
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
    @FXML private VBox friendsLoadingState, friendsErrorState;
    @FXML private Label friendsErrorMessage;
    @FXML private HBox showMoreFriendsContainer;

    @FXML private Label requestCount;
    @FXML private VBox incomingRequests, incomingLoadingState, incomingErrorState;
    @FXML private Label noRequestsMessage, incomingErrorMessage;
    @FXML private HBox showMoreIncomingContainer;

    @FXML private Label outgoingRequestCount;
    @FXML private VBox outgoingRequests, outgoingLoadingState, outgoingErrorState;
    @FXML private Label noOutgoingRequestsMessage, outgoingErrorMessage;
    @FXML private HBox showMoreOutgoingContainer;

    private final FriendsApi friendsApi;
    private final FriendRequestsApi friendRequestsApi;
    private final AccountsApi accountsApi;
    private final Consumer<Friend> onViewWishlist;
    private final Consumer<Friend> onMessage;
    private final List<Friend> allFriends = new ArrayList<>();
    private final List<Friendship> allIncomingRequests = new ArrayList<>();
    private final List<Friendship> allOutgoingRequests = new ArrayList<>();

    private final Set<String> sentRequestUserIds = new HashSet<>();
    private final Set<String> pendingRequestUserIds = new HashSet<>();

    private static final int FRIENDS_PAGE_SIZE = 12;
    private static final int REQUESTS_PAGE_SIZE = 3;
    private static final String[] AVATAR_CLASSES = {"avatar-coral", "avatar-violet", "avatar-yellow", "avatar-mint"};
    private static final String[] LID_CLASSES = {"lid-violet", "lid-coral", "lid-mint"};

    private long friendsNextAfterId, incomingNextAfterId, outgoingNextAfterId;
    private long friendsTotalCount, incomingTotalCount, outgoingTotalCount;
    private boolean friendsHasMore = true, incomingHasMore = true, outgoingHasMore = true;
    private int friendsLoadToken, incomingLoadToken, outgoingLoadToken, searchToken;
    private String friendsSearch = "";

    public FriendsController(FriendsApi friendsApi, FriendRequestsApi friendRequestsApi, AccountsApi accountsApi) {
        this(friendsApi, friendRequestsApi, accountsApi, friend -> {});
    }

        public FriendsController(
            FriendsApi friendsApi,
            FriendRequestsApi friendRequestsApi,
            AccountsApi accountsApi,
            Consumer<Friend> onViewWishlist
        ) {
            this(friendsApi, friendRequestsApi, accountsApi, onViewWishlist, friend -> {});
        }

        public FriendsController(
                FriendsApi friendsApi,
                FriendRequestsApi friendRequestsApi,
                AccountsApi accountsApi,
                Consumer<Friend> onViewWishlist,
                Consumer<Friend> onMessage
        ) {
            this.friendsApi = friendsApi;
            this.friendRequestsApi = friendRequestsApi;
            this.accountsApi = accountsApi;
            this.onViewWishlist = onViewWishlist == null ? friend -> {} : onViewWishlist;
            this.onMessage = onMessage == null ? friend -> {} : onMessage;
        }

    @FXML
    private void initialize() {
        loadFriends();
        loadIncomingRequests();
        loadOutgoingRequests();
    }

    @FXML
    private void handleRefreshFriends() {
        friendsSearch = normalizeSearch(friendSearchField.getText());
        loadFriends();
    }

    @FXML private void handleRefreshIncoming() { loadIncomingRequests(); }
    @FXML private void handleRefreshOutgoing() { loadOutgoingRequests(); }

    @FXML
    private void handleShowMoreFriends() {
        if (friendsHasMore) fetchFriends(allFriends.size() + FRIENDS_PAGE_SIZE, ++friendsLoadToken);
    }

    @FXML
    private void handleShowMoreIncoming() {
        if (incomingHasMore) fetchIncomingRequests(allIncomingRequests.size() + REQUESTS_PAGE_SIZE, ++incomingLoadToken);
    }

    @FXML
    private void handleShowMoreOutgoing() {
        if (outgoingHasMore) fetchOutgoingRequests(allOutgoingRequests.size() + REQUESTS_PAGE_SIZE, ++outgoingLoadToken);
    }

    @FXML
    private void handleSearch() {
        String searchText = normalizeSearch(friendSearchField.getText());
        if (searchText.equals(friendsSearch)) return;
        friendsSearch = searchText;
        reloadFriends(FRIENDS_PAGE_SIZE);
    }

    private String normalizeSearch(String text) {
        return text == null ? "" : text.trim().toLowerCase().replaceFirst("^@", "");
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
            findButton.setOnAction(event -> searchUsers(usernameField.getText(), resultsBox, dialogMessage));
            usernameField.setOnAction(event -> searchUsers(usernameField.getText(), resultsBox, dialogMessage));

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
            friendsApi.searchUsers(username).whenComplete((users, error) -> Platform.runLater(() -> {
                if (token != searchToken) return;
                if (error != null) {
                    dialogMessage.setText(getErrorMessage(error));
                    return;
                }
                if (users == null || users.isEmpty()) {
                    dialogMessage.setText("No user found with this username.");
                    return;
                }

                var match = users.stream()
                        .filter(result -> result.user().username().equalsIgnoreCase(username))
                        .findFirst()
                        .orElse(null);

                if (match == null) {
                    dialogMessage.setText("No user found with this username.");
                    return;
                }

                dialogMessage.setText("");
                resultsBox.getChildren().add(createUserResultRow(match, dialogMessage));
            }));
        } catch (RuntimeException error) {
            dialogMessage.setText(getErrorMessage(error));
        }
    }

    private Parent createUserResultRow(FriendsApi.UserSearchResult result, Label dialogMessage) {
        try {
            Friend.FriendUser user = result.user();
            String userId = user.id();
            String displayName = user.displayName();
            String username = user.username();

            FXMLLoader loader = new FXMLLoader(getClass().getResource("user-result-row.fxml"));
            Parent row = loader.load();
            var namespace = loader.getNamespace();

            Label avatar = (Label) namespace.get("resultAvatar");
            Label name = (Label) namespace.get("resultName");
            Label usernameLabel = (Label) namespace.get("resultUsername");
            Button action = (Button) namespace.get("resultActionButton");

            avatar.getStyleClass().removeIf(c -> c.startsWith("avatar-"));
            avatar.getStyleClass().add(avatarClass(userId));
            avatar.setText(getInitials(displayName));
            name.setText(displayName);
            usernameLabel.setText("@" + username);

            if (pendingRequestUserIds.contains(userId)) {
                showResultStatus(action, "Sending...", "status-sent");
            } else {
                switch (result.relationshipStatus()) {
                    case "FRIENDS" ->
                        showResultStatus(action, "Already friends", "status-friends");
                    case "OUTGOING_PENDING" ->
                        showResultStatus(action, "Request sent", "status-sent");
                    case "INCOMING_PENDING" ->
                        showResultStatus(action, "Sent you a request", "status-sent");
                    case "NONE" -> action.setOnAction(event -> {
                        if (showStyledConfirmation("Send friend request",
                                "Send a friend request to " + displayName + " (@" + username + ")?", "Send request")) {
                            sendRequestFromDialog(userId, action, dialogMessage);
                        }
                    });
                    default ->
                        showResultStatus(action, "Unavailable", "status-sent");
                }
            }
            return row;
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private boolean hasOutgoingRequest(String userId) {
        return sentRequestUserIds.contains(userId)
                || allOutgoingRequests.stream().anyMatch(request ->
                        request.recipient().id().equals(userId)
                                && "PENDING".equals(request.status()));
    }

    private String avatarClass(String userId) {
        int hash = userId == null ? 0 : userId.hashCode();
        return AVATAR_CLASSES[Math.floorMod(hash, AVATAR_CLASSES.length)];
    }

    private String lidClass(int index) {
        return LID_CLASSES[Math.floorMod(index, LID_CLASSES.length)];
    }

    private void showResultStatus(Button button, String text, String statusClass) {
        button.setText(text);
        button.getStyleClass().remove("accept-button");
        button.getStyleClass().addAll("status-pill", statusClass);
        button.setDisable(true);
    }

    private void sendRequestFromDialog(String userId, Button button, Label dialogMessage) {
        if (pendingRequestUserIds.contains(userId) || hasOutgoingRequest(userId)) {
            showResultStatus(button, "Request sent", "status-sent");
            return;
        }

        pendingRequestUserIds.add(userId);
        button.setDisable(true);
        button.setText("Sending...");
        dialogMessage.setText("");

        try {
            friendsApi.sendFriendRequest(userId).whenComplete((result, error) -> Platform.runLater(() -> {
                pendingRequestUserIds.remove(userId);

                if (error != null) {
                    button.setDisable(false);
                    button.setText("Add");
                    dialogMessage.setText(getErrorMessage(error));
                    return;
                }

                sentRequestUserIds.add(userId);
                showResultStatus(button, "Request sent", "status-sent");
                loadOutgoingRequests();
            }));
        } catch (RuntimeException error) {
            pendingRequestUserIds.remove(userId);
            button.setDisable(false);
            button.setText("Add");
            dialogMessage.setText(getErrorMessage(error));
        }
    }

    private void loadFriends() {
        reloadFriends(Math.max(FRIENDS_PAGE_SIZE, allFriends.size()));
    }

    private void reloadFriends(int targetCount) {
        int token = ++friendsLoadToken;
        allFriends.clear();
        friendsNextAfterId = 0;
        friendsHasMore = true;
        friendsTotalCount = 0;
        showLoading(friendsLoadingState, friendsErrorState, friendsGrid, emptyFriendsState, showMoreFriendsContainer);
        fetchFriends(targetCount, token);
    }

    private void fetchFriends(int targetCount, int token) {
        if (token != friendsLoadToken) return;
        if (allFriends.size() >= targetCount || !friendsHasMore) {
            friendsCount.setText(String.valueOf(friendsTotalCount));
            displayFriends(allFriends);
            showContent(friendsLoadingState, friendsErrorState);
            return;
        }

        int limit = Math.min(FRIENDS_PAGE_SIZE, targetCount - allFriends.size());
        try {
            friendsApi.listFriends(friendsNextAfterId, limit, friendsSearch).whenComplete((page, error) -> Platform.runLater(() -> {
                if (token != friendsLoadToken) return;
                if (error != null) {
                    showError(friendsLoadingState, friendsErrorState, friendsErrorMessage, error);
                    return;
                }

                allFriends.addAll(page.items());
                friendsTotalCount = page.totalCount();
                friendsHasMore = page.nextAfterId() != null;
                friendsNextAfterId = parseCursor(page.nextAfterId());
                fetchFriends(targetCount, token);
            }));
        } catch (RuntimeException error) {
            showError(friendsLoadingState, friendsErrorState, friendsErrorMessage, error);
        }
    }

    private void loadIncomingRequests() {
        reloadIncomingRequests(Math.max(REQUESTS_PAGE_SIZE, allIncomingRequests.size()));
    }

    private void reloadIncomingRequests(int targetCount) {
        int token = ++incomingLoadToken;
        allIncomingRequests.clear();
        incomingNextAfterId = 0;
        incomingHasMore = true;
        incomingTotalCount = 0;
        showLoading(incomingLoadingState, incomingErrorState, incomingRequests, noRequestsMessage, showMoreIncomingContainer);
        fetchIncomingRequests(targetCount, token);
    }

    private void fetchIncomingRequests(int targetCount, int token) {
        if (token != incomingLoadToken) return;
        if (allIncomingRequests.size() >= targetCount || !incomingHasMore) {
            displayIncomingRequests();
            showContent(incomingLoadingState, incomingErrorState);
            return;
        }

        int limit = Math.min(REQUESTS_PAGE_SIZE, targetCount - allIncomingRequests.size());
        try {
            friendRequestsApi.listIncomingRequests(incomingNextAfterId, limit).whenComplete((page, error) -> Platform.runLater(() -> {
                if (token != incomingLoadToken) return;
                if (error != null) {
                    showError(incomingLoadingState, incomingErrorState, incomingErrorMessage, error);
                    return;
                }

                allIncomingRequests.addAll(page.items());
                incomingTotalCount = page.totalCount();
                incomingHasMore = page.nextAfterId() != null;
                incomingNextAfterId = parseCursor(page.nextAfterId());
                fetchIncomingRequests(targetCount, token);
            }));
        } catch (RuntimeException error) {
            showError(incomingLoadingState, incomingErrorState, incomingErrorMessage, error);
        }
    }

    private void loadOutgoingRequests() {
        reloadOutgoingRequests(Math.max(REQUESTS_PAGE_SIZE, allOutgoingRequests.size()));
    }

    private void reloadOutgoingRequests(int targetCount) {
        int token = ++outgoingLoadToken;
        allOutgoingRequests.clear();
        outgoingNextAfterId = 0;
        outgoingHasMore = true;
        outgoingTotalCount = 0;
        showLoading(outgoingLoadingState, outgoingErrorState, outgoingRequests, noOutgoingRequestsMessage, showMoreOutgoingContainer);
        fetchOutgoingRequests(targetCount, token);
    }

    private void fetchOutgoingRequests(int targetCount, int token) {
        if (token != outgoingLoadToken) return;
        if (allOutgoingRequests.size() >= targetCount || !outgoingHasMore) {
            displayOutgoingRequests();
            showContent(outgoingLoadingState, outgoingErrorState);
            return;
        }

        int limit = Math.min(REQUESTS_PAGE_SIZE, targetCount - allOutgoingRequests.size());
        try {
            friendRequestsApi.listOutgoingRequests(outgoingNextAfterId, limit).whenComplete((page, error) -> Platform.runLater(() -> {
                if (token != outgoingLoadToken) return;
                if (error != null) {
                    showError(outgoingLoadingState, outgoingErrorState, outgoingErrorMessage, error);
                    return;
                }

                allOutgoingRequests.addAll(page.items());
                outgoingTotalCount = page.totalCount();
                outgoingHasMore = page.nextAfterId() != null;
                outgoingNextAfterId = parseCursor(page.nextAfterId());
                fetchOutgoingRequests(targetCount, token);
            }));
        } catch (RuntimeException error) {
            showError(outgoingLoadingState, outgoingErrorState, outgoingErrorMessage, error);
        }
    }

    private long parseCursor(String nextAfterId) {
        return nextAfterId == null ? 0 : Long.parseLong(nextAfterId);
    }

    private void displayIncomingRequests() {
        List<Friendship> visible = allIncomingRequests.stream()
                .filter(request -> "PENDING".equals(request.status())).toList();

        incomingRequests.getChildren().clear();
        requestCount.setText(String.valueOf(incomingTotalCount));
        showMoreIncomingContainer.setVisible(incomingHasMore);
        showMoreIncomingContainer.setManaged(incomingHasMore);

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
                .filter(request -> "PENDING".equals(request.status())).toList();

        outgoingRequests.getChildren().clear();
        outgoingRequestCount.setText(String.valueOf(outgoingTotalCount));
        showMoreOutgoingContainer.setVisible(outgoingHasMore);
        showMoreOutgoingContainer.setManaged(outgoingHasMore);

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
            lid.getStyleClass().add(lidClass(index));
            avatar.getStyleClass().removeIf(c -> c.startsWith("avatar-"));
            avatar.getStyleClass().add(avatarClass(otherUser.id()));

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
        if (!showStyledConfirmation("Accept friend request",
                "Accept the friend request from " + request.requester().displayName()
                        + " (@" + request.requester().username() + ")?", "Accept request")) return;

        int targetCount = allFriends.size() % FRIENDS_PAGE_SIZE == 0
                ? allFriends.size()
                : allFriends.size() + 1;

        try {
            friendRequestsApi.acceptRequest(request.id()).whenComplete((result, error) -> Platform.runLater(() -> {
                if (error != null) {
                    showMessage(getErrorMessage(error));
                    return;
                }
                loadIncomingRequests();
                reloadFriends(Math.max(FRIENDS_PAGE_SIZE, targetCount));
                showMessage("Friend request accepted.");
            }));
        } catch (RuntimeException error) {
            showMessage(getErrorMessage(error));
        }
    }

    private void declineRequest(Friendship request) {
        if (!showStyledConfirmation("Decline friend request",
                "Decline the friend request from " + request.requester().displayName()
                        + " (@" + request.requester().username() + ")?", "Decline request")) return;

        try {
            friendRequestsApi.declineRequest(request.id()).whenComplete((result, error) -> Platform.runLater(() -> {
                if (error != null) {
                    showMessage(getErrorMessage(error));
                    return;
                }
                loadIncomingRequests();
                showMessage("Friend request declined.");
            }));
        } catch (RuntimeException error) {
            showMessage(getErrorMessage(error));
        }
    }

    private void confirmCancel(Friendship request) {
        if (!showStyledConfirmation("Cancel friend request",
                "Cancel the friend request sent to " + request.recipient().displayName()
                        + " (@" + request.recipient().username() + ")?", "Cancel request")) return;

        try {
            friendRequestsApi.cancelRequest(request.id()).whenComplete((result, error) -> Platform.runLater(() -> {
                if (error != null) {
                    showMessage(getErrorMessage(error));
                    return;
                }
                sentRequestUserIds.remove(request.recipient().id());
                pendingRequestUserIds.remove(request.recipient().id());
                loadOutgoingRequests();
                showMessage("Friend request cancelled.");
            }));
        } catch (RuntimeException error) {
            showMessage(getErrorMessage(error));
        }
    }

    private void displayFriends(List<Friend> friends) {
        friendsGrid.getChildren().clear();
        showMoreFriendsContainer.setVisible(friendsHasMore);
        showMoreFriendsContainer.setManaged(friendsHasMore);

        int column = 0, row = 0;
        for (Friend friend : friends) {
            friendsGrid.add(createFriendCard(friend), column, row);
            if (++column == 4) {
                column = 0;
                row++;
            }
        }

        boolean hasFriends = !friends.isEmpty();
        if (!hasFriends) {
            emptyFriendsState.setText(!friendsSearch.isBlank()
                    ? "No friends match your search."
                    : "Your friend circle is waiting to grow.");
        }
        friendsGrid.setVisible(hasFriends);
        friendsGrid.setManaged(hasFriends);
        emptyFriendsState.setVisible(!hasFriends);
        emptyFriendsState.setManaged(!hasFriends);
    }

    private Parent createFriendCard(Friend friend) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("friend-card.fxml"));
            Parent card = loader.load();
            var namespace = loader.getNamespace();

            Label avatar = (Label) namespace.get("friendAvatar");
            Label name = (Label) namespace.get("friendName");
            Label username = (Label) namespace.get("friendUsername");
            Label birthday = (Label) namespace.get("friendBirthday");
            Button viewWishlistButton = (Button) namespace.get("viewWishlistButton");
            Button moreButton = (Button) namespace.get("moreButton");
                        Button messageButton = (Button) namespace.get("messageButton");
                        
            if (viewWishlistButton != null) {
                viewWishlistButton.setOnAction(event -> onViewWishlist.accept(friend));
            }
            
            if (messageButton != null) {
                messageButton.setOnAction(event -> onMessage.accept(friend));
            } 
            
            avatar.getStyleClass().removeIf(c -> c.startsWith("avatar-"));
            avatar.getStyleClass().add(avatarClass(friend.friend().id()));
            avatar.setText(getInitials(friend.friend().displayName()));
            name.setText(friend.friend().displayName());
            username.setText("@" + friend.friend().username());

            if (birthday != null) {
                String text = birthdayText(friend.friend().daysUntilBirthday());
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
                if (!sheets.contains(css)) sheets.add(css);
            });
            moreButton.setOnAction(event -> menu.show(moreButton, Side.BOTTOM, 0, 4));
            return card;
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    static String birthdayText(Integer days) {
        if (days == null) return null;
        if (days == 0) return "Birthday today";
        return "Birthday in " + days + (days == 1 ? " day" : " days");
    }

    private void confirmRemove(Friend friend) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("remove-friend-dialog.fxml"));
            Parent content = loader.load();
            var namespace = loader.getNamespace();

            Label avatar = (Label) namespace.get("removeAvatar");
            Label title = (Label) namespace.get("removeFriendName");
            Label removeMessage = (Label) namespace.get("removeMessage");
            Button closeButton = (Button) namespace.get("closeRemoveButton");
            Button cancelButton = (Button) namespace.get("cancelRemoveButton");
            Button confirmButton = (Button) namespace.get("confirmRemoveButton");

            String displayName = friend.friend().displayName();
            avatar.getStyleClass().removeIf(c -> c.startsWith("avatar-"));
            avatar.getStyleClass().add(avatarClass(friend.friend().id()));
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
                        loadFriends();
                        dialog.close();
                        showMessage("Friend removed successfully.");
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

        StackPane wrapper = new StackPane(content);
        wrapper.setPadding(new Insets(20));
        wrapper.setStyle("-fx-background-color: transparent;");

        Scene scene = new Scene(wrapper);
        scene.setFill(Color.TRANSPARENT);
        scene.getStylesheets().add(getClass().getResource("friends.css").toExternalForm());
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) stage.close();
        });
        stage.setScene(scene);
        return stage;
    }

    private boolean showStyledConfirmation(String titleText, String descriptionText, String confirmText) {
        return showDialog(titleText, descriptionText, confirmText, true);
    }
    private boolean showDialog(String titleText, String messageText, String okText, boolean withCancel) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("message-dialog.fxml"));
            DialogPane pane = loader.load();
            ((Label) loader.getNamespace().get("dialogTitle")).setText(titleText);
            ((Label) loader.getNamespace().get("dialogText")).setText(messageText);

            Button okButton = (Button) pane.lookupButton(ButtonType.OK);
            okButton.setText(okText);
            okButton.getStyleClass().add("dialog-primary-button");

            if (withCancel) {
                pane.lookupButton(ButtonType.CANCEL).getStyleClass().add("dialog-cancel-button");
            } else {
                pane.getButtonTypes().remove(ButtonType.CANCEL);
            }

            Dialog<ButtonType> dialog = new Dialog<>();
            dialog.setDialogPane(pane);
            dialog.setTitle(titleText);
            dialog.initOwner(friendSearchField.getScene().getWindow());

            return dialog.showAndWait().filter(button -> button == ButtonType.OK).isPresent();
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private String getInitials(String name) {
        if (name == null || name.isBlank()) return "?";
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) return parts[0].substring(0, 1).toUpperCase();
        return (parts[0].substring(0, 1) + parts[1].substring(0, 1)).toUpperCase();
    }

    private String firstName(String name) {
        if (name == null || name.isBlank()) return "this friend";
        return name.trim().split("\\s+")[0];
    }

    // The three lists (friends, incoming, outgoing) share these methods. Each call passes its own boxes.
    private void showLoading(VBox loadingBox, VBox errorBox, Node list, Node emptyText, Node showMoreBox) {
        show(loadingBox, true);
        show(errorBox, false);
        show(list, false);
        show(emptyText, false);
        show(showMoreBox, false);
    }

    private void showContent(VBox loadingBox, VBox errorBox) {
        show(loadingBox, false);
        show(errorBox, false);
    }

    private void showError(VBox loadingBox, VBox errorBox, Label errorLabel, Throwable error) {
        show(loadingBox, false);
        errorLabel.setText(getErrorMessage(error));
        show(errorBox, true);
    }

    private void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private String getErrorMessage(Throwable error) {
        Throwable cause = error;
        while ((cause instanceof CompletionException || cause instanceof ExecutionException) && cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause.getMessage() == null ? "Please try again." : cause.getMessage();
    }

    private void showMessage(String message) {
        if (friendSearchField.getScene() == null) return;
        showDialog("Friends", message, "OK", false);
    }
}
