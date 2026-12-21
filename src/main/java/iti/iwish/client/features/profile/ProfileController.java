package iti.iwish.client.features.profile;

import iti.iwish.client.common.auth.ClientSession;
import iti.iwish.client.common.auth.SessionUser;
import iti.iwish.client.common.http.ApiException;
import iti.iwish.client.common.styles.AppTheme;
import java.io.ByteArrayInputStream;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.Month;
import java.time.Year;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.stage.FileChooser;
import javafx.stage.Window;

public final class ProfileController implements AutoCloseable {
    private final ProfileApi api;
    private final ClientSession session;
    private final Runnable logout;
    private final Consumer<String> nameChanged;
    private final long revision;
    private final String origin;
    private boolean closed;
    private boolean busy;
    private boolean hasPhoto;
    private Function<Window, Path> photoPicker=this::choosePhoto;
    private Profile profile;
    private int operation;
    private Dialog<Void> passwordDialog;
    @FXML private VBox summary, form;
    @FXML private Label status, initial, summaryName, summaryEmail, wishes, friends, gifts;
    @FXML private TextField email, username, displayName, phone;
    @FXML private ComboBox<Month> month;
    @FXML private ComboBox<Integer> day, year;
    @FXML private ImageView photoView;
    @FXML private Button retry, save, changePhoto, removePhoto, password;

