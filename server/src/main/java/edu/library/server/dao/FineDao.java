package edu.library.server.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;

/** Truy cập bảng fines. */
public class FineDao {

    public void insert(Connection conn, long loanId, long userId, long amount, long overdueDays,
                       boolean paid, LocalDateTime now) throws SQLException {
        String sql = "INSERT INTO fines (loan_id, user_id, amount, overdue_days, paid, created_at, paid_at) VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, loanId);
            ps.setLong(2, userId);
            ps.setLong(3, amount);
            ps.setLong(4, overdueDays);
            ps.setInt(5, paid ? 1 : 0);
            ps.setString(6, JdbcUtil.toSql(now));
            ps.setString(7, paid ? JdbcUtil.toSql(now) : null);
            ps.executeUpdate();
        }
    }

    /** Tổng tiền phạt chưa thanh toán của user. */
    public long sumUnpaid(Connection conn, long userId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT ISNULL(SUM(amount), 0) FROM fines WHERE user_id = ? AND paid = 0")) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0;
            }
        }
    }
}
