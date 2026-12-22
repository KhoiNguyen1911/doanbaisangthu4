package edu.library.client.ui.component;

import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Thẻ số liệu (Dashboard): icon màu ở trên, nhãn, giá trị lớn, dòng phụ. */
public class StatCard extends VBox {

    private final Label value = new Label();
    private final Label sub = new Label();

    /** @param variant blue | amber | violet | red | green */
    public StatCard(String icon, String variant, String label, String valueText, String subText) {
        getStyleClass().addAll("card", "stat-card");
        StackPane iconBox = new StackPane(Icons.create(icon, 20));
        iconBox.getStyleClass().addAll("stat-icon", "stat-icon-" + variant);
        Label l = new Label(label);
        l.getStyleClass().add("stat-label");
        l.setWrapText(true);

        value.getStyleClass().add("stat-value");
        sub.getStyleClass().add("stat-sub");
        sub.setWrapText(true);
        getChildren().addAll(iconBox, l, value, sub);
        setValue(valueText, subText);
        HBox.setHgrow(this, Priority.ALWAYS);
        setMaxWidth(Double.MAX_VALUE);
        setMinWidth(0);
        setPrefWidth(0); // chia đều chiều rộng giữa các thẻ
    }

    public void setValue(String valueText, String subText) {
        value.setText(valueText);
        sub.setText(subText);
    }
}
