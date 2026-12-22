package edu.library.client.ui.component;

import edu.library.client.network.ConnectionState;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/** Banner trên cùng khi mất kết nối, có nút "Thử kết nối lại". Ẩn khi đã kết nối. */
public class ConnectionBanner extends HBox {

    private final Label message = new Label();
    private final Button retry = new Button("Thử kết nối lại");

    public ConnectionBanner(Runnable onRetry) {
        getStyleClass().add("connection-banner");
        retry.getStyleClass().addAll("btn-secondary", "btn-sm");
        retry.setGraphic(Icons.create("refresh", 14));
        retry.setOnAction(e -> onRetry.run());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        getChildren().addAll(Icons.create("wifi-off", 18), message, spacer, retry);
        update(ConnectionState.CONNECTED);
    }

    /** Gọi trên JavaFX thread. */
    public void update(ConnectionState state) {
        boolean show = state != ConnectionState.CONNECTED;
        setVisible(show);
        setManaged(show);
        getStyleClass().remove("offline");
        if (state == ConnectionState.CONNECTING) {
            message.setText("Đang kết nối lại tới server...");
            retry.setDisable(true);
        } else if (state == ConnectionState.DISCONNECTED) {
            getStyleClass().add("offline");
            message.setText("Mất kết nối tới server. Ứng dụng sẽ tự thử kết nối lại.");
            retry.setDisable(false);
        }
    }
}
