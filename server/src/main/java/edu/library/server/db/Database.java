package edu.library.server.db;

import edu.library.common.util.TextUtil;

import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;
import java.util.logging.Logger;

/**
 * Quản lý kết nối SQL Server (driver mssql-jdbc).
 * <ul>
 *   <li>Mỗi thao tác mở một Connection riêng → không chia sẻ Connection giữa các thread.</li>
 *   <li>CSDL bật READ_COMMITTED_SNAPSHOT: đọc không chờ ghi, giảm khóa chờ/deadlock khi nhiều client.</li>
 *   <li>lockTimeout 10 giây: không chờ khóa vô hạn.</li>
 *   <li>Tìm kiếm không dấu: các cột *_norm / search_norm lưu chuỗi đã bỏ dấu (TextUtil.normalize),
 *       vì collation tiếng Việt của SQL Server không coi "đ" là "d".</li>
 * </ul>
 */
public class Database {

    private static final Logger LOG = Logger.getLogger(Database.class.getName());

    /** Thứ tự xóa bảng (con trước, cha sau) khi tạo lại CSDL cho test. */
    private static final String[] TABLES = {"fines", "reservations", "loans", "book_copies", "books", "users"};

    private final String url;
    private final Properties connectionProps = new Properties();

    public Database(String url, String user, String password) {
        this.url = url;
        if (user != null && !user.isBlank()) {
            connectionProps.setProperty("user", user);
            connectionProps.setProperty("password", password == null ? "" : password);
        }
        connectionProps.setProperty("lockTimeout", "10000");
        connectionProps.setProperty("loginTimeout", "10");
        connectionProps.setProperty("applicationName", "RemoteSchoolLibrary");
    }

    /** Mở kết nối mới (người gọi phải đóng – dùng try-with-resources). */
    public Connection getConnection() throws SQLException {
        if (connectionProps.getProperty("password", "").isEmpty()) {
            throw new SQLException("Chưa cấu hình CSDL cho máy này (db.password trống). "
                    + "Hãy chạy database\\setup.ps1 bằng PowerShell \"Run as administrator\" – script sẽ tạo file "
                    + "server.local.properties ở thư mục gốc đồ án.");
        }
        try {
            return DriverManager.getConnection(url, connectionProps);
        } catch (SQLException e) {
            throw new SQLException("Không kết nối được SQL Server (" + url.replaceAll(";databaseName=.*", "") + "): "
                    + e.getMessage() + " → Kiểm tra SQL Server đang chạy và đã chạy database\\setup.ps1.", e.getSQLState(),
                    e.getErrorCode(), e);
        }
    }

    /** Tạo bảng (nếu chưa có) và nạp dữ liệu mẫu khi CSDL trống. */
    public void initialize(boolean seedIfEmpty) throws SQLException, IOException {
        try (Connection conn = getConnection()) {
            SqlScriptRunner.runResource(conn, "/db/schema.sql");
            if (seedIfEmpty && isEmpty(conn)) {
                SqlScriptRunner.runResource(conn, "/db/seed.sql");
                LOG.info("Đã nạp dữ liệu mẫu vào " + url.replaceAll("password=[^;]*", "password=***"));
            }
            refreshSearchColumns(conn);
        }
    }

    /** XÓA toàn bộ bảng rồi tạo lại + nạp dữ liệu mẫu. Chỉ dùng cho CSDL kiểm thử. */
    public void resetAndSeed() throws SQLException, IOException {
        try (Connection conn = getConnection(); Statement st = conn.createStatement()) {
            for (String t : TABLES) {
                st.execute("IF OBJECT_ID(N'dbo." + t + "', N'U') IS NOT NULL DROP TABLE dbo." + t);
            }
        }
        initialize(true);
    }

    private boolean isEmpty(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM users")) {
            return rs.next() && rs.getLong(1) == 0;
        }
    }

    /**
     * Điền các cột tìm kiếm không dấu còn trống (dữ liệu nạp từ seed.sql hoặc nhập tay bằng SQL).
     * Dữ liệu tạo qua ứng dụng đã được DAO điền sẵn.
     */
    private void refreshSearchColumns(Connection conn) throws SQLException {
        int books = 0;
        try (PreparedStatement sel = conn.prepareStatement(
                "SELECT id, title, author, category FROM books WHERE title_norm IS NULL OR author_norm IS NULL OR category_norm IS NULL");
             PreparedStatement upd = conn.prepareStatement(
                     "UPDATE books SET title_norm = ?, author_norm = ?, category_norm = ? WHERE id = ?");
             ResultSet rs = sel.executeQuery()) {
            while (rs.next()) {
                upd.setString(1, TextUtil.normalize(rs.getString("title")));
                upd.setString(2, TextUtil.normalize(rs.getString("author")));
                upd.setString(3, TextUtil.normalize(rs.getString("category")));
                upd.setLong(4, rs.getLong("id"));
                upd.addBatch();
                books++;
            }
            if (books > 0) {
                upd.executeBatch();
            }
        }
        try (PreparedStatement sel = conn.prepareStatement(
                "SELECT id, full_name, class_name FROM users WHERE search_norm IS NULL");
             PreparedStatement upd = conn.prepareStatement("UPDATE users SET search_norm = ? WHERE id = ?");
             ResultSet rs = sel.executeQuery()) {
            boolean any = false;
            while (rs.next()) {
                upd.setString(1, userSearchText(rs.getString("full_name"), rs.getString("class_name")));
                upd.setLong(2, rs.getLong("id"));
                upd.addBatch();
                any = true;
            }
            if (any) {
                upd.executeBatch();
            }
        }
    }

    /** Chuỗi tìm kiếm của tài khoản: tên + lớp, đã bỏ dấu. */
    public static String userSearchText(String fullName, String className) {
        return TextUtil.normalize((fullName == null ? "" : fullName) + " " + (className == null ? "" : className));
    }

    /**
     * Chạy {@code work} trong một transaction: commit nếu thành công, rollback nếu có ngoại lệ.
     * Mọi DAO trong work phải dùng chung Connection được truyền vào.
     */
    public <T> T inTransaction(SqlWork<T> work) throws Exception {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                T result = work.execute(conn);
                conn.commit();
                return result;
            } catch (Exception e) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackError) {
                    e.addSuppressed(rollbackError);
                }
                throw e;
            }
        }
    }

    /** Chạy truy vấn chỉ đọc (auto-commit). */
    public <T> T read(SqlWork<T> work) throws Exception {
        try (Connection conn = getConnection()) {
            return work.execute(conn);
        }
    }

    public String getUrl() {
        return url;
    }

    /** Một đơn vị công việc dùng Connection; được phép ném SQLException hoặc ServiceException. */
    @FunctionalInterface
    public interface SqlWork<T> {
        T execute(Connection conn) throws Exception;
    }
}
