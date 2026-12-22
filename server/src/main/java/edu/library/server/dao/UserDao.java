package edu.library.server.dao;

import edu.library.common.model.MemberType;
import edu.library.common.model.Role;
import edu.library.common.model.User;
import edu.library.common.model.UserStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Truy cập bảng users. Mọi câu lệnh dùng PreparedStatement (chống SQL injection). */
public class UserDao {

    /** User kèm hash mật khẩu – chỉ dùng nội bộ server, không bao giờ gửi qua mạng. */
    public record UserWithHash(User user, String passwordHash) {
    }

    private static final String COLUMNS =
            "id, username, password_hash, full_name, role, member_type, class_name, email, phone, birth_date, status, created_at";

    public Optional<UserWithHash> findByUsername(Connection conn, String username) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM users WHERE username = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(new UserWithHash(map(rs), rs.getString("password_hash"))) : Optional.empty();
            }
        }
    }

    public Optional<UserWithHash> findById(Connection conn, long id) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM users WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(new UserWithHash(map(rs), rs.getString("password_hash"))) : Optional.empty();
            }
        }
    }

    public void updatePassword(Connection conn, long userId, String newHash) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE users SET password_hash = ? WHERE id = ?")) {
            ps.setString(1, newHash);
            ps.setLong(2, userId);
            ps.executeUpdate();
        }
    }

    /** Cập nhật các trường hồ sơ mà thành viên được tự sửa. */
    public void updateProfile(Connection conn, User u) throws SQLException {
        String sql = "UPDATE users SET email = ?, phone = ?, birth_date = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, u.getEmail());
            ps.setString(2, u.getPhone());
            ps.setString(3, JdbcUtil.toSql(u.getBirthDate()));
            ps.setLong(4, u.getId());
            ps.executeUpdate();
        }
    }

    // ======================================================================
    // Quản trị tài khoản (Thủ thư)
    // ======================================================================

    /**
     * Danh sách tài khoản có lọc + phân trang, kèm số sách đang mượn.
     * @param type "STUDENT" | "TEACHER" | "LIBRARIAN" | null (tất cả)
     * @param status "ACTIVE" | "LOCKED" | null
     */
    public List<User> list(Connection conn, String keyword, String type, String status, int offset, int limit) throws SQLException {
        List<Object> params = new ArrayList<>();
        String where = buildWhere(keyword, type, status, params);
        String sql = "SELECT " + COLUMNS + ", (SELECT COUNT(*) FROM loans l WHERE l.user_id = users.id AND l.status = 'BORROWED') AS active_loans"
                + " FROM users" + where + " ORDER BY role DESC, id OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        params.add(offset);
        params.add(limit);
        List<User> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            JdbcUtil.bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    User u = map(rs);
                    u.setActiveLoanCount(rs.getInt("active_loans"));
                    out.add(u);
                }
            }
        }
        return out;
    }

    public int count(Connection conn, String keyword, String type, String status) throws SQLException {
        List<Object> params = new ArrayList<>();
        String where = buildWhere(keyword, type, status, params);
        try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM users" + where)) {
            JdbcUtil.bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /** Mảnh WHERE cố định; giá trị người dùng đi qua tham số. Từ khóa khớp tên (bỏ dấu), username, mã TVxxxx. */
    private static String buildWhere(String keyword, String type, String status, List<Object> params) {
        StringBuilder w = new StringBuilder(" WHERE 1 = 1");
        String kw = edu.library.common.util.TextUtil.normalize(keyword);
        if (!kw.isEmpty()) {
            // search_norm = họ tên + lớp đã bỏ dấu; mã thành viên dạng tv0003
            w.append(" AND (search_norm LIKE ? ESCAPE '\\' OR username LIKE ? ESCAPE '\\'"
                    + " OR ('tv' + RIGHT('0000' + CAST(id AS VARCHAR(10)), 4)) LIKE ? ESCAPE '\\')");
            String like = "%" + JdbcUtil.escapeLike(kw) + "%";
            params.add(like);
            params.add(like);
            params.add(like);
        }
        if ("LIBRARIAN".equals(type)) {
            w.append(" AND role = 'LIBRARIAN'");
        } else if ("STUDENT".equals(type) || "TEACHER".equals(type)) {
            w.append(" AND member_type = ?");
            params.add(type);
        }
        if ("ACTIVE".equals(status) || "LOCKED".equals(status)) {
            w.append(" AND status = ?");
            params.add(status);
        }
        return w.toString();
    }

    public long insert(Connection conn, User u, String passwordHash) throws SQLException {
        String sql = """
                INSERT INTO users (username, password_hash, full_name, role, member_type, class_name, email, phone, birth_date, status, search_norm)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""";
        try (PreparedStatement ps = conn.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, u.getUsername());
            ps.setString(2, passwordHash);
            ps.setString(3, u.getFullName());
            ps.setString(4, u.getRole().name());
            ps.setString(5, u.getMemberType() == null ? null : u.getMemberType().name());
            ps.setString(6, u.getClassName());
            ps.setString(7, u.getEmail());
            ps.setString(8, u.getPhone());
            ps.setString(9, JdbcUtil.toSql(u.getBirthDate()));
            ps.setString(10, u.getStatus().name());
            ps.setString(11, edu.library.server.db.Database.userSearchText(u.getFullName(), u.getClassName()));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    /** Thủ thư cập nhật thông tin tài khoản (không đổi username). */
    public void update(Connection conn, User u) throws SQLException {
        String sql = """
                UPDATE users SET full_name = ?, role = ?, member_type = ?, class_name = ?, email = ?, phone = ?,
                       birth_date = ?, status = ?, search_norm = ?
                WHERE id = ?""";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, u.getFullName());
            ps.setString(2, u.getRole().name());
            ps.setString(3, u.getMemberType() == null ? null : u.getMemberType().name());
            ps.setString(4, u.getClassName());
            ps.setString(5, u.getEmail());
            ps.setString(6, u.getPhone());
            ps.setString(7, JdbcUtil.toSql(u.getBirthDate()));
            ps.setString(8, u.getStatus().name());
            ps.setString(9, edu.library.server.db.Database.userSearchText(u.getFullName(), u.getClassName()));
            ps.setLong(10, u.getId());
            ps.executeUpdate();
        }
    }

    public int delete(Connection conn, long id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM users WHERE id = ?")) {
            ps.setLong(1, id);
            return ps.executeUpdate();
        }
    }

    /** Số phiếu mượn (mọi trạng thái) + đặt trước của user – có lịch sử thì không cho xóa. */
    public int countHistory(Connection conn, long id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT (SELECT COUNT(*) FROM loans WHERE user_id = ?) + (SELECT COUNT(*) FROM reservations WHERE user_id = ?)")) {
            ps.setLong(1, id);
            ps.setLong(2, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    static User map(ResultSet rs) throws SQLException {
        User u = new User();
        u.setId(rs.getLong("id"));
        u.setUsername(rs.getString("username"));
        u.setFullName(rs.getString("full_name"));
        u.setRole(Role.valueOf(rs.getString("role")));
        String type = rs.getString("member_type");
        u.setMemberType(type == null ? null : MemberType.valueOf(type));
        u.setClassName(rs.getString("class_name"));
        u.setEmail(rs.getString("email"));
        u.setPhone(rs.getString("phone"));
        u.setBirthDate(JdbcUtil.getDate(rs, "birth_date"));
        u.setStatus(UserStatus.valueOf(rs.getString("status")));
        u.setCreatedAt(JdbcUtil.getDateTime(rs, "created_at"));
        return u;
    }
}
