package edu.library.server.dao;

import edu.library.common.model.Reservation;
import edu.library.common.model.ReservationStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Truy cập bảng reservations. Hàng chờ FIFO: thứ tự theo (reserved_at, id) tăng dần.
 */
public class ReservationDao {

    /** Kèm tên sách, mã bản sao được giữ, vị trí trong hàng chờ và tổng số người chờ. */
    private static final String SELECT = """
            SELECT r.id, r.user_id, r.book_id, r.copy_id, r.reserved_at, r.ready_at, r.expire_date, r.status,
                   b.title AS book_title, b.author AS book_author, c.code AS copy_code, u.full_name AS user_full_name,
                   (SELECT COUNT(*) FROM reservations q
                     WHERE q.book_id = r.book_id AND q.status = 'WAITING'
                       AND (q.reserved_at < r.reserved_at OR (q.reserved_at = r.reserved_at AND q.id <= r.id))) AS queue_position,
                   (SELECT COUNT(*) FROM reservations q WHERE q.book_id = r.book_id AND q.status = 'WAITING') AS queue_size
            FROM reservations r
            JOIN books b ON b.id = r.book_id
            JOIN users u ON u.id = r.user_id
            LEFT JOIN book_copies c ON c.id = r.copy_id
            """;

    public long insertWaiting(Connection conn, long userId, long bookId, LocalDateTime reservedAt) throws SQLException {
        String sql = "INSERT INTO reservations (user_id, book_id, reserved_at, status) VALUES (?, ?, ?, 'WAITING')";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, userId);
            ps.setLong(2, bookId);
            ps.setString(3, JdbcUtil.toSql(reservedAt));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    public Optional<Reservation> findById(Connection conn, long id) throws SQLException {
        List<Reservation> l = list(conn, SELECT + " WHERE r.id = ?", id);
        return l.isEmpty() ? Optional.empty() : Optional.of(l.get(0));
    }

    /** Đặt trước còn hiệu lực (WAITING/READY) của user cho đầu sách. */
    public Optional<Reservation> findActive(Connection conn, long userId, long bookId) throws SQLException {
        List<Reservation> l = list(conn, SELECT
                + " WHERE r.user_id = ? AND r.book_id = ? AND r.status IN ('WAITING', 'READY')", userId, bookId);
        return l.isEmpty() ? Optional.empty() : Optional.of(l.get(0));
    }

    /** Đặt trước READY đang giữ bản sao này. */
    public Optional<Reservation> findReadyByCopy(Connection conn, long copyId) throws SQLException {
        List<Reservation> l = list(conn, SELECT + " WHERE r.copy_id = ? AND r.status = 'READY'", copyId);
        return l.isEmpty() ? Optional.empty() : Optional.of(l.get(0));
    }

    /** Người đứng đầu hàng chờ của đầu sách (FIFO). */
    public Optional<Reservation> firstWaiting(Connection conn, long bookId) throws SQLException {
        List<Reservation> l = list(conn, SELECT
                + " WHERE r.book_id = ? AND r.status = 'WAITING' ORDER BY r.reserved_at, r.id OFFSET 0 ROWS FETCH NEXT 1 ROWS ONLY", bookId);
        return l.isEmpty() ? Optional.empty() : Optional.of(l.get(0));
    }

    /** Đặt trước còn hiệu lực của user: READY trước, sau đó theo thời gian đặt. */
    public List<Reservation> listActiveByUser(Connection conn, long userId) throws SQLException {
        return list(conn, SELECT + " WHERE r.user_id = ? AND r.status IN ('WAITING', 'READY')"
                + " ORDER BY CASE r.status WHEN 'READY' THEN 0 ELSE 1 END, r.reserved_at", userId);
    }

    /** Mọi lượt còn hiệu lực của toàn thư viện: theo đầu sách, READY trước rồi WAITING theo FIFO. */
    public List<Reservation> listAllActive(Connection conn) throws SQLException {
        List<Reservation> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(SELECT + " WHERE r.status IN ('WAITING', 'READY')"
                + " ORDER BY b.title, r.book_id, CASE r.status WHEN 'READY' THEN 0 ELSE 1 END, r.reserved_at, r.id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.add(map(rs));
            }
        }
        return out;
    }

    /** Các lượt READY đã quá hạn nhận ({@code expire_date < today}). */
    public List<Reservation> listExpiredReady(Connection conn, LocalDate today) throws SQLException {
        List<Reservation> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(SELECT + " WHERE r.status = 'READY' AND r.expire_date < ?")) {
            ps.setString(1, JdbcUtil.toSql(today));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(map(rs));
                }
            }
        }
        return out;
    }

    public int countWaiting(Connection conn, long bookId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM reservations WHERE book_id = ? AND status = 'WAITING'")) {
            ps.setLong(1, bookId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /** WAITING → READY, gắn bản sao được giữ và hạn nhận. Có điều kiện trạng thái. */
    public int markReady(Connection conn, long id, long copyId, LocalDateTime readyAt, LocalDate expireDate) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
                UPDATE reservations SET status = 'READY', copy_id = ?, ready_at = ?, expire_date = ?
                WHERE id = ? AND status = 'WAITING'""")) {
            ps.setLong(1, copyId);
            ps.setString(2, JdbcUtil.toSql(readyAt));
            ps.setString(3, JdbcUtil.toSql(expireDate));
            ps.setLong(4, id);
            return ps.executeUpdate();
        }
    }

    /** Đổi trạng thái có điều kiện (compare-and-set). */
    public int updateStatusIf(Connection conn, long id, ReservationStatus expected, ReservationStatus newStatus) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE reservations SET status = ? WHERE id = ? AND status = ?")) {
            ps.setString(1, newStatus.name());
            ps.setLong(2, id);
            ps.setString(3, expected.name());
            return ps.executeUpdate();
        }
    }

    private List<Reservation> list(Connection conn, String sql, long... params) throws SQLException {
        List<Reservation> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setLong(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(map(rs));
                }
            }
        }
        return out;
    }

    static Reservation map(ResultSet rs) throws SQLException {
        Reservation r = new Reservation();
        r.setId(rs.getLong("id"));
        r.setUserId(rs.getLong("user_id"));
        r.setBookId(rs.getLong("book_id"));
        r.setCopyId(JdbcUtil.getNullableLong(rs, "copy_id"));
        r.setReservedAt(JdbcUtil.getDateTime(rs, "reserved_at"));
        r.setReadyAt(JdbcUtil.getDateTime(rs, "ready_at"));
        r.setExpireDate(JdbcUtil.getDate(rs, "expire_date"));
        r.setStatus(ReservationStatus.valueOf(rs.getString("status")));
        r.setBookTitle(rs.getString("book_title"));
        r.setBookAuthor(rs.getString("book_author"));
        r.setCopyCode(rs.getString("copy_code"));
        r.setUserFullName(rs.getString("user_full_name"));
        r.setQueueSize(rs.getInt("queue_size"));
        r.setQueuePosition(r.getStatus() == ReservationStatus.WAITING ? rs.getInt("queue_position") : 0);
        return r;
    }
}
