package edu.library.client.ui.component;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Lớp phủ "Đang xử lý..." đặt chồng lên vùng nội dung trong lúc chờ server. */
public class LoadingOverlay extends StackPane {

    private final Label label = new Label("Đang xử lý...");
    private int depth; // hỗ trợ nhiều tác vụ chồng nhau

    public LoadingOverlay() {
        getStyleClass().add("loading-overlay");
        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setPrefSize(36, 36);
        VBox box = new VBox(10, spinner, label);
        box.setAlignment(Pos.CENTER);
        getChildren().add(box);
        setVisible(false);
    }

    public void show(String text) {
        label.setText(text == null ? "Đang xử lý..." : text);
        depth++;
        setVisible(true);
        toFront();
    }

    public void hide() {
        depth = Math.max(0, depth - 1);
        if (depth == 0) {
            setVisible(false);
        }
    }
}
