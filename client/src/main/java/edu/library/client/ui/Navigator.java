package edu.library.client.ui;

import edu.library.client.ui.controller.ShellController;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;

/**
 * Chuyển giữa màn Đăng nhập và khung chính; nạp FXML với controller nhận AppContext.
 */
public class Navigator {

    public static final String CSS = "/edu/library/client/css/theme.css";

    private final Stage stage;
    private AppContext context;
    private Scene scene;

    public Navigator(Stage stage) {
        this.stage = stage;
    }

    void setContext(AppContext context) {
        this.context = context;
    }

    public void showLogin() {
        setRoot(load("login.fxml").root());
    }

    /** Về màn đăng nhập với tên đăng nhập điền sẵn và thông báo (sau khi đăng ký thành công). */
    public void showLogin(String username, String message) {
        Loaded<edu.library.client.ui.controller.LoginController> login = load("login.fxml");
        login.controller().prefill(username, message);
        setRoot(login.root());
    }

    /** Màn Đăng ký tài khoản Thành viên. */
    public void showRegister() {
        setRoot(load("register.fxml").root());
    }

    /** Sau khi đăng nhập thành công: mở khung chính (sidebar + nội dung). */
    public void showMain() {
        Loaded<ShellController> shell = load("shell.fxml");
        setRoot(shell.root());
    }

    private void setRoot(Parent root) {
        if (scene == null) {
            scene = new Scene(root, 1280, 820);
            scene.getStylesheets().add(resource(CSS).toExternalForm());
            stage.setScene(scene);
        } else {
            scene.setRoot(root);
        }
    }

    /** Kết quả nạp một FXML: node gốc + controller. */
    public record Loaded<C>(Parent root, C controller) {
    }

    /** Nạp FXML trong /edu/library/client/fxml/; controller được tạo với AppContext. */
    public <C> Loaded<C> load(String fxml) {
        FXMLLoader loader = new FXMLLoader(resource("/edu/library/client/fxml/" + fxml));
        loader.setControllerFactory(type -> {
            try {
                return type.getConstructor(AppContext.class).newInstance(context);
            } catch (NoSuchMethodException e) {
                try {
                    return type.getConstructor().newInstance();
                } catch (ReflectiveOperationException ex) {
                    throw new IllegalStateException("Không tạo được controller " + type, ex);
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Không tạo được controller " + type, e);
            }
        });
        try {
            Parent root = loader.load();
            return new Loaded<>(root, loader.getController());
        } catch (IOException e) {
            throw new UncheckedIOException("Không nạp được " + fxml, e);
        }
    }

    private static URL resource(String path) {
        URL url = Navigator.class.getResource(path);
        if (url == null) {
            throw new IllegalStateException("Thiếu tài nguyên: " + path);
        }
        return url;
    }

    public Stage stage() {
        return stage;
    }
}
