package iti.iwish.client.common.styles;

import java.util.List;
import java.util.Objects;
import javafx.scene.Scene;
import javafx.scene.control.DialogPane;
import javafx.scene.text.Font;

/** Apply on the JavaFX thread before showing a Scene or Dialog. Fonts are bundled for offline use. */
public final class AppTheme {
    private static final List<String> FONTS = List.of("IWishDisplay-Bold.ttf", "IWishDisplay-ExtraBold.ttf",
            "IWishBody-Regular.ttf", "IWishBody-SemiBold.ttf", "IWishAmount-SemiBold.ttf");
    private AppTheme() {}

    public static void apply(Scene scene) {
        loadFonts();
        String css = stylesheet();
        if (!scene.getStylesheets().contains(css)) scene.getStylesheets().add(css);
    }

    public static void apply(DialogPane dialog) {
        loadFonts();
        String css = stylesheet();
        if (!dialog.getStylesheets().contains(css)) dialog.getStylesheets().add(css);
    }

    private static String stylesheet() {
        return Objects.requireNonNull(AppTheme.class.getResource("app.css"), "Missing app.css").toExternalForm();
    }

    private static void loadFonts() {
        for (String name : FONTS) {
            try (var stream = Objects.requireNonNull(
                    AppTheme.class.getResourceAsStream("/iti/iwish/client/common/fonts/" + name), name)) {
                if (Font.loadFont(stream, 14) == null) throw new IllegalStateException("Could not load font: " + name);
            } catch (java.io.IOException error) {
                throw new IllegalStateException("Could not read font: " + name, error);
            }
        }
    }
}
