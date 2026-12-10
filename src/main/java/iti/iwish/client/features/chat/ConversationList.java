package iti.iwish.client.features.chat;

import iti.iwish.client.common.components.SearchField;
import iti.iwish.client.common.components.StateView;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Left panel: "Messages", Search chats, and the friends you have conversations with. */
public class ConversationList extends VBox {
    private final VBox rows = new VBox(8);
    private final ToggleGroup group = new ToggleGroup();
    private final StateView state = new StateView();
    private final ScrollPane scroller = new ScrollPane(rows);
    private final SearchField search = new SearchField("Search chats");
    private final List<ConversationRow> allRows = new ArrayList<>();
    private Consumer<Conversation> onSelect = conversation -> {};
    private boolean muted;

    public ConversationList() {
        getStyleClass().add("conversation-panel");
        setSpacing(16);

        Label heading = new Label("Messages");
        heading.getStyleClass().addAll("section-title", "conversation-heading");

        scroller.setFitToWidth(true);
        scroller.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroller.getStyleClass().add("conversation-scroller");
        VBox.setVgrow(scroller, Priority.ALWAYS);
        VBox.setVgrow(state, Priority.ALWAYS);

        // Selecting the open row again must not deselect it.
        group.selectedToggleProperty().addListener((observable, previous, selected) -> {
            if (selected == null && previous != null) group.selectToggle(previous);
            else if (!muted && selected instanceof ConversationRow row && selected != previous) onSelect.accept(row.conversation());
        });
        search.textProperty().addListener((observable, oldValue, query) -> applyFilter());

        getChildren().addAll(heading, search, state, scroller);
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

    /** Adds a conversation that was just opened from elsewhere, if the list doesn't have it yet. */
    public void addIfMissing(Conversation conversation) {
        if (allRows.stream().noneMatch(row -> row.conversation().id().equals(conversation.id()))) {
            addRow(conversation);
            applyFilter();
        }
    }

    /** Marks a row as open without firing the selection handler again. */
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
