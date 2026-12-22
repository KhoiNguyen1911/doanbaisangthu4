package edu.library.client.ui.component;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Bìa sách giả lập (chưa có ảnh bìa): khối màu gradient theo thể loại + chữ cái đầu tên sách.
 */
public class BookCover extends StackPane {

    /** Cặp màu gradient (Tailwind 500 → 700) – chọn ổn định theo thể loại. */
    private static final String[][] PALETTE = {
            {"#3B82F6", "#1D4ED8"}, // blue
            {"#10B981", "#047857"}, // emerald
            {"#F59E0B", "#B45309"}, // amber
            {"#8B5CF6", "#6D28D9"}, // violet
            {"#6366F1", "#4338CA"}, // indigo
            {"#F43F5E", "#BE123C"}, // rose
            {"#06B6D4", "#0E7490"}, // cyan
    };

    public BookCover(String title, String category, double width, double height) {
        getStyleClass().add("book-cover");
        setMinSize(width, height);
        setPrefSize(width, height);
        setMaxSize(width, height);

        String[] colors = PALETTE[Math.floorMod(category == null ? 0 : category.hashCode(), PALETTE.length)];
        setStyle("-fx-background-color: linear-gradient(to bottom right, " + colors[0] + ", " + colors[1] + ");");

        Label initial = new Label(title == null || title.isBlank() ? "?" : title.substring(0, 1).toUpperCase());
        initial.getStyleClass().add("cover-initial");
        initial.setStyle("-fx-font-size: " + Math.round(height * 0.24) + "px;");
        Label cat = new Label(category == null ? "" : category.toUpperCase());
        cat.getStyleClass().add("cover-category");
        cat.setWrapText(true);

        VBox box = new VBox(4, initial, cat);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(8));
        getChildren().add(box);
    }
}
