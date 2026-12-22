package edu.library.server.dispatch;

import edu.library.common.protocol.Command;
import edu.library.common.protocol.ErrorCode;
import edu.library.common.protocol.Request;
import edu.library.common.protocol.Response;
import edu.library.server.core.ClientInfo;
import edu.library.server.core.Session;
import edu.library.server.core.SessionManager;
import edu.library.server.service.ServiceException;

import java.sql.SQLException;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Điều phối request tới handler tương ứng. Kiểm tra đăng nhập và phân quyền TẬP TRUNG tại đây
 * (dựa trên cờ của {@link Command}), nên handler không cần lặp lại.
 * Mọi ngoại lệ được chuyển thành Response ERROR – không bao giờ làm chết thread client.
 */
public class RequestDispatcher {

    private static final Logger LOG = Logger.getLogger(RequestDispatcher.class.getName());

    private final Map<Command, CommandHandler> handlers = new EnumMap<>(Command.class);
    private final SessionManager sessions;

    public RequestDispatcher(SessionManager sessions) {
        this.sessions = sessions;
    }

    /** Đăng ký handler (chỉ gọi lúc khởi tạo, trước khi server nhận kết nối). */
    public void register(Command command, CommandHandler handler) {
        handlers.put(command, handler);
    }

    public Response dispatch(Request request, ClientInfo client) {
        Command command = request.getCommand();
        // Kiểm tra đăng nhập + quyền TRƯỚC, kể cả với lệnh chưa có handler
        Session session = null;
        if (command.requiresAuth()) {
            Optional<Session> s = sessions.validate(request.getToken());
            if (s.isEmpty()) {
                return Response.error(ErrorCode.UNAUTHORIZED, "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.");
            }
            session = s.get();
            // Kết nối mới (client tự kết nối lại) dùng token cũ → gắn lại username cho màn Giám sát
            if (client != null && client.getUsername() == null) {
                client.setUsername(session.getUser().getUsername());
            }
            if (command.isLibrarianOnly() && !session.getUser().isLibrarian()) {
                return Response.error(ErrorCode.FORBIDDEN, "Bạn không có quyền thực hiện chức năng này.");
            }
        }

        CommandHandler handler = handlers.get(command);
        if (handler == null) {
            return Response.error(ErrorCode.BAD_REQUEST, "Lệnh " + command + " chưa được hỗ trợ.");
        }

        try {
            return handler.handle(new RequestContext(request, session, client));
        } catch (ServiceException e) {
            return Response.error(e.getCode(), e.getMessage());
        } catch (com.google.gson.JsonParseException | IllegalArgumentException | IllegalStateException e) {
            // Dữ liệu gửi lên sai kiểu (ví dụ "copyId":"abc")
            return Response.error(ErrorCode.BAD_REQUEST, "Dữ liệu gửi lên không hợp lệ.");
        } catch (SQLException e) {
            // Mã lỗi SQL Server: 2601/2627 = trùng khóa duy nhất (chốt chặn cuối ở CSDL bắt được xung đột
            // mà khóa ứng dụng bỏ sót); 1205 = bị chọn làm nạn nhân deadlock; 1222 = hết thời gian chờ khóa
            int code = e.getErrorCode();
            if (code == 2601 || code == 2627) {
                LOG.warning("Xung đột ràng buộc CSDL khi xử lý " + command + ": " + e.getMessage());
                return Response.error(ErrorCode.CONFLICT, "Dữ liệu vừa bị thay đổi bởi người khác. Vui lòng thử lại.");
            }
            if (code == 1205 || code == 1222) {
                LOG.warning("CSDL bận khi xử lý " + command + ": " + e.getMessage());
                return Response.error(ErrorCode.CONFLICT, "Hệ thống đang bận, vui lòng thử lại.");
            }
            LOG.log(Level.SEVERE, "Lỗi CSDL khi xử lý " + command, e);
            return Response.error(ErrorCode.INTERNAL, "Lỗi cơ sở dữ liệu. Vui lòng thử lại sau.");
        } catch (Exception e) {
            LOG.log(Level.SEVERE, "Lỗi không mong muốn khi xử lý " + command, e);
            return Response.error(ErrorCode.INTERNAL, "Lỗi máy chủ. Vui lòng thử lại sau.");
        }
    }
}
