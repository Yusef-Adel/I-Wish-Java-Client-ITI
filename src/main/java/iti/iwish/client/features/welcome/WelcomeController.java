package iti.iwish.client.features.welcome;

import javafx.fxml.FXML;

public final class WelcomeController {
    private final Runnable onGetStarted;
    private final Runnable onLogIn;

    public WelcomeController(Runnable onGetStarted, Runnable onLogIn) {
        this.onGetStarted = onGetStarted;
        this.onLogIn = onLogIn;
    }

    @FXML private void getStarted() { onGetStarted.run(); }
    @FXML private void logIn() { onLogIn.run(); }
}
