package edu.library.server.dao;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Hàm tiện ích chuyển đổi kiểu giữa JDBC (SQL Server: DATE, DATETIME2) và Java. */
final class JdbcUtil {

    private JdbcUtil() {
    }

    static LocalDate getDate(ResultSet rs, String column) throws SQLException {
        Date d = rs.getDate(column);
        return d == null ? null : d.toLocalDate();
    }

    static LocalDateTime getDateTime(ResultSet rs, String column) throws SQLException {
        Timestamp t = rs.getTimestamp(column);
        return t == null ? null : t.toLocalDateTime();
    }

    /** Ngày dạng 'YYYY-MM-DD' – SQL Server tự chuyển sang DATE khi so sánh/ghi. */
    static String toSql(LocalDate d) {
        return d == null ? null : d.toString();
    }

    /** Ngày giờ dạng 'YYYY-MM-DD HH:MM:SS' (bỏ phần lẻ giây). */
    static String toSql(LocalDateTime dt) {
        return dt == null ? null : dt.withNano(0).toString().replace('T', ' ');
    }

    static Long getNullableLong(ResultSet rs, String column) throws SQLException {
        long v = rs.getLong(column);
        return rs.wasNull() ? null : v;
    }

    /** Gán lần lượt các tham số (hỗ trợ null, String, Number, Boolean, LocalDate, LocalDateTime, Enum). */
    static void bind(PreparedStatement ps, List<Object> params) throws SQLException {
        for (int i = 0; i < params.size(); i++) {
            Object p = params.get(i);
            int idx = i + 1;
            if (p == null) {
                ps.setNull(idx, Types.NVARCHAR);
            } else if (p instanceof Integer v) {
                ps.setInt(idx, v);
            } else if (p instanceof Long v) {
                ps.setLong(idx, v);
            } else if (p instanceof Boolean v) {
                ps.setInt(idx, v ? 1 : 0);
            } else if (p instanceof LocalDate v) {
                ps.setString(idx, toSql(v));
            } else if (p instanceof LocalDateTime v) {
                ps.setString(idx, toSql(v));
            } else if (p instanceof Enum<?> v) {
                ps.setString(idx, v.name());
            } else {
                ps.setString(idx, p.toString());
            }
        }
    }

    /** Escape ký tự đặc biệt của LIKE trong T-SQL (%, _, [) – dùng kèm ESCAPE '\'. */
    static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_").replace("[", "\\[");
    }
}
