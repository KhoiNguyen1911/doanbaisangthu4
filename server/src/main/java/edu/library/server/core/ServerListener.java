package edu.library.server.core;

import edu.library.server.logging.RequestLogEntry;

/**
 * Nhận sự kiện từ server (màn Giám sát đăng ký listener này).
 * Các hàm được gọi từ thread mạng → UI phải tự chuyển sang thread JavaFX (Platform.runLater).
 */
public interface ServerListener {
    default void onServerStarted(int port) {
    }

    default void onServerStopped() {
    }

    default void onClientConnected(ClientInfo client) {
    }

    default void onClientDisconnected(ClientInfo client) {
    }

    /** Client đổi trạng thái (đăng nhập/đăng xuất). */
    default void onClientUpdated(ClientInfo client) {
    }

    default void onRequest(RequestLogEntry entry) {
    }

    /** Thông báo dạng text (lỗi accept, quá tải...). */
    default void onMessage(String message) {
    }
}
