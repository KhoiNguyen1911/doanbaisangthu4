package edu.library.client.ui.component;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Hộp thoại trong cửa sổ (nền mờ phủ lên nội dung):
 * thông báo một nút ("Phiên đăng nhập đã hết hạn") hoặc xác nhận hai nút ("Trả sách?").
 * Đặt vào một StackPane gốc; tự gỡ khi bấm nút.
 */
public class ModalDialog extends StackPane {

    /** Hộp thoại một nút. */
    public ModalDialog(String icon, String title, String message, String actionText, Runnable onAction) {
        this(icon, title, message, actionText, false, null, onAction);
    }

    /**
     * @param cancelText null = không có nút hủy
     * @param danger     nút xác nhận màu đỏ (thao tác không hoàn tác)
     */
    public ModalDialog(String icon, String title, String message, String actionText, boolean danger,
                       String cancelText, Runnable onAction) {
        getStyleClass().add("modal-backdrop");

        StackPane iconBox = new StackPane(Icons.create(icon, 22));
        iconBox.getStyleClass().add("modal-icon");
        if (danger) {
            iconBox.getStyleClass().add("modal-icon-danger");
        }
        Label t = new Label(title);
        t.getStyleClass().add("h3");
        Label m = new Label(message);
        m.getStyleClass().add("text-muted");
        m.setWrapText(true);

        Button action = new Button(actionText);
        action.getStyleClass().add(danger ? "btn-danger" : "btn-primary");
        action.setDefaultButton(true);
        action.setOnAction(e -> {
            close();
            onAction.run();
        });
        HBox actions = new HBox(10);
        actions.setAlignment(Pos.CENTER_RIGHT);
        if (cancelText != null) {
            Button cancel = new Button(cancelText);
            cancel.getStyleClass().add("btn-secondary");
            cancel.setCancelButton(true);
            cancel.setOnAction(e -> close());
            actions.getChildren().add(cancel);
            setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ESCAPE) {
                    close();
                }
            });
        }
        actions.getChildren().add(action);

        VBox box = new VBox(iconBox, t, m, actions);
        box.getStyleClass().add("modal");
        box.setMaxHeight(USE_PREF_SIZE);
        getChildren().add(box);
        sceneProperty().addListener((o, a, s) -> {
            if (s != null) {
                action.requestFocus();
            }
        });
    }

    public void close() {
        if (getParent() instanceof StackPane parent) {
            parent.getChildren().remove(this);
        }
    }
}
