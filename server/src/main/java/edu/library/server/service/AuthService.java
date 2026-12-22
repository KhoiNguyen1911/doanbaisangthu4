package edu.library.server.service;

import edu.library.common.LibraryRules;
import edu.library.common.dto.LoginResult;
import edu.library.common.model.Role;
import edu.library.common.model.User;
import edu.library.common.protocol.ErrorCode;
import edu.library.common.util.TextUtil;
import edu.library.server.core.Session;
import edu.library.server.core.SessionManager;
import edu.library.server.dao.UserDao;
import edu.library.server.dao.UserDao.UserWithHash;
import edu.library.server.db.Database;
import org.mindrot.jbcrypt.BCrypt;

import java.time.LocalDate;
import java.util.Optional;
import java.util.regex.Pattern;

/** Đăng nhập, đăng xuất, đổi mật khẩu, cập nhật hồ sơ. Mật khẩu băm bằng BCrypt. */
public class AuthService {

    public static final int MIN_PASSWORD_LENGTH = 6;
    private static final int BCRYPT_COST = 10;
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PHONE = Pattern.compile("^\\+?\\d{9,12}$");
    /** Hash giả để so sánh khi username không tồn tại → thời gian phản hồi như nhau, không lộ username có tồn tại. */
    private static final String DUMMY_HASH = BCrypt.hashpw("dummy-password", BCrypt.gensalt(BCRYPT_COST));

    private final Database db;
    private final UserDao userDao;
    private final SessionManager sessions;
    private final LibraryRules rules;

    public AuthService(Database db, UserDao userDao, SessionManager sessions, LibraryRules rules) {
        this.db = db;
        this.userDao = userDao;
        this.sessions = sessions;
        this.rules = rules;
    }

    /**
     * @param expectedRole vai trò người dùng chọn trên màn đăng nhập (có thể null = không kiểm tra)
     */
    public LoginResult login(String username, String password, Role expectedRole) throws Exception {
        String uname = TextUtil.trimToNull(username);
        if (uname == null || TextUtil.isBlank(password)) {
            throw ServiceException.badRequest("Vui lòng nhập tên đăng nhập và mật khẩu.");
        }
        Optional<UserWithHash> found = db.read(conn -> userDao.findByUsername(conn, uname));
        boolean passwordOk = BCrypt.checkpw(password, found.map(UserWithHash::passwordHash).orElse(DUMMY_HASH));
        if (found.isEmpty() || !passwordOk) {
            throw new ServiceException(ErrorCode.UNAUTHORIZED, "Tên đăng nhập hoặc mật khẩu không đúng.");
        }
        User user = found.get().user();
        if (!user.isActive()) {
            throw new ServiceException(ErrorCode.FORBIDDEN, "Tài khoản đã bị khóa. Vui lòng liên hệ thủ thư.");
        }
        if (expectedRole != null && user.getRole() != expectedRole) {
            throw new ServiceException(ErrorCode.FORBIDDEN,
                    "Tài khoản này không có vai trò " + expectedRole.getLabel() + ".");
        }
        Session s = sessions.create(user);
        return new LoginResult(s.getToken(), user, rules);
    }

    public void logout(String token) {
        sessions.remove(token);
    }

    /** Đổi mật khẩu; hủy các phiên khác của user (đăng xuất trên máy khác). */
    public void changePassword(Session session, String oldPassword, String newPassword) throws Exception {
        if (TextUtil.isBlank(oldPassword) || TextUtil.isBlank(newPassword)) {
            throw ServiceException.badRequest("Vui lòng nhập đủ mật khẩu hiện tại và mật khẩu mới.");
        }
        if (newPassword.length() < MIN_PASSWORD_LENGTH) {
            throw ServiceException.badRequest("Mật khẩu mới phải có ít nhất " + MIN_PASSWORD_LENGTH + " ký tự.");
        }
        if (newPassword.equals(oldPassword)) {
            throw ServiceException.badRequest("Mật khẩu mới phải khác mật khẩu hiện tại.");
        }
        long userId = session.getUser().getId();
        db.inTransaction(conn -> {
            UserWithHash u = userDao.findById(conn, userId)
                    .orElseThrow(() -> ServiceException.notFound("Không tìm thấy tài khoản."));
            if (!BCrypt.checkpw(oldPassword, u.passwordHash())) {
                throw new ServiceException(ErrorCode.BAD_REQUEST, "Mật khẩu hiện tại không đúng.");
            }
            userDao.updatePassword(conn, userId, BCrypt.hashpw(newPassword, BCrypt.gensalt(BCRYPT_COST)));
            return null;
        });
        sessions.invalidateUser(userId, session.getToken());
    }

    /** Thành viên tự cập nhật email, số điện thoại, ngày sinh. */
    public User updateProfile(Session session, String email, String phone, LocalDate birthDate) throws Exception {
        String mail = TextUtil.trimToNull(email);
        String tel = TextUtil.trimToNull(phone);
        if (mail != null && !EMAIL.matcher(mail).matches()) {
            throw ServiceException.badRequest("Email không hợp lệ.");
        }
        if (tel != null && !PHONE.matcher(tel.replace(" ", "")).matches()) {
            throw ServiceException.badRequest("Số điện thoại không hợp lệ.");
        }
        if (birthDate != null && birthDate.isAfter(LocalDate.now())) {
            throw ServiceException.badRequest("Ngày sinh không hợp lệ.");
        }
        long userId = session.getUser().getId();
        User updated = db.inTransaction(conn -> {
            User u = userDao.findById(conn, userId)
                    .orElseThrow(() -> ServiceException.notFound("Không tìm thấy tài khoản.")).user();
            u.setEmail(mail);
            u.setPhone(tel == null ? null : tel.replace(" ", ""));
            u.setBirthDate(birthDate);
            userDao.updateProfile(conn, u);
            return u;
        });
        sessions.updateUser(updated);
        return updated;
    }
}
