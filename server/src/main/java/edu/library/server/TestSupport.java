package edu.library.server;

import edu.library.server.config.ServerConfig;
import edu.library.server.db.Database;

import java.util.Properties;

/**
 * Hỗ trợ kiểm thử tự động (dùng bởi test của module server và client).
 * Kiểm thử chạy trên CSDL riêng {@code db.testUrl} (mặc định LibraryDB_Test) – KHÔNG đụng tới CSDL thật.
 */
public final class TestSupport {

    private TestSupport() {
    }

    /** Cấu hình trỏ tới CSDL kiểm thử, cổng 0 (hệ điều hành chọn cổng trống). */
    public static ServerConfig testConfig(int threadPoolSize) throws Exception {
        Properties p = ServerConfig.loadProperties();
        String testUrl = p.getProperty("db.testUrl");
        if (testUrl == null || testUrl.isBlank()) {
            throw new IllegalStateException("Thiếu db.testUrl trong server.properties");
        }
        if (!testUrl.toLowerCase().contains("test")) {
            throw new IllegalStateException("db.testUrl phải trỏ tới CSDL kiểm thử (tên chứa 'Test')");
        }
        return ServerConfig.fromProperties(p).withDbUrl(testUrl.trim()).withPort(0).withThreadPoolSize(threadPoolSize);
    }

    /** Xóa sạch CSDL kiểm thử, tạo lại bảng + dữ liệu mẫu, rồi trả về cấu hình. */
    public static ServerConfig freshTestConfig(int threadPoolSize) throws Exception {
        ServerConfig c = testConfig(threadPoolSize);
        new Database(c.getDbUrl(), c.getDbUser(), c.getDbPassword()).resetAndSeed();
        return c;
    }
}
