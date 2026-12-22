package edu.library.server.dispatch;

import edu.library.common.model.User;
import edu.library.common.protocol.Request;
import edu.library.server.core.ClientInfo;
import edu.library.server.core.Session;

/**
 * Ngữ cảnh xử lý một request: request gốc, phiên (null với lệnh không cần đăng nhập), kết nối client.
 */
public record RequestContext(Request request, Session session, ClientInfo client) {

    /** Người dùng đang đăng nhập (chỉ gọi với lệnh requiresAuth). */
    public User user() {
        return session.getUser();
    }
}
