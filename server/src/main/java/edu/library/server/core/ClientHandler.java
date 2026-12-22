package edu.library.server.core;

import edu.library.common.AppConstants;
import edu.library.common.protocol.ErrorCode;
import edu.library.common.protocol.JsonUtil;
import edu.library.common.protocol.LineReader;
import edu.library.common.protocol.ProtocolException;
import edu.library.common.protocol.Request;
import edu.library.common.protocol.Response;
import edu.library.server.dispatch.RequestDispatcher;
import edu.library.server.logging.RequestLogEntry;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.Socket;
import java.net.SocketException;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Phục vụ MỘT kết nối client trên một thread của pool:
 * đọc từng dòng JSON → dispatcher → ghi một dòng JSON phản hồi, lặp tới khi client ngắt.
 * Các request của cùng một client được xử lý tuần tự; nhiều client chạy song song trên các thread khác nhau.
 */
public class ClientHandler implements Runnable {

    private static final Logger LOG = Logger.getLogger(ClientHandler.class.getName());

    private final Socket socket;
    private final ClientInfo info;
    private final RequestDispatcher dispatcher;
    private final LibraryServer server;
    private Writer out;

    public ClientHandler(Socket socket, ClientInfo info, RequestDispatcher dispatcher, LibraryServer server) {
        this.socket = socket;
        this.info = info;
        this.dispatcher = dispatcher;
        this.server = server;
    }

    public ClientInfo getInfo() {
        return info;
    }

    @Override
    public void run() {
        try (socket) {
            LineReader in = new LineReader(
                    new InputStreamReader(socket.getInputStream(), AppConstants.CHARSET), AppConstants.MAX_MESSAGE_LENGTH);
            out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), AppConstants.CHARSET));

            String line;
            while ((line = in.readLine()) != null) {
                if (!line.isBlank()) {
                    handleLine(line);
                }
            }
        } catch (ProtocolException e) {
            // Dòng quá dài: báo lỗi rồi đóng kết nối (luồng dữ liệu không còn đồng bộ)
            trySend(Response.error(ErrorCode.BAD_REQUEST, e.getMessage()));
            server.notifyMessage("Đóng kết nối " + info + ": " + e.getMessage());
        } catch (SocketException e) {
            // Client ngắt đột ngột hoặc server đang dừng – bình thường
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Lỗi I/O với client " + info, e);
        } finally {
            server.onHandlerFinished(this);
        }
    }

    private void handleLine(String line) throws IOException {
        long start = System.nanoTime();
        String usernameBefore = info.getUsername();
        Request request = null;
        Response response;
        try {
            request = JsonUtil.parseRequest(line);
            response = dispatcher.dispatch(request, info);
        } catch (ProtocolException e) {
            response = Response.error(ErrorCode.BAD_REQUEST, "Message không hợp lệ: " + e.getMessage());
        }
        response.withRequestId(request != null ? request.getRequestId() : null);
        send(response);

        info.recordRequest();
        long ms = (System.nanoTime() - start) / 1_000_000;
        server.recordRequest(new RequestLogEntry(LocalDateTime.now(), info.getId(), info.getRemoteAddress(),
                info.getUsername() != null ? info.getUsername() : usernameBefore,
                request != null ? request.getCommand().name() : "INVALID",
                response.getStatus(), response.getCode(), response.getMessage(), ms));
        if (!Objects.equals(usernameBefore, info.getUsername())) {
            server.notifyClientUpdated(info);
        }
    }

    /** Chỉ thread của handler này ghi vào socket nên không cần khóa. */
    private void send(Response response) throws IOException {
        out.write(JsonUtil.toLine(response));
        out.write('\n');
        out.flush();
    }

    private void trySend(Response response) {
        try {
            if (out != null) {
                send(response);
            }
        } catch (IOException ignored) {
            // Kết nối đã hỏng, không thể báo lỗi
        }
    }

    /** Đóng socket từ thread khác (khi dừng server) → readLine() ném SocketException và thread kết thúc. */
    public void close() {
        try {
            socket.close();
        } catch (IOException ignored) {
            // đã đóng
        }
    }
}
