package edu.library.client.ui.component;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.function.Consumer;

/**
 * Hộp thoại chứa form (Thêm/Sửa tài khoản, sách, bản sao).
 * Bấm "Lưu" gọi {@code onSave}; controller chạy thao tác mạng rồi gọi {@link #close()} khi thành công
 * hoặc {@link #showError(String)} khi lỗi (hộp thoại vẫn mở để sửa).
 */
public class FormDialog extends StackPane {

    private final Label error = new Label();
    private final Button save;
    private final Button cancel = new Button("Hủy");

    public FormDialog(String title, String subtitle, Node content, String saveText, Consumer<FormDialog> onSave) {
        getStyleClass().add("modal-backdrop");

        Label t = new Label(title);
        t.getStyleClass().add("h2");
        Label s = new Label(subtitle);
        s.getStyleClass().add("text-muted");
        s.setWrapText(true);
        Button closeX = new Button();
        closeX.setGraphic(Icons.create("x", 18));
        closeX.getStyleClass().add("icon-button");
        closeX.setOnAction(e -> close());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(new VBox(4, t, s), spacer, closeX);
        header.setAlignment(Pos.TOP_LEFT);

        error.getStyleClass().add("error-text");
        error.setWrapText(true);
        error.setVisible(false);
        error.setManaged(false);

        save = new Button(saveText);
        save.getStyleClass().add("btn-primary");
        save.setDefaultButton(true);
        save.setOnAction(e -> {
            hideError();
            onSave.accept(this);
        });
        cancel.getStyleClass().add("btn-secondary");
        cancel.setCancelButton(true);
        cancel.setOnAction(e -> close());
        HBox actions = new HBox(10, cancel, save);
        actions.setAlignment(Pos.CENTER_RIGHT);

        VBox box = new VBox(18, header, content, error, actions);
        box.getStyleClass().addAll("modal", "form-modal");
        box.setMaxHeight(USE_PREF_SIZE);
        getChildren().add(box);
        setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                close();
            }
        });
    }

    public void showError(String message) {
        error.setText(message);
        error.setVisible(true);
        error.setManaged(true);
        setBusy(false);
    }

    private void hideError() {
        error.setVisible(false);
        error.setManaged(false);
    }

    /** Khóa nút trong lúc chờ server. */
    public void setBusy(boolean busy) {
        save.setDisable(busy);
        cancel.setDisable(busy);
    }

    public void close() {
        if (getParent() instanceof StackPane parent) {
            parent.getChildren().remove(this);
        }
    }
}
