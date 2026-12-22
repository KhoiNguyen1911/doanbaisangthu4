package edu.library.client.ui.component;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Vùng hiển thị thông báo nổi góc trên phải (giống toast trên Figma:
 * "Thành công", "Xung đột dữ liệu", "Có lỗi xảy ra"). Phải gọi trên JavaFX thread.
 */
public class Toast extends VBox {

    public enum Type {
        SUCCESS("toast-success", "check-circle"),
        ERROR("toast-error", "alert-circle"),
        CONFLICT("toast-conflict", "alert"),
        INFO("toast-info", "info");

        final String styleClass;
        final String icon;

        Type(String styleClass, String icon) {
            this.styleClass = styleClass;
            this.icon = icon;
        }
    }

    private static final int MAX_VISIBLE = 4;

    public Toast() {
        setSpacing(10);
        setPadding(new Insets(16, 20, 0, 0));
        setAlignment(Pos.TOP_RIGHT);
        setPickOnBounds(false); // không chặn click xuống nội dung bên dưới
        setMaxSize(USE_PREF_SIZE, USE_PREF_SIZE);
    }

    public void show(Type type, String title, String message) {
        HBox toast = new HBox();
        toast.getStyleClass().addAll("toast", type.styleClass);
        toast.setAlignment(Pos.TOP_LEFT);

        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("toast-title");
        Label messageLabel = new Label(message);
        messageLabel.getStyleClass().add("toast-message");
        messageLabel.setWrapText(true);
        VBox texts = new VBox(2, titleLabel, messageLabel);
        HBox.setHgrow(texts, Priority.ALWAYS);

        Button close = new Button();
        close.setGraphic(Icons.create("x", 14));
        close.getStyleClass().add("icon-button");
        close.setOnAction(e -> getChildren().remove(toast));

        toast.getChildren().addAll(Icons.create(type.icon, 20), texts, close);

        if (getChildren().size() >= MAX_VISIBLE) {
            getChildren().remove(0);
        }
        getChildren().add(toast);

        // Trượt vào → chờ → mờ dần
        toast.setOpacity(0);
        toast.setTranslateX(40);
        FadeTransition in = new FadeTransition(Duration.millis(180), toast);
        in.setToValue(1);
        TranslateTransition slide = new TranslateTransition(Duration.millis(180), toast);
        slide.setToX(0);
        in.play();
        slide.play();

        PauseTransition stay = new PauseTransition(Duration.seconds(type == Type.ERROR || type == Type.CONFLICT ? 6 : 4));
        FadeTransition out = new FadeTransition(Duration.millis(300), toast);
        out.setToValue(0);
        SequentialTransition seq = new SequentialTransition(stay, out);
        seq.setOnFinished(e -> getChildren().remove(toast));
        toast.setOnMouseEntered(e -> seq.pause());
        toast.setOnMouseExited(e -> seq.play());
        seq.play();
    }

    public void success(String message) {
        show(Type.SUCCESS, "Thành công", message);
    }

    public void error(String message) {
        show(Type.ERROR, "Có lỗi xảy ra", message);
    }

    public void conflict(String message) {
        show(Type.CONFLICT, "Xung đột dữ liệu", message);
    }

    public void info(String title, String message) {
        show(Type.INFO, title, message);
    }
}
