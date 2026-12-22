package edu.library.server.dispatch;

import edu.library.common.AppConstants;
import edu.library.common.dto.LoginResult;
import edu.library.common.model.Role;
import edu.library.common.model.User;
import edu.library.common.protocol.Command;
import edu.library.common.protocol.Response;
import edu.library.server.service.AuthService;
import edu.library.server.service.ServiceException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Map;

/** Ánh xạ lệnh PING, LOGIN, LOGOUT, CHANGE_PASSWORD, UPDATE_PROFILE → AuthService. */
public final class AuthCommands {

    private AuthCommands() {
    }

    public static void register(RequestDispatcher d, AuthService auth) {
        d.register(Command.PING, ctx -> Response.ok("pong", Map.of(
                "serverTime", LocalDateTime.now().withNano(0).toString(),
                "version", AppConstants.APP_VERSION)));

        // data: {username, password, role?: "MEMBER"|"LIBRARIAN"}
        d.register(Command.LOGIN, ctx -> {
            var req = ctx.request();
            Role role = parseRole(req.getString("role"));
            LoginResult result = auth.login(req.getString("username"), req.getString("password"), role);
            ctx.client().setUsername(result.getUser().getUsername());
            return Response.ok("Đăng nhập thành công", result);
        });

        d.register(Command.LOGOUT, ctx -> {
            auth.logout(ctx.request().getToken());
            ctx.client().setUsername(null);
            return Response.ok("Đã đăng xuất", null);
        });

        // data: {oldPassword, newPassword}
        d.register(Command.CHANGE_PASSWORD, ctx -> {
            auth.changePassword(ctx.session(),
                    ctx.request().getString("oldPassword"), ctx.request().getString("newPassword"));
            return Response.ok("Đổi mật khẩu thành công", null);
        });

        // data: {email, phone, birthDate: "YYYY-MM-DD"}
        d.register(Command.UPDATE_PROFILE, ctx -> {
            var req = ctx.request();
            User updated = auth.updateProfile(ctx.session(), req.getString("email"), req.getString("phone"),
                    parseDate(req.getString("birthDate")));
            return Response.ok("Đã lưu thay đổi", updated);
        });
    }

    /**
     * REGISTER (không cần đăng nhập) – data: {username, password, fullName, memberType: "STUDENT"|"TEACHER",
     * className, email?, phone?}. Luôn tạo tài khoản Thành viên.
     */
    public static void registerSignup(RequestDispatcher d, edu.library.server.service.UserAdminService userAdmin) {
        d.register(Command.REGISTER, ctx -> {
            var r = ctx.request();
            User u = new User();
            u.setUsername(r.getString("username"));
            u.setFullName(r.getString("fullName"));
            String type = r.getString("memberType");
            try {
                u.setMemberType(type == null ? null : edu.library.common.model.MemberType.valueOf(type));
            } catch (IllegalArgumentException e) {
                throw ServiceException.badRequest("Loại thành viên không hợp lệ.");
            }
            u.setClassName(r.getString("className"));
            u.setEmail(r.getString("email"));
            u.setPhone(r.getString("phone"));
            User created = userAdmin.register(u, r.getString("password"));
            return Response.ok("Đăng ký thành công! Mã thành viên của bạn là " + created.getMemberCode()
                    + ". Hãy đăng nhập để bắt đầu mượn sách.", created);
        });
    }

    private static Role parseRole(String s) throws ServiceException {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return Role.valueOf(s.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw ServiceException.badRequest("Vai trò không hợp lệ.");
        }
    }

    private static LocalDate parseDate(String s) throws ServiceException {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(s.trim());
        } catch (DateTimeParseException e) {
            throw ServiceException.badRequest("Ngày không hợp lệ (định dạng YYYY-MM-DD).");
        }
    }
}
