package iti.iwish.client.features.chat;

import iti.iwish.client.common.components.SearchField;
import iti.iwish.client.common.components.StateView;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
    private Map<String, List<Message>> history = Map.of();
    private SecretChat open;
    private long nextId = 1000;

    @FXML
    private void initialize() {
        thread.setShowSenderNames(true);
        composer.setOnSend(this::send);
        search.textProperty().addListener((observable, old, query) -> applyFilter());
        group.selectedToggleProperty().addListener((observable, previous, selected) -> {
            if (selected == null && previous != null) group.selectToggle(previous);
            else if (selected instanceof SecretChatRow row && selected != previous) open(row.chat());
        });
        show(SecretChatSamples.chats(), SecretChatSamples.history());
    }

    public void show(List<SecretChat> chats, Map<String, List<Message>> messages) {
        history = new java.util.HashMap<>(messages);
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
        composer.setDisable(false);
        thread.reset(SecretChatSamples.YOU.id());
        thread.append(history.getOrDefault(chat.id(), List.of()));
        if (thread.isEmpty()) {
            threadState.showEmpty("Start planning", "Say something about the " + chat.itemName() + ".");
        } else {
            threadState.hide();
        }
    }

    private void closeChat() {
        open = null;
        header.setChat(null);
        showNote(false);
        composer.setDisable(true);
        thread.reset(SecretChatSamples.YOU.id());
        threadState.showEmpty("No secret chats yet", "Start one from a friend's wish item.");
    }

    private void send(String body) {
        Message message = new Message(String.valueOf(nextId++), open.id(), SecretChatSamples.YOU, body, Instant.now());
        List<Message> messages = new ArrayList<>(history.getOrDefault(open.id(), List.of()));
        messages.add(message);
        history.put(open.id(), messages);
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
