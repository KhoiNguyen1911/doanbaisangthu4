package edu.library.common.protocol;

/**
 * Danh sách lệnh của giao thức. Mỗi lệnh khai báo:
 * <ul>
 *   <li>requiresAuth – cần token hợp lệ (đã đăng nhập)</li>
 *   <li>librarianOnly – chỉ Thủ thư được gọi</li>
 * </ul>
 * Server dùng hai cờ này để kiểm tra quyền tập trung trong dispatcher.
 */
public enum Command {
    // --- Không cần đăng nhập ---
    /** Kiểm tra kết nối (dùng cho badge "Khả dụng" và banner mất kết nối). */
    PING(false, false),
    LOGIN(false, false),
    /** Tự đăng ký tài khoản Thành viên (học sinh/giáo viên). Không thể tự đăng ký quyền Thủ thư. */
    REGISTER(false, false),

    // --- Thành viên & Thủ thư ---
    LOGOUT(true, false),
    SEARCH_BOOK(true, false),
    GET_BOOK_DETAIL(true, false),
    /** Thành viên tự mượn; Thủ thư mượn hộ tại quầy (truyền userId/copyCode). */
    BORROW(true, false),
    RETURN(true, false),
    RENEW(true, false),
    RESERVE(true, false),
    CANCEL_RESERVATION(true, false),
    MY_LOANS(true, false),
    MY_RESERVATIONS(true, false),
    /** Lịch sử mượn trả + tiền phạt. */
    HISTORY(true, false),
    CHANGE_PASSWORD(true, false),
    /** Cập nhật hồ sơ cá nhân (email, SĐT, ngày sinh). */
    UPDATE_PROFILE(true, false),

    // --- Chỉ Thủ thư ---
    CRUD_USER(true, true),
    CRUD_BOOK(true, true),
    CRUD_COPY(true, true),
    LIST_OVERDUE(true, true),
    /** Danh sách hàng chờ đặt trước theo đầu sách. */
    LIST_RESERVATIONS(true, true),
    /** Xem trước giao dịch tại Quầy Mượn/Trả (không ghi DB). */
    PREVIEW_TRANSACTION(true, true),
    /** Số liệu màn Tổng quan của Thủ thư (đầu sách, đang mượn, quá hạn, biểu đồ tuần, sách mượn nhiều). */
    DASHBOARD(true, true),
    SERVER_STATS(true, true);

    private final boolean requiresAuth;
    private final boolean librarianOnly;

    Command(boolean requiresAuth, boolean librarianOnly) {
        this.requiresAuth = requiresAuth;
        this.librarianOnly = librarianOnly;
    }

    public boolean requiresAuth() {
        return requiresAuth;
    }

    public boolean isLibrarianOnly() {
        return librarianOnly;
    }
}
