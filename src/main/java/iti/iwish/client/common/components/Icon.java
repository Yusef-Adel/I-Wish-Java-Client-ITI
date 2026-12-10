package iti.iwish.client.common.components;

import javafx.scene.Group;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.Shape;
import javafx.scene.shape.StrokeLineCap;

/**
 * Small line icons drawn with JavaFX shapes (the app bundles no icon font). Drawn on a 24×24 grid
 * and scaled. Color comes from CSS: outline parts use class icon-line, solid parts icon-fill.
 * Icons are decorative: give the button that holds one an accessible text.
 */
public final class Icon extends StackPane {
    private Icon(double size, Shape... shapes) {
        getStyleClass().add("icon");
        getStylesheets().add(ComponentStyles.url());
        Group group = new Group(shapes);
        double scale = size / 24.0;
        group.setScaleX(scale);
        group.setScaleY(scale);
        // A Group scales around its center, so wrap it in a fixed box of the final size.
        setMinSize(size, size);
        setPrefSize(size, size);
        setMaxSize(size, size);
        getChildren().add(group);
        setMouseTransparent(true);
        setFocusTraversable(false);
    }

    public static Icon search(double size) {
        Circle lens = line(new Circle(10.5, 10.5, 6.5));
        Line handle = line(new Line(15.5, 15.5, 20.5, 20.5));
        return new Icon(size, lens, handle);
    }

    public static Icon send(double size) {
        SVGPath plane = new SVGPath();
        plane.setContent("M3.4 20.4 L20.85 12.92 C21.66 12.57 21.66 11.43 20.85 11.08 L3.4 3.6 C2.74 3.31 2.01 3.8 2.01 4.51 L2 9.12 C2 9.62 2.37 10.05 2.87 10.11 L17 12 L2.87 13.88 C2.37 13.95 2 14.38 2 14.88 L2.01 19.49 C2.01 20.2 2.74 20.69 3.4 20.4 Z");
        plane.getStyleClass().add("icon-fill");
        return new Icon(size, plane);
    }

    public static Icon smile(double size) {
        Circle face = line(new Circle(12, 12, 9));
        Circle left = fill(new Circle(9, 10, 1.2));
        Circle right = fill(new Circle(15, 10, 1.2));
        Arc mouth = line(new Arc(12, 13, 4, 3.2, 200, 140));
        mouth.setType(ArcType.OPEN);
        return new Icon(size, face, left, right, mouth);
    }

    private static <T extends Shape> T line(T shape) {
        shape.getStyleClass().add("icon-line");
        shape.setStrokeLineCap(StrokeLineCap.ROUND);
        return shape;
    }

    private static <T extends Shape> T fill(T shape) {
        shape.getStyleClass().add("icon-fill");
        return shape;
    }
}
