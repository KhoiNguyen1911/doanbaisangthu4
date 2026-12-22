package edu.library.client.network;

import edu.library.common.protocol.ErrorCode;

/** Server trả về status ERROR (lỗi nghiệp vụ / quyền / xung đột...). Message là tiếng Việt từ server. */
public class ApiException extends Exception {

    private final ErrorCode code;

    public ApiException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public ErrorCode getCode() {
        return code;
    }

    public boolean isConflict() {
        return code == ErrorCode.CONFLICT;
    }
}
