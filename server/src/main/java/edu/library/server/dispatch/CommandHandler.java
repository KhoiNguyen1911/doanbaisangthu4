package edu.library.server.dispatch;

import edu.library.common.protocol.Response;

/** Xử lý một loại Command. Được phép ném ServiceException (lỗi nghiệp vụ) hoặc lỗi khác (lỗi hệ thống). */
@FunctionalInterface
public interface CommandHandler {
    Response handle(RequestContext ctx) throws Exception;
}
