package iti.iwish.client.common.components;

import java.util.Locale;
import java.util.Objects;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;

public class Avatar extends StackPane {
    private static final String[] TONES = {"avatar-coral", "avatar-mint", "avatar-violet", "avatar-yellow"};
    @FXML private Label initials;
    private int letters = 2;
    private double size;

    public Avatar() {
        this(40);
    }

    public Avatar(double size) {
        FxmlComponent.load(this, "avatar.fxml");
        initials.setText("");
        setSize(size);
    }

    public final void setSize(double size) {
        this.size = size;
        setMinSize(size, size);
        setPrefSize(size, size);
        setMaxSize(size, size);
        letters = size >= 36 ? 2 : 1;
        getStyleClass().remove("avatar-small");
        if (letters == 1) getStyleClass().add("avatar-small");
    }

    public final double getSize() { return size; }

    public void setPerson(String displayName, String username) {
        initials.setText(initialsOf(displayName, letters));
        getStyleClass().removeAll(TONES);
        getStyleClass().add(TONES[Math.floorMod(Objects.requireNonNullElse(username, "").toLowerCase(Locale.ROOT).hashCode(), TONES.length)]);
        setAccessibleText(displayName);
    }

    static String initialsOf(String name, int letters) {
        if (name == null || name.isBlank()) return "?";
        String[] parts = name.trim().split("\\s+");
        StringBuilder result = new StringBuilder().appendCodePoint(parts[0].codePointAt(0));
        if (letters > 1 && parts.length > 1) result.appendCodePoint(parts[parts.length - 1].codePointAt(0));
        return result.toString().toUpperCase(Locale.ROOT);
    }
}
