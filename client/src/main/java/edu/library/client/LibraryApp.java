package edu.library.client;

import edu.library.client.network.ClientService;
import edu.library.client.ui.AppBootstrap;
import javafx.application.Application;
import javafx.scene.image.Image;
import javafx.scene.text.Font;
import javafx.stage.Stage;

import java.io.InputStream;

/** Ứng dụng JavaFX phía client. */
public class LibraryApp extends Application {

    private ClientService clientService;

    @Override
    public void start(Stage stage) {
        loadFonts();
        clientService = new ClientService();
        AppBootstrap.start(stage, clientService);

        stage.setTitle("Remote School Library");
        stage.setMinWidth(1100);
        stage.setMinHeight(700);
        try (InputStream icon = getClass().getResourceAsStream("/edu/library/client/app-icon.png")) {
            if (icon != null) {
                stage.getIcons().add(new Image(icon));
            }
        } catch (Exception ignored) {
            // không có icon cũng không sao
        }
        stage.show();
    }

    /**
     * Nạp font Inter nếu có file trong resources/fonts (Inter-Regular/Medium/SemiBold/Bold.ttf).
     * Không có thì CSS tự dùng "Segoe UI".
     */
    private void loadFonts() {
        for (String weight : new String[]{"Regular", "Medium", "SemiBold", "Bold"}) {
            try (InputStream in = getClass().getResourceAsStream("/edu/library/client/fonts/Inter-" + weight + ".ttf")) {
                if (in != null) {
                    Font.loadFont(in, 14);
                }
            } catch (Exception ignored) {
                // bỏ qua font lỗi
            }
        }
    }

    @Override
    public void stop() {
        if (clientService != null) {
            clientService.close(); // báo LOGOUT và đóng socket
        }
    }
}
