package edu.library.server.service;

import edu.library.common.dto.UserPage;
import edu.library.common.model.Role;
import edu.library.common.model.User;
import edu.library.common.model.UserStatus;
import edu.library.common.protocol.ErrorCode;
import edu.library.common.util.TextUtil;
import edu.library.server.core.SessionManager;
import edu.library.server.dao.UserDao;
import edu.library.server.db.Database;
import org.mindrot.jbcrypt.BCrypt;

import java.util.regex.Pattern;

/** Quản lý tài khoản (CRUD_USER) – chỉ Thủ thư. */
public class UserAdminService {

    private static final Pattern USERNAME = Pattern.compile("^[a-z0-9._]{3,30}$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PHONE = Pattern.compile("^\\+?\\d{9,12}$");

    private final Database db;
    private final UserDao users;
    private final SessionManager sessions;

    public UserAdminService(Database db, UserDao users, SessionManager sessions) {
        this.db = db;
        this.users = users;
        this.sessions = sessions;
    }

    public UserPage list(String keyword, String type, String status, int page, int pageSize) throws Exception {
        int size = pageSize <= 0 ? 10 : Math.min(pageSize, 100);
        int p = Math.max(1, page);
        return db.read(conn -> new UserPage(users.list(conn, keyword, type, status, (p - 1) * size, size),
                users.count(conn, keyword, type, status), p, size));
    }

    public User get(long id) throws Exception {
        return db.read(conn -> users.findById(conn, id))
                .orElseThrow(() -> ServiceException.notFound("Không tìm thấy tài khoản.")).user();
    }

    /** Tạo tài khoản với mật khẩu tạm thời (băm BCrypt). */
    public User create(User input, String password) throws Exception {
        User u = validate(input, true);
        if (password == null || password.length() < AuthService.MIN_PASSWORD_LENGTH) {
            throw ServiceException.badRequest("Mật khẩu tạm thời phải có ít nhất " + AuthService.MIN_PASSWORD_LENGTH + " ký tự.");
        }
        String hash = BCrypt.hashpw(password, BCrypt.gensalt(10));
        return db.inTransaction(conn -> {
            if (users.findByUsername(conn, u.getUsername()).isPresent()) {
                throw new ServiceException(ErrorCode.CONFLICT, "Tên đăng nhập “" + u.getUsername() + "” đã tồn tại.");
            }
            long id = users.insert(conn, u, hash);
            return users.findById(conn, id).orElseThrow().user();
        });
    }

    /**
     * Tự đăng ký (màn Đăng ký, không cần đăng nhập). Luôn tạo tài khoản THÀNH VIÊN đang hoạt động –
     * mọi giá trị role/status client gửi lên đều bị bỏ qua.
     */
    public User register(User input, String password) throws Exception {
        if (input == null) {
            throw ServiceException.badRequest("Thiếu thông tin đăng ký.");
        }
        User u = new User();
        u.setUsername(input.getUsername());
        u.setFullName(input.getFullName());
        u.setRole(Role.MEMBER);
        u.setMemberType(input.getMemberType() == null ? edu.library.common.model.MemberType.STUDENT : input.getMemberType());
        u.setClassName(input.getClassName());
        u.setEmail(input.getEmail());
        u.setPhone(input.getPhone());
        u.setStatus(UserStatus.ACTIVE);
        if (u.getClassName() == null || u.getClassName().isBlank()) {
            throw ServiceException.badRequest("Vui lòng nhập lớp (học sinh) hoặc tổ/đơn vị (giáo viên).");
        }
        return create(u, password);
    }

    /**
     * Cập nhật thông tin (và có thể đặt lại mật khẩu). Khóa tài khoản → đăng xuất mọi phiên của tài khoản đó.
     */
    public User update(User actor, User input, String newPassword) throws Exception {
        if (input == null || input.getId() <= 0) {
            throw ServiceException.badRequest("Thiếu mã tài khoản.");
        }
        User u = validate(input, false);
        if (u.getId() == actor.getId() && (u.getStatus() == UserStatus.LOCKED || u.getRole() != Role.LIBRARIAN)) {
            throw new ServiceException(ErrorCode.RULE_VIOLATION, "Không thể tự khóa hoặc tự bỏ quyền Thủ thư của chính mình.");
        }
        if (newPassword != null && !newPassword.isEmpty() && newPassword.length() < AuthService.MIN_PASSWORD_LENGTH) {
            throw ServiceException.badRequest("Mật khẩu mới phải có ít nhất " + AuthService.MIN_PASSWORD_LENGTH + " ký tự.");
        }
        User updated = db.inTransaction(conn -> {
            User cur = users.findById(conn, u.getId())
                    .orElseThrow(() -> ServiceException.notFound("Không tìm thấy tài khoản.")).user();
            u.setUsername(cur.getUsername()); // không cho đổi tên đăng nhập
            users.update(conn, u);
            if (newPassword != null && !newPassword.isEmpty()) {
                users.updatePassword(conn, u.getId(), BCrypt.hashpw(newPassword, BCrypt.gensalt(10)));
            }
            return users.findById(conn, u.getId()).orElseThrow().user();
        });
        if (updated.getStatus() == UserStatus.LOCKED || (newPassword != null && !newPassword.isEmpty())) {
            sessions.invalidateUser(updated.getId(), null);
        } else {
            sessions.updateUser(updated);
        }
        return updated;
    }

    /** Chỉ xóa được tài khoản CHƯA có lịch sử mượn/đặt; có lịch sử thì nên khóa. */
    public void delete(User actor, long id) throws Exception {
        if (id == actor.getId()) {
            throw new ServiceException(ErrorCode.RULE_VIOLATION, "Không thể xóa tài khoản đang đăng nhập.");
        }
        db.inTransaction(conn -> {
            users.findById(conn, id).orElseThrow(() -> ServiceException.notFound("Không tìm thấy tài khoản."));
            if (users.countHistory(conn, id) > 0) {
                throw new ServiceException(ErrorCode.RULE_VIOLATION,
                        "Tài khoản đã có lịch sử mượn/đặt sách nên không thể xóa. Hãy khóa tài khoản thay vì xóa.");
            }
            users.delete(conn, id);
            return null;
        });
        sessions.invalidateUser(id, null);
    }

    /** Kiểm tra & chuẩn hóa dữ liệu nhập. */
    private static User validate(User in, boolean creating) throws ServiceException {
        if (in == null) {
            throw ServiceException.badRequest("Thiếu thông tin tài khoản.");
        }
        String fullName = TextUtil.trimToNull(in.getFullName());
        if (fullName == null || fullName.length() > 100) {
            throw ServiceException.badRequest("Vui lòng nhập họ và tên (tối đa 100 ký tự).");
        }
        in.setFullName(fullName);
        if (creating) {
            String username = in.getUsername() == null ? "" : in.getUsername().trim().toLowerCase();
            if (!USERNAME.matcher(username).matches()) {
                throw ServiceException.badRequest("Tên đăng nhập 3–30 ký tự, chỉ gồm chữ thường không dấu, số, dấu chấm, gạch dưới.");
            }
            in.setUsername(username);
        }
        if (in.getRole() == null) {
            throw ServiceException.badRequest("Vui lòng chọn vai trò.");
        }
        if (in.getRole() == Role.MEMBER && in.getMemberType() == null) {
            throw ServiceException.badRequest("Thành viên phải là Học sinh hoặc Giáo viên.");
        }
        if (in.getRole() == Role.LIBRARIAN) {
            in.setMemberType(null);
        }
        in.setClassName(TextUtil.trimToNull(in.getClassName()));
        String email = TextUtil.trimToNull(in.getEmail());
        if (email != null && !EMAIL.matcher(email).matches()) {
            throw ServiceException.badRequest("Email không hợp lệ.");
        }
        in.setEmail(email);
        String phone = TextUtil.trimToNull(in.getPhone());
        if (phone != null) {
            phone = phone.replace(" ", "");
            if (!PHONE.matcher(phone).matches()) {
                throw ServiceException.badRequest("Số điện thoại không hợp lệ.");
            }
        }
        in.setPhone(phone);
        if (in.getStatus() == null) {
            in.setStatus(UserStatus.ACTIVE);
        }
        return in;
    }
}
