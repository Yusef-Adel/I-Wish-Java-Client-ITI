package iti.iwish.client.common.navigation;

import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** One signed-in navigation shell. Feature owners add actions; features own their content/lifecycle. */
public final class AppShellController {
    @FXML private VBox navigation;
    @FXML private StackPane featureHost;
    @FXML private Label currentUser;
    @FXML private Label screenTitle;
    private final String displayName;
    private final Runnable logout;

    public AppShellController(String displayName, Runnable logout) {
        this.displayName = displayName;
        this.logout = logout;
    }

    @FXML private void initialize() { currentUser.setText(displayName); }
    @FXML private void signOut() { logout.run(); }

    public void addNavigation(String title, Runnable action) {
        Button button = new Button(title);
        button.getStyleClass().add("nav-item");
        button.setMaxWidth(Double.MAX_VALUE);
        button.setOnAction(event -> action.run());
        navigation.getChildren().add(button);
    }

    public void show(String title, Parent content) {
        screenTitle.setText(title);
        featureHost.getChildren().setAll("Home".equals(title)
                ? iti.iwish.client.common.styles.ConfettiBackground.wrap(content) : content);
        for (var node : navigation.getChildren()) {
            Button button = (Button) node;
            button.getStyleClass().remove("primary");
            if (button.getText().equals(title)) button.getStyleClass().add("primary");
        }
    }

}
