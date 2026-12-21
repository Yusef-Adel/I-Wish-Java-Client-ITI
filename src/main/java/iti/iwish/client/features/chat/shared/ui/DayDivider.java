package iti.iwish.client.features.chat.shared.ui;

import iti.iwish.client.common.components.FxmlComponent;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;

public class DayDivider extends HBox {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);
    @FXML private Label label;

    public DayDivider(LocalDate day, LocalDate today) {
        FxmlComponent.load(this, "day-divider.fxml");
        label.setText(textFor(day, today));
    }

    static String textFor(LocalDate day, LocalDate today) {
        if (day.equals(today)) return "Today";
        if (day.equals(today.minusDays(1))) return "Yesterday";
        return DAY.format(day);
    }
}
