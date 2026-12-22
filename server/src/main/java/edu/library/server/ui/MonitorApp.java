package edu.library.server.ui;

import edu.library.server.ServerBootstrap;
import edu.library.server.config.ServerConfig;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Stage;

/**
 * Ứng dụng JavaFX "Giám sát Server". Khởi tạo DB + service, mở cửa sổ và tự khởi động server.
 * Đóng cửa sổ = dừng server và thoát.
 */
public class MonitorApp extends Application {

    private ServerBootstrap app;

    @Override
    public void start(Stage stage) {
        try {
            app = ServerBootstrap.create(ServerConfig.load());
        } catch (Exception e) {
            Alert alert = new Alert(Alert.AlertType.ERROR, "Không khởi tạo được server:\n" + e.getMessage());
            alert.setHeaderText("Lỗi khởi động");
            alert.showAndWait();
            Platform.exit();
            return;
        }

        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/edu/library/server/ui/monitor.fxml"));
            MonitorController controller = new MonitorController(app);
            loader.setController(controller);
            Parent root = loader.load();
            Scene scene = new Scene(root, 1280, 820);
            scene.getStylesheets().add(getClass().getResource("/edu/library/server/ui/monitor.css").toExternalForm());
            stage.setTitle("Giám sát Server – Remote School Library");
            stage.setMinWidth(1100);
            stage.setMinHeight(700);
            stage.setScene(scene);
            stage.show();
            controller.autoStart();
        } catch (Exception e) {
            throw new IllegalStateException("Không nạp được giao diện giám sát", e);
        }
    }

    @Override
    public void stop() {
        if (app != null) {
            app.shutdown();
        }
    }
}