    public ProfileController(ProfileApi api, ClientSession session, Runnable logout, Consumer<String> nameChanged) {
        this.api=api; this.session=session; this.logout=logout; this.nameChanged=nameChanged;
        var snapshot=session.snapshot().orElseThrow(); revision=snapshot.revision(); origin=snapshot.serverUrl();
    }
    @FXML private void initialize() {
        photoView.setClip(new Circle(39,39,39));
        status.managedProperty().bind(status.textProperty().isNotEmpty());
        status.visibleProperty().bind(status.textProperty().isNotEmpty());
        month.getItems().setAll(Month.values());
        for (int i=1;i<=31;i++) day.getItems().add(i);
        for (int i=Year.now().getValue();i>=1900;i--) year.getItems().add(i);
        month.setAccessibleText("Birth month"); day.setAccessibleText("Birth day"); year.setAccessibleText("Birth year");
        status.setText("Loading your profile…"); setBusy(true); loadProfile();
    }
    private boolean current() {
        var snapshot=session.snapshot();
        return !closed && snapshot.isPresent() && snapshot.orElseThrow().revision()==revision
                && snapshot.orElseThrow().serverUrl().equals(origin);
    }
    @FXML private void loadProfile() {
        if (!current()) return;
        int request=++operation; retry.setVisible(false);retry.setManaged(false);
        status.setText("Loading your profile…");setBusy(true);
        api.get().whenComplete((value,error)->Platform.runLater(()->{
            if (!current() || request!=operation) return;
            setBusy(false);
            if (error!=null) { fail(error); retry.setVisible(true);retry.setManaged(true); return; }
            show(value); status.setText("");
        }));
    }
    private void show(Profile value) {
        profile=value;
        hasPhoto=value.hasPhoto();
        email.setText(value.email()); username.setText(value.username());displayName.setText(value.displayName());
        phone.setText(value.phone()==null?"":value.phone());
        month.setValue(null);day.setValue(null);year.setValue(null);
        if (value.birthDate()!=null) {
            try { LocalDate date=LocalDate.parse(value.birthDate());month.setValue(date.getMonth());day.setValue(date.getDayOfMonth());year.setValue(date.getYear()); }
            catch (RuntimeException ignored) { status.setText("The saved birthdate could not be displayed."); }
        }
        summaryName.setText(value.displayName());summaryEmail.setText(value.email());
        String text=value.displayName().isBlank()?"?":value.displayName().substring(0,value.displayName().offsetByCodePoints(0,1)).toUpperCase();
        initial.setText(text);
        wishes.setText(Long.toString(value.wishCount()));friends.setText(Long.toString(value.friendCount()));
        gifts.setText(Long.toString(value.giftsChippedInCount()));
        photoView.setImage(null);initial.setVisible(true);removePhoto.setDisable(busy || !hasPhoto);
        if (value.hasPhoto()) loadPhoto();
    }
    private void loadPhoto() {
        int request=operation;
        api.photo().whenComplete((bytes,error)->Platform.runLater(()->{
            if (!current() || request!=operation) return;
            if (error==null) {
                Image image=new Image(new ByteArrayInputStream(bytes),90,90,true,true);
                if (!image.isError()) { photoView.setImage(image);initial.setVisible(false); }
            } else if (!(cause(error) instanceof ApiException apiError && apiError.status()==404)) {
                status.setText("Photo could not be loaded. You can retry opening this profile.");
            }
        }));
    }
    @FXML private void save() {
        if (!current() || busy || profile==null) return;
        String name=displayName.getText().strip(), number=phone.getText().strip();
        if (name.isBlank() || name.codePointCount(0,name.length())>80 || name.codePoints().anyMatch(Character::isISOControl)) {
            status.setText("Enter a display name of up to 80 characters.");return;
        }
        if (!number.isEmpty() && (number.length()>32 || !number.matches("[0-9+() -]+")
                || number.chars().filter(Character::isDigit).count()<7
                || number.chars().filter(Character::isDigit).count()>15)) {
            status.setText("Enter 7 to 15 phone digits using +, spaces, parentheses or hyphens.");return;
        }
        String birth=null;
        int chosen=(month.getValue()!=null?1:0)+(day.getValue()!=null?1:0)+(year.getValue()!=null?1:0);
        if (chosen!=0 && chosen!=3) {status.setText("Select a month, day and year, or leave birthdate blank.");return;}
        if (chosen==0 && profile.birthDate()!=null) {status.setText("Birthdate cannot be cleared once saved.");return;}
        if (chosen==3) {
            try {
                LocalDate date=LocalDate.of(year.getValue(),month.getValue(),day.getValue());
                if (date.isAfter(LocalDate.now()) || date.getYear()<1900) throw new DateTimeException("outside range");
                birth=date.toString();
            } catch (DateTimeException ex) {status.setText("Choose a valid birthdate between 1900 and today.");return;}
        }
        int request=++operation;setBusy(true);status.setText("Saving changes…");
        api.save(name,number.isBlank()?null:number,birth).whenComplete((value,error)->Platform.runLater(()->{
            if (!current() || request!=operation) return;
            setBusy(false);
            if (error!=null) {fail(error);return;}
            if (!session.updateUserIfCurrent(revision,new SessionUser(value.id(),value.username(),value.email(),value.displayName()))) return;
            show(value);nameChanged.accept(value.displayName());status.setText("Changes saved.");
        }));
    }
    @FXML private void changePhoto() {
        if (!current() || busy) return;
        Path file=photoPicker.apply(changePhoto.getScene().getWindow());if (file==null) return;
        int request=++operation;setBusy(true);status.setText("Preparing photo…");
        api.upload(file).whenComplete((ignored,error)->Platform.runLater(()->{
            if (!current() || request!=operation) return;
            if (error!=null) {setBusy(false);fail(error);return;}
            hasPhoto=true;
            setBusy(false);
            status.setText("Photo updated.");loadPhoto();
        }));
    }
    private Path choosePhoto(Window owner) {
        FileChooser chooser=new FileChooser();chooser.setTitle("Choose a profile photo");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JPEG or PNG","*.jpg","*.jpeg","*.png"));
        var file=chooser.showOpenDialog(owner);return file==null?null:file.toPath();
    }
    void setPhotoPicker(Function<Window, Path> picker) { photoPicker=picker; }
    @FXML private void removePhoto() {
        if (!current() || busy) return;
        int request=++operation;setBusy(true);status.setText("Removing photo…");
        api.removePhoto().whenComplete((ignored,error)->Platform.runLater(()->{
            if (!current() || request!=operation) return;
            if (error!=null) {setBusy(false);fail(error);return;}
            hasPhoto=false;
            setBusy(false);
            photoView.setImage(null);initial.setVisible(true);status.setText("Photo removed.");
        }));
    }
    @FXML private void changePassword() {
        if (!current() || busy) return;
        Dialog<Void> dialog=new Dialog<>();passwordDialog=dialog;dialog.setTitle("Change password");
        dialog.initOwner(password.getScene().getWindow());
        PasswordField oldField=new PasswordField(),newField=new PasswordField(),confirm=new PasswordField();
        oldField.setPromptText("Current password");newField.setPromptText("New password");confirm.setPromptText("Confirm new password");
        Label error=new Label();error.getStyleClass().add("error-text");error.setWrapText(true);
        VBox content=new VBox(8,new Label("Current password"),oldField,new Label("New password"),newField,
            new Label("Confirm new password"),confirm,error);
        dialog.getDialogPane().setContent(content);
        ButtonType change=new ButtonType("Change password",ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(change,ButtonType.CANCEL);
        AppTheme.apply(dialog.getDialogPane());
        Button submit=(Button)dialog.getDialogPane().lookupButton(change);
        submit.addEventFilter(javafx.event.ActionEvent.ACTION,event->{
            int length=newField.getText().codePointCount(0,newField.getText().length());
            if (oldField.getText().isBlank()) {error.setText("Enter your current password.");event.consume();return;}
            if (length<8 || length>128) {error.setText("Use 8 to 128 characters for the new password.");event.consume();return;}
            if (!newField.getText().equals(confirm.getText())) {error.setText("New passwords do not match.");event.consume();return;}
            event.consume();submit.setDisable(true);error.setText("Changing password…");
            api.changePassword(oldField.getText(),newField.getText()).whenComplete((ignored,failure)->Platform.runLater(()->{
                if (closed) {dialog.close();return;}
                Arrays.fill(oldField.getText().toCharArray(),'\0');oldField.clear();newField.clear();confirm.clear();
                if (failure==null) {dialog.close();return;}
                submit.setDisable(false);
                Throwable cause=cause(failure);
                error.setText(cause instanceof ApiException ex ? ex.getMessage() : "Could not change password. Please try again.");
            }));
        });
        dialog.setOnHidden(event -> passwordDialog=null);
        dialog.show();
    }
    @FXML private void signOut() { logout.run(); }
    private void setBusy(boolean value) {
        busy=value;save.setDisable(value);changePhoto.setDisable(value);password.setDisable(value);
        removePhoto.setDisable(value || !hasPhoto);
    }
    private void fail(Throwable error) {
        Throwable problem=cause(error);
        status.setText(problem instanceof ApiException ex ? ex.getMessage()
            : problem instanceof IllegalArgumentException ? problem.getMessage()
            : "Could not reach the server. Please try again.");
    }
    private static Throwable cause(Throwable error) {while (error instanceof CompletionException && error.getCause()!=null) error=error.getCause();return error;}
    @Override public void close() {closed=true;operation++;if(passwordDialog!=null) passwordDialog.close();}
}
