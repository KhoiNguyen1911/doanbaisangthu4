package edu.library.server.dao;

import edu.library.common.dto.DashboardStats;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

/** Truy vấn tổng hợp cho màn Tổng quan của Thủ thư. */
public class StatsDao {

    public DashboardStats load(Connection conn, LocalDate today) throws SQLException {
        DashboardStats s = new DashboardStats();
        String monthStart = today.withDayOfMonth(1).toString();
        String t = today.toString();

        s.totalBooks = intQuery(conn, "SELECT COUNT(*) FROM books");
        s.booksAddedThisMonth = intQuery(conn, "SELECT COUNT(*) FROM books WHERE created_at >= ?", monthStart);
        s.totalCopies = intQuery(conn, "SELECT COUNT(*) FROM book_copies");
        s.availableCopies = intQuery(conn, "SELECT COUNT(*) FROM book_copies WHERE status = 'AVAILABLE'");
        s.borrowedCopies = intQuery(conn, "SELECT COUNT(*) FROM book_copies WHERE status = 'BORROWED'");
        s.reservedCopies = intQuery(conn, "SELECT COUNT(*) FROM book_copies WHERE status = 'RESERVED'");
        s.damagedCopies = intQuery(conn, "SELECT COUNT(*) FROM book_copies WHERE status = 'DAMAGED'");
        s.loansToday = intQuery(conn, "SELECT COUNT(*) FROM loans WHERE borrow_date = ?", t);
        s.overdueLoans = intQuery(conn, "SELECT COUNT(*) FROM loans WHERE status = 'BORROWED' AND due_date < ?", t);
        s.waitingReservations = intQuery(conn, "SELECT COUNT(*) FROM reservations WHERE status = 'WAITING'");
        s.readyReservations = intQuery(conn, "SELECT COUNT(*) FROM reservations WHERE status = 'READY'");
        s.totalMembers = intQuery(conn, "SELECT COUNT(*) FROM users WHERE role = 'MEMBER'");
        s.unpaidFines = intQuery(conn, "SELECT ISNULL(SUM(amount), 0) FROM fines WHERE paid = 0");

        // Lượt mượn 7 ngày gần nhất (kể cả ngày không có lượt nào)
        Map<String, Integer> byDay = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT borrow_date, COUNT(*) FROM loans WHERE borrow_date > ? AND borrow_date <= ? GROUP BY borrow_date")) {
            ps.setString(1, today.minusDays(7).toString());
            ps.setString(2, t);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    byDay.put(rs.getString(1), rs.getInt(2));
                }
            }
        }
        for (int i = 6; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            s.loansLast7Days.add(new DashboardStats.DailyCount(d, byDay.getOrDefault(d.toString(), 0)));
        }

        // Sách mượn nhiều nhất trong 30 ngày
        try (PreparedStatement ps = conn.prepareStatement("""
                SELECT TOP 5 b.id, b.title, b.author, b.category, COUNT(*) AS cnt
                FROM loans l JOIN book_copies c ON c.id = l.copy_id JOIN books b ON b.id = c.book_id
                WHERE l.borrow_date >= ?
                GROUP BY b.id, b.title, b.author, b.category ORDER BY cnt DESC, b.title""")) {
            ps.setString(1, today.minusDays(30).toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    s.topBooksThisMonth.add(new DashboardStats.TopBook(rs.getLong(1), rs.getString(2),
                            rs.getString(3), rs.getString(4), rs.getInt(5)));
                }
            }
        }
        return s;
    }

    private static int intQuery(Connection conn, String sql, String... params) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setString(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }
}
