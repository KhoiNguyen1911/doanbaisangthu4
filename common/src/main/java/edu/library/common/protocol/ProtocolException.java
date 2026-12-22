package edu.library.common.protocol;

/** Message nhận được không đúng giao thức (JSON hỏng, thiếu trường bắt buộc, quá dài...). */
public class ProtocolException extends Exception {
    public ProtocolException(String message) {
        super(message);
    }

    public ProtocolException(String message, Throwable cause) {
        super(message, cause);
    }
}
