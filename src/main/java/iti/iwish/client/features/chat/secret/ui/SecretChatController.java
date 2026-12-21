package iti.iwish.client.features.chat.secret.ui;

import iti.iwish.client.common.components.SearchField;
import iti.iwish.client.common.components.StateView;
import iti.iwish.client.features.chat.secret.model.SecretChat;
import iti.iwish.client.features.chat.shared.model.Message;
import iti.iwish.client.features.chat.shared.ui.MessageComposer;
import iti.iwish.client.features.chat.shared.ui.MessageThread;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.VBox;

public final class SecretChatController {
    @FXML private SearchField search;
    @FXML private StateView listState;
    @FXML private ScrollPane scroller;
    @FXML private VBox rows;
    @FXML private SecretChatHeader header;
    @FXML private Label privacyNote;
    @FXML private MessageThread thread;
    @FXML private StateView threadState;
    @FXML private MessageComposer composer;

    private final ToggleGroup group = new ToggleGroup();
    private final List<SecretChatRow> allRows = new ArrayList<>();
    private final Map<String, List<Message>> sent = new HashMap<>();
    private Function<String, CompletableFuture<List<Message>>> historyLoader;
    private int latestRequest;
    private SecretChat open;
    private long nextId = 1000;

    @FXML
    private void initialize() {
        thread.setShowSenderNames(true);
        composer.setOnSend(this::send);
        search.textProperty().addListener((observable, old, query) -> applyFilter());
        group.selectedToggleProperty().addListener((observable, previous, selected) -> {
            if (selected == null && allRows.contains(previous)) group.selectToggle(previous);
            else if (selected instanceof SecretChatRow row && selected != previous) open(row.chat());
        });
        show(SecretChatSamples.chats(), SecretChatSamples.loader());
    }

    public void show(List<SecretChat> chats, Function<String, CompletableFuture<List<Message>>> loader) {
        historyLoader = loader;
        sent.clear();
        allRows.clear();
        group.getToggles().clear();
        for (SecretChat chat : chats) {
            SecretChatRow row = new SecretChatRow(chat);
            row.setToggleGroup(group);
            allRows.add(row);
        }
        closeChat();
        applyFilter();
        if (!allRows.isEmpty()) group.selectToggle(allRows.get(0));
    }

    private void open(SecretChat chat) {
        open = chat;
        header.setChat(chat);
        privacyNote.setText(chat.owner().displayName() + " cannot see this chat or its history.");
        showNote(true);
        composer.clear();
        loadHistory(chat);
    }

    private void loadHistory(SecretChat chat) {
        int request = ++latestRequest;
        composer.setDisable(true);
        thread.reset(SecretChatSamples.YOU);
        thread.setVisible(false);
        threadState.showLoading("Loading messages…");
        historyLoader.apply(chat.id()).whenComplete((messages, error) -> Platform.runLater(() -> {
            if (request != latestRequest) return;
            if (error != null) {
                threadState.showError("Couldn't load this chat's history.", () -> loadHistory(chat));
                return;
            }
            List<Message> all = new ArrayList<>(messages);
            all.addAll(sent.getOrDefault(chat.id(), List.of()));
            thread.setVisible(true);
            thread.append(all);
            thread.scrollToBottom();
            composer.setDisable(false);
            if (thread.isEmpty()) {
                threadState.showEmpty("Start planning", "Say something about the " + chat.itemName() + ".");
            } else {
                threadState.hide();
            }
        }));
    }

    private void closeChat() {
        open = null;
        latestRequest++;
        header.setChat(null);
        showNote(false);
        composer.setDisable(true);
        thread.reset(SecretChatSamples.YOU);
        threadState.showEmpty("No secret chats yet", "Start one from a friend's wish item.");
    }

    private void send(String body) {
        Message message = new Message(String.valueOf(nextId++), open.id(), SecretChatSamples.YOU, body, Instant.now());
        sent.computeIfAbsent(open.id(), id -> new ArrayList<>()).add(message);
        composer.clear();
        threadState.hide();
        thread.append(List.of(message));
    }

    private void showNote(boolean shown) {
        privacyNote.setVisible(shown);
        privacyNote.setManaged(shown);
    }

    private void applyFilter() {
        String query = search.getText() == null ? "" : search.getText();
        rows.getChildren().setAll(allRows.stream().filter(row -> row.matches(query)).toList());
        boolean empty = rows.getChildren().isEmpty();
        scroller.setVisible(!empty);
        scroller.setManaged(!empty);
        if (allRows.isEmpty()) listState.showEmpty("No secret chats", "Gift plans with friends appear here.");
        else if (empty) listState.showEmpty("No chats match", "Try another gift or friend.");
        else listState.hide();
    }
}
