package edu.library.server.dao;

import edu.library.common.model.BookCopy;
import edu.library.common.model.CopyStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Truy cập bảng book_copies. */
public class CopyDao {

    private static final String SELECT = """
            SELECT c.id, c.book_id, c.code, c.shelf_location, c.status, c.note, b.title AS book_title
            FROM book_copies c JOIN books b ON b.id = c.book_id
            """;

    /** Danh sách bản sao của một đầu sách, kèm hạn trả dự kiến nếu đang được mượn. */
    public List<BookCopy> listByBook(Connection conn, long bookId) throws SQLException {
        String sql = """
                SELECT c.id, c.book_id, c.code, c.shelf_location, c.status, c.note, b.title AS book_title,
                       l.due_date AS expected_return_date
                FROM book_copies c
                JOIN books b ON b.id = c.book_id
                LEFT JOIN loans l ON l.copy_id = c.id AND l.status = 'BORROWED'
                WHERE c.book_id = ?
                ORDER BY c.code
                """;
        List<BookCopy> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, bookId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    BookCopy c = map(rs);
                    c.setExpectedReturnDate(JdbcUtil.getDate(rs, "expected_return_date"));
                    out.add(c);
                }
            }
        }
        return out;
    }

    public Optional<BookCopy> findById(Connection conn, long id) throws SQLException {
        return findOne(conn, SELECT + " WHERE c.id = ?", id);
    }

    public Optional<BookCopy> findByCode(Connection conn, String code) throws SQLException {
        return findOne(conn, SELECT + " WHERE c.code = ?", code);
    }

    /** Id các bản sao đang ở trạng thái {@code status} của một đầu sách (theo mã tăng dần). */
    public List<Long> listIdsByStatus(Connection conn, long bookId, CopyStatus status) throws SQLException {
        List<Long> ids = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id FROM book_copies WHERE book_id = ? AND status = ? ORDER BY code")) {
            ps.setLong(1, bookId);
            ps.setString(2, status.name());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getLong(1));
                }
            }
        }
        return ids;
    }

    public int countByStatus(Connection conn, long bookId, CopyStatus status) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM book_copies WHERE book_id = ? AND status = ?")) {
            ps.setLong(1, bookId);
            ps.setString(2, status.name());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /**
     * Đổi trạng thái CÓ ĐIỀU KIỆN (compare-and-set): chỉ cập nhật nếu trạng thái hiện tại đúng là {@code expected}.
     * @return số dòng được cập nhật (0 = trạng thái đã bị thay đổi bởi người khác)
     */
    public int updateStatusIf(Connection conn, long copyId, CopyStatus expected, CopyStatus newStatus) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE book_copies SET status = ? WHERE id = ? AND status = ?")) {
            ps.setString(1, newStatus.name());
            ps.setLong(2, copyId);
            ps.setString(3, expected.name());
            return ps.executeUpdate();
        }
    }

    // ---------------- Quản trị bản sao ----------------

    public long insert(Connection conn, long bookId, String code, String shelf, String note) throws SQLException {
        String sql = "INSERT INTO book_copies (book_id, code, shelf_location, status, note) VALUES (?, ?, ?, 'AVAILABLE', ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, bookId);
            ps.setString(2, code);
            ps.setString(3, shelf);
            ps.setString(4, note);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    /** Mã bản sao kế tiếp dạng TV-000046. */
    public String nextCode(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT ISNULL(MAX(id), 0) + 1 FROM book_copies");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return String.format("TV-%06d", rs.getLong(1));
        }
    }

    public void updateInfo(Connection conn, long copyId, String shelf, String note) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE book_copies SET shelf_location = ?, note = ? WHERE id = ?")) {
            ps.setString(1, shelf);
            ps.setString(2, note);
            ps.setLong(3, copyId);
            ps.executeUpdate();
        }
    }

    public int delete(Connection conn, long copyId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM book_copies WHERE id = ?")) {
            ps.setLong(1, copyId);
            return ps.executeUpdate();
        }
    }

    /** Số phiếu mượn + đặt trước từng gắn với bản sao. */
    public int countHistory(Connection conn, long copyId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT (SELECT COUNT(*) FROM loans WHERE copy_id = ?) + (SELECT COUNT(*) FROM reservations WHERE copy_id = ?)")) {
            ps.setLong(1, copyId);
            ps.setLong(2, copyId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    private Optional<BookCopy> findOne(Connection conn, String sql, Object param) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (param instanceof Long l) {
                ps.setLong(1, l);
            } else {
                ps.setString(1, param.toString());
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    static BookCopy map(ResultSet rs) throws SQLException {
        BookCopy c = new BookCopy();
        c.setId(rs.getLong("id"));
        c.setBookId(rs.getLong("book_id"));
        c.setCode(rs.getString("code"));
        c.setShelfLocation(rs.getString("shelf_location"));
        c.setStatus(CopyStatus.valueOf(rs.getString("status")));
        c.setNote(rs.getString("note"));
        c.setBookTitle(rs.getString("book_title"));
        return c;
    }
}
