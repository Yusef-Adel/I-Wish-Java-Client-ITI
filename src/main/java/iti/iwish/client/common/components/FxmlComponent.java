package iti.iwish.client.common.components;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;
import java.util.Objects;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;

public final class FxmlComponent {
    private FxmlComponent() {}

    public static void load(Node component, String fxml) {
        URL url = Objects.requireNonNull(component.getClass().getResource(fxml),
                () -> "Missing " + fxml + " for " + component.getClass().getSimpleName());
        FXMLLoader loader = new FXMLLoader(url);
        loader.setRoot(component);
        loader.setController(component);
        try {
            loader.load();
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot load " + fxml, failure);
        }
    }
}
