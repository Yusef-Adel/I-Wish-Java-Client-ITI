package iti.iwish.client.features.accounts;

import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.auth.SessionUser;
import iti.iwish.client.common.http.ApiException;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;

/** One centered account form; application composition/navigation belongs to ClientApplication. */
public final class AccountsController implements AutoCloseable {
    @FXML private TextField serverUrl;
    @FXML private TextField username;
    @FXML private TextField displayName;
    @FXML private TextField email;
    @FXML private PasswordField password;
    @FXML private TextField visiblePassword;
    @FXML private PasswordField confirmPassword;
    @FXML private TextField visibleConfirmation;
    @FXML private CheckBox showPassword;
    @FXML private Label usernameLabel;
    @FXML private Label displayNameLabel;
    @FXML private Label emailLabel;
    @FXML private Label passwordLabel;
    @FXML private Label confirmationLabel;
    @FXML private Label title;
    @FXML private Label subtitle;
    @FXML private Label status;
    @FXML private Label modePrompt;
    @FXML private Button submitButton;
    @FXML private Hyperlink modeToggle;
    @FXML private VBox formFields;
    @FXML private VBox registrationFields;
    @FXML private VBox confirmationBox;
    private final AccountsApi api;
    private final ClientSession session;
    private final Consumer<Boolean> onSignedIn;
    private String registeredUserId;
    private String registeredServer;
    private boolean registration;
    private boolean closed;
    private long operation;

    public AccountsController(AccountsApi api,ClientSession session,Runnable onSignedIn) {
        this(api,session,ignored->onSignedIn.run());
    }

    public AccountsController(AccountsApi api,ClientSession session,Consumer<Boolean> onSignedIn) {
        this.api=api; this.session=session; this.onSignedIn=onSignedIn;
    }

    @FXML private void initialize() {
        serverUrl.setText(session.serverUrl());
        usernameLabel.setLabelFor(username);displayNameLabel.setLabelFor(displayName);emailLabel.setLabelFor(email);
        visiblePassword.textProperty().bindBidirectional(password.textProperty());
        visibleConfirmation.textProperty().bindBidirectional(confirmPassword.textProperty());
        showPassword.selectedProperty().addListener((o,before,after)->updateVisibility());
        updateMode();updateVisibility();
    }

    @FXML private void toggleMode() {
        registration=!registration;updateMode();status.setText("");
    }

    public void showRegistration() { registration=true;updateMode(); }

    private void updateMode() {
        registrationFields.setVisible(registration);registrationFields.setManaged(registration);
        confirmationBox.setVisible(registration);confirmationBox.setManaged(registration);
        title.setText(registration?"Create your account":"Welcome back");
        subtitle.setText(registration?"Start making wishes together":"Log in to see your wishes");
        submitButton.setText(registration?"Create account":"Log in");
        modePrompt.setText(registration?"Already have an account?":"New here?");
        modeToggle.setText(registration?"Log in":"Create an account");
        clearPasswords();
    }

    private void updateVisibility() {
        boolean show=showPassword.isSelected();
        password.setVisible(!show);password.setManaged(!show);visiblePassword.setVisible(show);visiblePassword.setManaged(show);
        confirmPassword.setVisible(!show);confirmPassword.setManaged(!show);visibleConfirmation.setVisible(show);visibleConfirmation.setManaged(show);
        passwordLabel.setLabelFor(show?visiblePassword:password);
        confirmationLabel.setLabelFor(show?visibleConfirmation:confirmPassword);
    }

    @FXML private void submit() {
        if (closed || submitButton.isDisabled()) return;
        try {
            session.setServerUrl(serverUrl.getText());
            if (username.getText().isBlank() || password.getText().isEmpty()) throw new IllegalArgumentException("Enter your username and password.");
            if (registration) {
                if (!username.getText().strip().matches("[A-Za-z0-9_]{3,32}")) throw new IllegalArgumentException("Choose a username with 3–32 letters, digits or underscores.");
                if (displayName.getText().isBlank() || email.getText().isBlank()) throw new IllegalArgumentException("Enter your display name and email.");
                int length=password.getText().codePointCount(0,password.getText().length());
                if (length<8 || length>128) throw new IllegalArgumentException("Use a password with 8–128 characters.");
                if (!password.getText().equals(confirmPassword.getText())) throw new IllegalArgumentException("The passwords do not match.");
            }
        } catch (IllegalArgumentException invalid) { showError(invalid.getMessage());return; }
        boolean creating=registration;long current=++operation;
        busy(true);status.getStyleClass().removeAll("error-text","success-text");
        status.setText(creating?"Creating your account…":"Logging in…");
        final CompletableFuture<SessionUser> request;
        try {
            request=creating?api.register(username.getText(),email.getText(),displayName.getText(),password.getText())
                    :api.login(username.getText(),password.getText());
        } catch (RuntimeException error) { busy(false);clearPasswords();showError(safeMessage(error));return; }
        request.whenComplete((user,error)->Platform.runLater(()->{
            if(closed || operation!=current) return;
            busy(false);clearPasswords();
            if(error!=null) { showError(safeMessage(error));return; }
            if(creating) {
                registeredUserId=user.id();
                registeredServer=session.serverUrl();
                registration=false;updateMode();username.setText(user.username());
                status.getStyleClass().add("success-text");status.setText("Account created. Log in to start wishing together.");
                password.requestFocus();
            } else {
                status.setText("");
                boolean firstSignIn=user.id().equals(registeredUserId) && session.serverUrl().equals(registeredServer);
                registeredUserId=null;
                registeredServer=null;
                onSignedIn.accept(firstSignIn);
            }
        }));
    }

    private void busy(boolean value) {
        formFields.setDisable(value);serverUrl.setDisable(value);submitButton.setDisable(value);modeToggle.setDisable(value);
    }
    private void clearPasswords() { password.clear();confirmPassword.clear();showPassword.setSelected(false); }
    private void showError(String text) { status.getStyleClass().removeAll("success-text");if(!status.getStyleClass().contains("error-text")) status.getStyleClass().add("error-text");status.setText(text); }
    private static String safeMessage(Throwable error) {
        while(error.getCause()!=null && (error instanceof java.util.concurrent.CompletionException || error instanceof java.util.concurrent.ExecutionException)) error=error.getCause();
        if(error instanceof ApiException) return error.getMessage();
        if(error instanceof java.util.concurrent.CancellationException) return "The sign-in context changed. Try again.";
        return "Cannot reach the server. Check the server address and try again.";
    }
    @Override public void close() { closed=true;operation++;clearPasswords(); }
}
