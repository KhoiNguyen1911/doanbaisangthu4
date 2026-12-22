package edu.library.client;

import javafx.application.Application;

/**
 * Điểm khởi chạy client. Tách riêng khỏi LibraryApp (không extends Application) để chạy được
 * khi JavaFX nằm trên classpath (VS Code, java -cp ...) mà không cần cấu hình module-path.
 */
public final class ClientMain {

    private ClientMain() {
    }

    public static void main(String[] args) {
        Application.launch(LibraryApp.class, args);
    }
}
