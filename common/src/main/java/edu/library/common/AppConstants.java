package edu.library.common;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;

/** Hằng số kỹ thuật dùng chung cho server và client. */
public final class AppConstants {

    private AppConstants() {
    }

    public static final String APP_NAME = "Remote School Library";
    public static final String APP_VERSION = "1.0.0";

    /** Cổng mặc định (giống Figma: "192.168.1.10:8080"). */
    public static final int DEFAULT_PORT = 8080;
    public static final String DEFAULT_HOST = "127.0.0.1";

    /** Mọi message mã hóa UTF-8 để giữ tiếng Việt. */
    public static final Charset CHARSET = StandardCharsets.UTF_8;

    /** Độ dài tối đa một dòng message (ký tự) – chống client gửi dữ liệu quá lớn. */
    public static final int MAX_MESSAGE_LENGTH = 1_000_000;

    /** Thời gian client chờ một response trước khi báo lỗi (ms). */
    public static final int REQUEST_TIMEOUT_MS = 15_000;
    /** Thời gian chờ khi mở kết nối (ms). */
    public static final int CONNECT_TIMEOUT_MS = 5_000;

    /** Phiên đăng nhập hết hạn nếu không hoạt động trong khoảng này (phút). */
    public static final int SESSION_IDLE_TIMEOUT_MINUTES = 60;

    /** Định dạng ngày hiển thị trên giao diện (dd/MM/yyyy). */
    public static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    public static final DateTimeFormatter DISPLAY_DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
}
