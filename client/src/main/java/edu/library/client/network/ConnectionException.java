package edu.library.client.network;

/** Không kết nối được, mất kết nối giữa chừng, hoặc server không phản hồi kịp. */
public class ConnectionException extends Exception {

    public ConnectionException(String message) {
        super(message);
    }

    public ConnectionException(String message, Throwable cause) {
        super(message, cause);
    }
}
