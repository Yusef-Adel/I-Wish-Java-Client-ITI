package iti.iwish.client.features.chat;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;

/** Small centered pill between days in the history: "Today", "Yesterday" or "Mon 7 Dec". */
public class DayDivider extends HBox {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);

    public DayDivider(LocalDate day, LocalDate today) {
        getStyleClass().add("day-divider");
        setAlignment(Pos.CENTER);
        Label label = new Label(textFor(day, today));
        label.getStyleClass().add("day-pill");
        getChildren().add(label);
    }

    static String textFor(LocalDate day, LocalDate today) {
        if (day.equals(today)) return "Today";
        if (day.equals(today.minusDays(1))) return "Yesterday";
        return DAY.format(day);
    }
}
