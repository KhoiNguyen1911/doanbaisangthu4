package edu.library.server.db;

import edu.library.server.TestSupport;
import edu.library.server.config.ServerConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mindrot.jbcrypt.BCrypt;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;

/** Kiểm tra schema.sql + seed.sql (SQL Server) chạy được và dữ liệu mẫu nhất quán. Dùng CSDL LibraryDB_Test. */
class SchemaSeedTest {

    private Database db;
    private Connection conn;

    @BeforeEach
    void setUp() throws Exception {
        ServerConfig c = TestSupport.freshTestConfig(1);
        db = new Database(c.getDbUrl(), c.getDbUser(), c.getDbPassword());
        conn = db.getConnection();
    }

    @AfterEach
    void tearDown() throws SQLException {
        conn.close();
    }

    private long count(String sql) throws SQLException {
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    @Test
    void seedCounts() throws SQLException {
        assertEquals(11, count("SELECT COUNT(*) FROM users"));
        assertEquals(15, count("SELECT COUNT(*) FROM books"));
        assertEquals(45, count("SELECT COUNT(*) FROM book_copies"));
        assertEquals(15, count("SELECT COUNT(*) FROM loans"));
        assertEquals(6, count("SELECT COUNT(*) FROM reservations"));
        assertEquals(2, count("SELECT COUNT(*) FROM fines"));
    }

    @Test
    void schemaIsIdempotent() {
        // Chạy lại schema (chỉ tạo khi chưa có) + initialize không được lỗi, không nạp seed lần 2
        assertDoesNotThrow(() -> SqlScriptRunner.runResource(conn, "/db/schema.sql"));
        assertDoesNotThrow(() -> db.initialize(true));
        assertDoesNotThrow(() -> assertEquals(11, count("SELECT COUNT(*) FROM users")));
    }

    @Test
    void vietnameseTextAndSearchColumns() throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT title, title_norm FROM books WHERE id = 6")) {
            rs.next();
            assertEquals("Đắc nhân tâm", rs.getString(1));
            assertEquals("dac nhan tam", rs.getString(2));
        }
        assertEquals(0, count("SELECT COUNT(*) FROM users WHERE search_norm IS NULL"));
    }

    @Test
    void copyStatusMatchesLoansAndReservations() throws SQLException {
        assertEquals(0, count("""
                SELECT COUNT(*) FROM book_copies c
                WHERE (CASE WHEN c.status = 'BORROWED' THEN 1 ELSE 0 END) <>
                      (CASE WHEN EXISTS (SELECT 1 FROM loans l WHERE l.copy_id = c.id AND l.status = 'BORROWED') THEN 1 ELSE 0 END)
                """));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM book_copies c
                WHERE (CASE WHEN c.status = 'RESERVED' THEN 1 ELSE 0 END) <>
                      (CASE WHEN EXISTS (SELECT 1 FROM reservations r WHERE r.copy_id = c.id AND r.status = 'READY') THEN 1 ELSE 0 END)
                """));
    }

    @Test
    void seedHasOverdueAndUpcomingLoans() throws SQLException {
        assertEquals(4, count("SELECT COUNT(*) FROM loans WHERE status = 'BORROWED' AND due_date < CAST(GETDATE() AS DATE)"));
        assertEquals(3, count("SELECT COUNT(*) FROM loans WHERE status = 'BORROWED' AND user_id = 3"));
        assertEquals(35000, count("SELECT SUM(amount) FROM fines WHERE user_id = 3"));
    }

    @Test
    void seedPasswordsAreBcryptOf123456() throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT username, password_hash FROM users")) {
            while (rs.next()) {
                assertTrue(BCrypt.checkpw("123456", rs.getString(2)), "Sai hash của " + rs.getString(1));
            }
        }
    }

    @Test
    void databaseRejectsSecondActiveLoanOnSameCopy() {
        // Bản sao 1 đang được mượn (loan 1) → phiếu mở thứ hai bị chặn bởi filtered unique index
        SQLException ex = assertThrows(SQLException.class, () -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO loans (user_id, copy_id, borrow_date, due_date) VALUES (?, ?, CAST(GETDATE() AS DATE), DATEADD(DAY, 14, CAST(GETDATE() AS DATE)))")) {
                ps.setLong(1, 4);
                ps.setLong(2, 1);
                ps.executeUpdate();
            }
        });
        assertEquals(2601, ex.getErrorCode(), ex.getMessage()); // Cannot insert duplicate key row
    }

    @Test
    void databaseRejectsDuplicateActiveReservation() {
        // Minh Anh (3) đã đặt trước Đắc nhân tâm (6)
        SQLException ex = assertThrows(SQLException.class, () -> {
            try (Statement st = conn.createStatement()) {
                st.executeUpdate("INSERT INTO reservations (user_id, book_id) VALUES (3, 6)");
            }
        });
        assertEquals(2601, ex.getErrorCode());
    }

    @Test
    void foreignKeysAndChecksAreEnforced() {
        assertThrows(SQLException.class, () -> {
            try (Statement st = conn.createStatement()) {
                st.executeUpdate("INSERT INTO book_copies (book_id, code) VALUES (999, 'TV-X')");
            }
        });
        assertThrows(SQLException.class, () -> {
            try (Statement st = conn.createStatement()) {
                st.executeUpdate("UPDATE book_copies SET status = 'LOST' WHERE id = 3");
            }
        });
    }

    @Test
    void scriptSplitterIgnoresSemicolonsInStringsAndComments() {
        var parts = SqlScriptRunner.split("""
                -- comment; with semicolon
                INSERT INTO t VALUES (N'a;b'); -- tail; comment
                SELECT 'it''s';
                """);
        assertEquals(2, parts.size());
        assertTrue(parts.get(0).contains("'a;b'"));
    }
}
