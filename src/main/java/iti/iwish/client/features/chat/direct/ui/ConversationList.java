package iti.iwish.client.features.chat.direct.ui;

import iti.iwish.client.common.components.FxmlComponent;
import iti.iwish.client.common.components.SearchField;
import iti.iwish.client.common.components.StateView;
import iti.iwish.client.features.chat.shared.model.Conversation;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javafx.fxml.FXML;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.VBox;

public class ConversationList extends VBox {
    private final ToggleGroup group = new ToggleGroup();
    @FXML private VBox rows;
    @FXML private StateView state;
    @FXML private ScrollPane scroller;
    @FXML private SearchField search;
    private final List<ConversationRow> allRows = new ArrayList<>();
    private Consumer<Conversation> onSelect = conversation -> {};
    private boolean muted;

    public ConversationList() {
        FxmlComponent.load(this, "conversation-list.fxml");

        group.selectedToggleProperty().addListener((observable, previous, selected) -> {
            if (selected == null && previous != null && !muted) group.selectToggle(previous);
            else if (!muted && selected instanceof ConversationRow row && selected != previous) onSelect.accept(row.conversation());
        });
        search.textProperty().addListener((observable, oldValue, query) -> applyFilter());
    }

    public void setOnSelect(Consumer<Conversation> handler) {
        onSelect = handler == null ? conversation -> {} : handler;
    }

    public void showLoading() {
        clearRows();
        showState();
        state.showLoading("Loading your conversations…");
    }

    public void showError(String message, Runnable retry) {
        clearRows();
        showState();
        state.showError(message, retry);
    }

    public void setConversations(List<Conversation> conversations) {
        clearRows();
        for (Conversation conversation : conversations) addRow(conversation);
        applyFilter();
    }

    public void addIfMissing(Conversation conversation) {
        if (allRows.stream().noneMatch(row -> row.conversation().id().equals(conversation.id()))) {
            addRow(conversation);
            applyFilter();
        }
    }

    public void select(String conversationId) {
        muted = true;
        try {
            for (ConversationRow row : allRows) {
                if (row.conversation().id().equals(conversationId)) row.setSelected(true);
            }
        } finally {
            muted = false;
        }
    }

    /** No row selected, e.g. while another chat is opening. */
    public void clearSelection() {
        muted = true;
        try {
            group.selectToggle(null);
        } finally {
            muted = false;
        }
    }

    public SearchField searchField() { return search; }
    public StateView stateView() { return state; }

    private void addRow(Conversation conversation) {
        ConversationRow row = new ConversationRow(conversation);
        row.setToggleGroup(group);
        allRows.add(row);
    }

    private void clearRows() {
        allRows.clear();
        rows.getChildren().clear();
        group.getToggles().clear();
    }

    private void applyFilter() {
        String query = search.getText() == null ? "" : search.getText();
        rows.getChildren().setAll(allRows.stream().filter(row -> row.matches(query)).toList());
        if (allRows.isEmpty()) {
            showState();
            state.showEmpty("No conversations yet", "Start a chat from a friend's profile and it will appear here.");
        } else if (rows.getChildren().isEmpty()) {
            showState();
            state.showEmpty("No chats match", "Try a different name or username.");
        } else {
            state.hide();
            scroller.setVisible(true);
            scroller.setManaged(true);
        }
    }

    private void showState() {
        scroller.setVisible(false);
        scroller.setManaged(false);
    }
}
