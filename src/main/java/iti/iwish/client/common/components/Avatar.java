package iti.iwish.client.common.components;

import java.util.Locale;
import java.util.Objects;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;

/**
 * Round initials badge for a person, in the design's pastel tones. The tone is picked from the
 * username so the same person always looks the same across screens. Pair it with visible text.
 */
public class Avatar extends StackPane {
    private static final String[] TONES = {"avatar-coral", "avatar-mint", "avatar-violet", "avatar-yellow"};
    private final Label initials = new Label();
    private int letters = 2;

    public Avatar() {
        this(40);
    }

    public Avatar(double size) {
        getStyleClass().add("avatar");
        getStylesheets().add(ComponentStyles.url());
        initials.getStyleClass().add("avatar-initials");
        getChildren().add(initials);
        setAccessibleRole(AccessibleRole.IMAGE_VIEW);
        setFocusTraversable(false);
        setSize(size);
    }

    /** 40px and up use two headline initials; smaller avatars (message senders) use one label letter. */
    public final void setSize(double size) {
        setMinSize(size, size);
        setPrefSize(size, size);
        setMaxSize(size, size);
        letters = size >= 36 ? 2 : 1;
        getStyleClass().remove("avatar-small");
        if (letters == 1) getStyleClass().add("avatar-small");
    }

    /** @param displayName shown as initials; @param username stable key for the tone. */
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
