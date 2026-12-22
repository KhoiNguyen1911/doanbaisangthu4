package edu.library.server.service;

import edu.library.common.protocol.ErrorCode;

/**
 * Lỗi nghiệp vụ có thể báo cho người dùng (message tiếng Việt).
 * Dispatcher chuyển thành Response ERROR với đúng mã lỗi.
 */
public class ServiceException extends Exception {

    private final ErrorCode code;

    public ServiceException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public ErrorCode getCode() {
        return code;
    }

    public static ServiceException badRequest(String message) {
        return new ServiceException(ErrorCode.BAD_REQUEST, message);
    }

    public static ServiceException notFound(String message) {
        return new ServiceException(ErrorCode.NOT_FOUND, message);
    }
}
