package iti.iwish.client.common.components;

import javafx.beans.NamedArg;
import javafx.fxml.FXML;
import javafx.scene.Group;
import javafx.scene.layout.StackPane;

public final class Icon extends StackPane {
    @FXML private Group shapes;
    private final String name;
    private final double size;

    public Icon(@NamedArg("name") String name, @NamedArg(value = "size", defaultValue = "24") double size) {
        this.name = name;
        this.size = size;
        FxmlComponent.load(this, "icon-" + name + ".fxml");
        double scale = size / 24.0;
        shapes.setScaleX(scale);
        shapes.setScaleY(scale);
        setMinSize(size, size);
        setPrefSize(size, size);
        setMaxSize(size, size);
    }

    public String getName() { return name; }
    public double getSize() { return size; }

    public static Icon search(double size) { return new Icon("search", size); }
    public static Icon send(double size) { return new Icon("send", size); }
    public static Icon smile(double size) { return new Icon("smile", size); }
}
