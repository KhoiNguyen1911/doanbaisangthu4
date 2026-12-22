package edu.library.server.dao;

import edu.library.common.model.Loan;
import edu.library.common.model.LoanStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Truy cập bảng loans (kèm thông tin sách, bản sao, người mượn, tiền phạt). */
public class LoanDao {

    private static final String SELECT = """
            SELECT l.id, l.user_id, l.copy_id, l.borrow_date, l.due_date, l.return_date, l.renew_count, l.status,
                   c.code AS copy_code, c.book_id, b.title AS book_title, b.author AS book_author,
                   u.full_name AS user_full_name, f.amount AS fine_amount, f.paid AS fine_paid,
                   CASE WHEN EXISTS (SELECT 1 FROM reservations r WHERE r.book_id = c.book_id AND r.status = 'WAITING')
                        THEN 1 ELSE 0 END AS has_waiting
            FROM loans l
            JOIN book_copies c ON c.id = l.copy_id
            JOIN books b ON b.id = c.book_id
            JOIN users u ON u.id = l.user_id
            LEFT JOIN fines f ON f.loan_id = l.id
            """;

    public long insert(Connection conn, long userId, long copyId, LocalDate borrowDate, LocalDate dueDate) throws SQLException {
        String sql = "INSERT INTO loans (user_id, copy_id, borrow_date, due_date, renew_count, status) VALUES (?, ?, ?, ?, 0, 'BORROWED')";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, userId);
            ps.setLong(2, copyId);
            ps.setString(3, JdbcUtil.toSql(borrowDate));
            ps.setString(4, JdbcUtil.toSql(dueDate));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    public Optional<Loan> findById(Connection conn, long id) throws SQLException {
        return findOne(conn, SELECT + " WHERE l.id = ?", id);
    }

    /** Phiếu đang mở của một bản sao (tối đa 1 nhờ unique index). */
    public Optional<Loan> findActiveByCopy(Connection conn, long copyId) throws SQLException {
        return findOne(conn, SELECT + " WHERE l.copy_id = ? AND l.status = 'BORROWED'", copyId);
    }

    /** Sách đang mượn của user, hạn gần nhất trước. */
    public List<Loan> listActiveByUser(Connection conn, long userId) throws SQLException {
        return list(conn, SELECT + " WHERE l.user_id = ? AND l.status = 'BORROWED' ORDER BY l.due_date, l.id", userId, null);
    }

    /** Lịch sử mượn của user từ ngày {@code since} (null = tất cả), mới nhất trước. */
    public List<Loan> listByUserSince(Connection conn, long userId, LocalDate since) throws SQLException {
        if (since == null) {
            return list(conn, SELECT + " WHERE l.user_id = ? ORDER BY l.borrow_date DESC, l.id DESC", userId, null);
        }
        return list(conn, SELECT + " WHERE l.user_id = ? AND l.borrow_date >= ? ORDER BY l.borrow_date DESC, l.id DESC",
                userId, JdbcUtil.toSql(since));
    }

    /** Mọi phiếu đang mở đã quá hạn tại {@code today}, trễ nhiều nhất trước. */
    public List<Loan> listOverdue(Connection conn, LocalDate today) throws SQLException {
        List<Loan> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                SELECT + " WHERE l.status = 'BORROWED' AND l.due_date < ? ORDER BY l.due_date, l.id")) {
            ps.setString(1, JdbcUtil.toSql(today));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(map(rs));
                }
            }
        }
        return out;
    }

    public int countActiveByUser(Connection conn, long userId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM loans WHERE user_id = ? AND status = 'BORROWED'")) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /** Người dùng có đang mượn một bản sao nào của đầu sách này không. */
    public boolean hasActiveLoanForBook(Connection conn, long userId, long bookId) throws SQLException {
        String sql = """
                SELECT TOP 1 1 FROM loans l JOIN book_copies c ON c.id = l.copy_id
                WHERE l.user_id = ? AND c.book_id = ? AND l.status = 'BORROWED'
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setLong(2, bookId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /** Đánh dấu đã trả – chỉ khi phiếu còn đang mở. @return số dòng cập nhật */
    public int markReturned(Connection conn, long loanId, LocalDate returnDate) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE loans SET status = 'RETURNED', return_date = ? WHERE id = ? AND status = 'BORROWED'")) {
            ps.setString(1, JdbcUtil.toSql(returnDate));
            ps.setLong(2, loanId);
            return ps.executeUpdate();
        }
    }

    /** Gia hạn có điều kiện: chỉ khi renew_count vẫn là {@code expectedCount} (chống gia hạn trùng). */
    public int renew(Connection conn, long loanId, LocalDate newDueDate, int expectedCount) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
                UPDATE loans SET due_date = ?, renew_count = renew_count + 1
                WHERE id = ? AND status = 'BORROWED' AND renew_count = ?""")) {
            ps.setString(1, JdbcUtil.toSql(newDueDate));
            ps.setLong(2, loanId);
            ps.setInt(3, expectedCount);
            return ps.executeUpdate();
        }
    }

    private Optional<Loan> findOne(Connection conn, String sql, long id) throws SQLException {
        List<Loan> l = list(conn, sql, id, null);
        return l.isEmpty() ? Optional.empty() : Optional.of(l.get(0));
    }

    private List<Loan> list(Connection conn, String sql, long p1, String p2) throws SQLException {
        List<Loan> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, p1);
            if (p2 != null) {
                ps.setString(2, p2);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(map(rs));
                }
            }
        }
        return out;
    }

    static Loan map(ResultSet rs) throws SQLException {
        Loan l = new Loan();
        l.setId(rs.getLong("id"));
        l.setUserId(rs.getLong("user_id"));
        l.setCopyId(rs.getLong("copy_id"));
        l.setBorrowDate(JdbcUtil.getDate(rs, "borrow_date"));
        l.setDueDate(JdbcUtil.getDate(rs, "due_date"));
        l.setReturnDate(JdbcUtil.getDate(rs, "return_date"));
        l.setRenewCount(rs.getInt("renew_count"));
        l.setStatus(LoanStatus.valueOf(rs.getString("status")));
        l.setCopyCode(rs.getString("copy_code"));
        l.setBookId(rs.getLong("book_id"));
        l.setBookTitle(rs.getString("book_title"));
        l.setBookAuthor(rs.getString("book_author"));
        l.setUserFullName(rs.getString("user_full_name"));
        l.setFineAmount(rs.getLong("fine_amount")); // NULL → 0
        l.setFinePaid(rs.getInt("fine_paid") == 1);
        l.setHasWaitingReservations(rs.getInt("has_waiting") == 1);
        return l;
    }
}
