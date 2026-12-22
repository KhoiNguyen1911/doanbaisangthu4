package edu.library.common.protocol;

/**
 * Mã lỗi máy đọc được, đi kèm message tiếng Việt cho người dùng.
 * Client dựa vào mã này để chọn cách hiển thị (toast đỏ, toast "Xung đột dữ liệu", về màn đăng nhập...).
 */
public enum ErrorCode {
    /** Dữ liệu gửi lên sai định dạng hoặc thiếu trường. */
    BAD_REQUEST,
    /** Sai tài khoản/mật khẩu, hoặc token không hợp lệ/hết hạn → client về màn đăng nhập. */
    UNAUTHORIZED,
    /** Đã đăng nhập nhưng không đủ quyền (ví dụ Thành viên gọi lệnh của Thủ thư). */
    FORBIDDEN,
    NOT_FOUND,
    /** Xung đột đồng thời, ví dụ "Bản sao vừa được người khác mượn". */
    CONFLICT,
    /** Vi phạm quy định: quá số sách tối đa, quá số lần gia hạn, đang nợ phạt... */
    RULE_VIOLATION,
    /** Lỗi không mong muốn phía server. */
    INTERNAL
}
