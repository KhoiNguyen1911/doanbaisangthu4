package edu.library.client.network;

import com.google.gson.JsonObject;
import edu.library.common.AppConstants;
import edu.library.common.LibraryRules;
import edu.library.common.dto.BookDetailResult;
import edu.library.common.dto.BookSearchCriteria;
import edu.library.common.dto.BookSearchResult;
import edu.library.common.dto.DashboardStats;
import edu.library.common.dto.HistoryResult;
import edu.library.common.dto.OverdueEntry;
import edu.library.common.dto.ReservationQueue;
import edu.library.common.dto.TransactionPreview;
import edu.library.common.dto.UserPage;
import edu.library.common.model.Book;
import edu.library.common.model.MemberType;
import edu.library.common.model.CopyStatus;
import edu.library.common.dto.LoginResult;
import edu.library.common.dto.ReturnResult;
import edu.library.common.model.Loan;
import edu.library.common.model.Reservation;
import edu.library.common.model.Role;
import edu.library.common.model.User;
import edu.library.common.protocol.Command;
import edu.library.common.protocol.ErrorCode;
import edu.library.common.protocol.JsonUtil;
import edu.library.common.protocol.LineReader;
import edu.library.common.protocol.ProtocolException;
import edu.library.common.protocol.Request;
import edu.library.common.protocol.Response;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Lớp DUY NHẤT phía client làm việc với socket. Controller giao diện chỉ gọi các hàm API ở đây
 * (trên thread nền), không bao giờ đụng tới socket hay JSON.
 *
 * <h3>Cơ chế</h3>
 * <ul>
 *   <li>Một kết nối TCP dùng chung. Mỗi request mang requestId; một thread "reader" đọc response
 *       và hoàn thành đúng CompletableFuture theo requestId → nhiều thread có thể gửi request cùng lúc.</li>
 *   <li>Các hàm API là BLOCKING (chờ response, tối đa REQUEST_TIMEOUT_MS) → phải gọi từ thread nền (javafx Task).</li>
 *   <li>Mất kết nối: mọi request đang chờ nhận ConnectionException; lần gọi sau tự kết nối lại.
 *       Heartbeat (PING định kỳ) phát hiện mất kết nối và tự kết nối lại; token vẫn dùng được vì phiên nằm ở server.</li>
 *   <li>Server trả UNAUTHORIZED cho lệnh cần đăng nhập → báo listener "phiên hết hạn".</li>
 * </ul>
 * Thread-safe.
 */
public class ClientService implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(ClientService.class.getName());
    private static final long HEARTBEAT_SECONDS = 5;

    private final Object connectLock = new Object();
    private final Object writeLock = new Object();
    private final Map<String, CompletableFuture<Response>> pending = new ConcurrentHashMap<>();
    private final AtomicLong requestSeq = new AtomicLong();
    private final List<Consumer<ConnectionState>> stateListeners = new CopyOnWriteArrayList<>();
    private final List<Runnable> sessionExpiredListeners = new CopyOnWriteArrayList<>();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "client-heartbeat");
        t.setDaemon(true);
        return t;
    });

    private volatile String host = AppConstants.DEFAULT_HOST;
    private volatile int port = AppConstants.DEFAULT_PORT;
    private volatile ConnectionState state = ConnectionState.DISCONNECTED;
    private volatile LoginResult session;
    private volatile int requestTimeoutMs = AppConstants.REQUEST_TIMEOUT_MS;

    private Socket socket;          // bảo vệ bởi connectLock
    private Writer out;             // bảo vệ bởi writeLock (ghi) / connectLock (gán)
    private ScheduledFuture<?> heartbeat;

    // ======================================================================
    // Kết nối
    // ======================================================================

    /** Đổi địa chỉ server; nếu khác địa chỉ hiện tại thì ngắt kết nối cũ. */
    public void setServer(String host, int port) {
        if (!host.equals(this.host) || port != this.port) {
            disconnect();
            this.host = host;
            this.port = port;
        }
    }

    public String getServerAddress() {
        return host + ":" + port;
    }

    /** Mở kết nối nếu chưa có. */
    public void connect() throws ConnectionException {
        synchronized (connectLock) {
            if (socket != null && !socket.isClosed()) {
                return;
            }
            setState(ConnectionState.CONNECTING);
            Socket s = new Socket();
            try {
                s.connect(new InetSocketAddress(host, port), AppConstants.CONNECT_TIMEOUT_MS);
                s.setTcpNoDelay(true);
                s.setKeepAlive(true);
                LineReader reader = new LineReader(
                        new InputStreamReader(s.getInputStream(), AppConstants.CHARSET), AppConstants.MAX_MESSAGE_LENGTH);
                Writer w = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), AppConstants.CHARSET));
                socket = s;
                synchronized (writeLock) {
                    out = w;
                }
                Thread t = new Thread(() -> readLoop(s, reader), "client-reader");
                t.setDaemon(true);
                t.start();
            } catch (IOException e) {
                closeQuietly(s);
                setState(ConnectionState.DISCONNECTED);
                throw new ConnectionException("Không kết nối được tới server " + getServerAddress() + ".", e);
            }
        }
        setState(ConnectionState.CONNECTED);
    }

    /** Thread reader: đọc response và giao cho request đang chờ. */
    private void readLoop(Socket s, LineReader reader) {
        try {
            String line;
            while ((line = reader.readLine()) != null) {
                Response res;
                try {
                    res = JsonUtil.parseResponse(line);
                } catch (ProtocolException e) {
                    LOG.warning("Bỏ qua response không hợp lệ: " + e.getMessage());
                    continue;
                }
                CompletableFuture<Response> f = res.getRequestId() == null ? null : pending.remove(res.getRequestId());
                if (f != null) {
                    f.complete(res);
                } else if (res.getRequestId() == null && !res.isOk()) {
                    // Lỗi không gắn request (ví dụ "Server quá tải") → báo cho mọi request đang chờ
                    failAllPending(new ApiException(res.getCode(), res.getMessage()));
                }
            }
        } catch (IOException | ProtocolException e) {
            LOG.log(Level.FINE, "Kết nối bị đóng", e);
        } finally {
            onConnectionLost(s);
        }
    }

    private void onConnectionLost(Socket s) {
        synchronized (connectLock) {
            if (socket != s) {
                return; // đã có kết nối mới
            }
            closeQuietly(s);
            socket = null;
        }
        failAllPending(new ConnectionException("Mất kết nối tới server."));
        setState(ConnectionState.DISCONNECTED);
    }

    private void failAllPending(Exception cause) {
        for (String id : pending.keySet()) {
            CompletableFuture<Response> f = pending.remove(id);
            if (f != null) {
                f.completeExceptionally(cause);
            }
        }
    }

    /** Ngắt kết nối (giữ nguyên thông tin phiên). */
    public void disconnect() {
        Socket s;
        synchronized (connectLock) {
            s = socket;
        }
        if (s != null) {
            onConnectionLost(s);
        }
    }

    public boolean isConnected() {
        return state == ConnectionState.CONNECTED;
    }

    public ConnectionState getState() {
        return state;
    }

    private void setState(ConnectionState newState) {
        if (state != newState) {
            state = newState;
            stateListeners.forEach(l -> {
                try {
                    l.accept(newState);
                } catch (RuntimeException e) {
                    LOG.log(Level.WARNING, "Lỗi trong listener trạng thái kết nối", e);
                }
            });
        }
    }

    // ======================================================================
    // Gửi request
    // ======================================================================

    /**
     * Gửi request và CHỜ response (blocking). Không gọi từ JavaFX Application Thread.
     * @return response OK
     * @throws ApiException server trả ERROR
     * @throws ConnectionException không kết nối được / mất kết nối / quá thời gian chờ
     */
    public Response send(Command command, Object data) throws ApiException, ConnectionException {
        connect();
        Request request = Request.of(command, session == null ? null : session.getToken(), data);
        String id = String.valueOf(requestSeq.incrementAndGet());
        request.setRequestId(id);
        CompletableFuture<Response> future = new CompletableFuture<>();
        pending.put(id, future);

        try {
            synchronized (writeLock) {
                if (out == null) {
                    throw new IOException("Chưa kết nối");
                }
                out.write(JsonUtil.toLine(request));
                out.write('\n');
                out.flush();
            }
        } catch (IOException e) {
            pending.remove(id);
            disconnect();
            throw new ConnectionException("Mất kết nối tới server. Vui lòng thử lại.", e);
        }

        Response response;
        try {
            response = future.get(requestTimeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            pending.remove(id);
            throw new ConnectionException("Server không phản hồi. Vui lòng thử lại.", e);
        } catch (InterruptedException e) {
            pending.remove(id);
            Thread.currentThread().interrupt();
            throw new ConnectionException("Yêu cầu đã bị hủy.", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof ApiException api) {
                throw api;
            }
            if (cause instanceof ConnectionException ce) {
                throw ce;
            }
            throw new ConnectionException("Lỗi kết nối: " + cause.getMessage(), cause);
        }

        if (!response.isOk()) {
            if (response.getCode() == ErrorCode.UNAUTHORIZED && command.requiresAuth()) {
                session = null;
                stopHeartbeat();
                sessionExpiredListeners.forEach(Runnable::run);
            }
            throw new ApiException(response.getCode(), response.getMessage());
        }
        return response;
    }

    // ======================================================================
    // Heartbeat: phát hiện mất kết nối và tự kết nối lại
    // ======================================================================

    private synchronized void startHeartbeat() {
        stopHeartbeat();
        heartbeat = scheduler.scheduleWithFixedDelay(this::heartbeatTick,
                HEARTBEAT_SECONDS, HEARTBEAT_SECONDS, TimeUnit.SECONDS);
    }

    private synchronized void stopHeartbeat() {
        if (heartbeat != null) {
            heartbeat.cancel(false);
            heartbeat = null;
        }
    }

    private void heartbeatTick() {
        try {
            send(Command.PING, null); // tự connect() lại nếu đang mất kết nối
        } catch (ApiException | ConnectionException e) {
            LOG.fine("Heartbeat thất bại: " + e.getMessage());
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Lỗi heartbeat", e);
        }
    }

    /** Thử kết nối lại ngay (nút "Thử kết nối lại" trên banner). */
    public void reconnectNow() throws ConnectionException {
        connect();
    }

    // ======================================================================
    // API nghiệp vụ (giai đoạn 4)
    // ======================================================================

    /** Gửi PING qua kết nối hiện tại. */
    public void ping() throws ApiException, ConnectionException {
        send(Command.PING, null);
    }

    /**
     * Kiểm tra một địa chỉ server bằng kết nối TẠM riêng (badge "Khả dụng" trên màn đăng nhập).
     * Không đụng tới kết nối chính → không thể làm client chuyển sang server khác ngoài ý muốn.
     */
    public static void probe(String host, int port) throws ConnectionException {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(host, port), 3000);
            s.setSoTimeout(3000);
            Writer w = new OutputStreamWriter(s.getOutputStream(), AppConstants.CHARSET);
            Request ping = new Request(Command.PING, null, null);
            ping.setRequestId("probe");
            w.write(JsonUtil.toLine(ping) + "\n");
            w.flush();
            String line = new LineReader(new InputStreamReader(s.getInputStream(), AppConstants.CHARSET),
                    AppConstants.MAX_MESSAGE_LENGTH).readLine();
            if (line == null || !JsonUtil.parseResponse(line).isOk()) {
                throw new ConnectionException("Server không phản hồi đúng giao thức.");
            }
        } catch (IOException | ProtocolException e) {
            throw new ConnectionException("Không kết nối được tới " + host + ":" + port + ".", e);
        }
    }

    public LoginResult login(String username, String password, Role role) throws ApiException, ConnectionException {
        JsonObject data = new JsonObject();
        data.addProperty("username", username);
        data.addProperty("password", password);
        if (role != null) {
            data.addProperty("role", role.name());
        }
        session = null;
        LoginResult result = send(Command.LOGIN, data).dataAs(LoginResult.class);
        session = result;
        startHeartbeat();
        return result;
    }

    /**
     * Tự đăng ký tài khoản Thành viên (lệnh REGISTER, không cần đăng nhập).
     * @return message của server (kèm mã thành viên mới)
     */
    public String register(String fullName, String username, String password, MemberType type,
                           String className, String email, String phone) throws ApiException, ConnectionException {
        JsonObject d = new JsonObject();
        d.addProperty("fullName", fullName);
        d.addProperty("username", username);
        d.addProperty("password", password);
        d.addProperty("memberType", type.name());
        d.addProperty("className", className);
        d.addProperty("email", email);
        d.addProperty("phone", phone);
        return send(Command.REGISTER, d).getMessage();
    }

    /** Đăng xuất: báo server (nếu còn kết nối) rồi xóa phiên cục bộ. */
    public void logout() {
        stopHeartbeat();
        if (session != null && isConnected()) {
            try {
                send(Command.LOGOUT, null);
            } catch (ApiException | ConnectionException e) {
                LOG.fine("Không báo được đăng xuất cho server: " + e.getMessage());
            }
        }
        session = null;
    }

    public BookSearchResult searchBooks(BookSearchCriteria criteria) throws ApiException, ConnectionException {
        return send(Command.SEARCH_BOOK, criteria).dataAs(BookSearchResult.class);
    }

    public BookDetailResult getBookDetail(long bookId) throws ApiException, ConnectionException {
        JsonObject data = new JsonObject();
        data.addProperty("bookId", bookId);
        return send(Command.GET_BOOK_DETAIL, data).dataAs(BookDetailResult.class);
    }

    // ---------------- Mượn / trả / gia hạn / đặt trước (giai đoạn 5) ----------------

    /** Mượn một bản còn sẵn của đầu sách (ưu tiên bản đang được giữ cho mình). Message server ở {@link Response#getMessage()}. */
    public Response borrowBook(long bookId) throws ApiException, ConnectionException {
        return send(Command.BORROW, data("bookId", bookId));
    }

    /** Mượn đúng bản sao (ví dụ nhận sách đang được giữ). */
    public Response borrowCopy(long copyId) throws ApiException, ConnectionException {
        return send(Command.BORROW, data("copyId", copyId));
    }

    public ReturnResult returnLoan(long loanId) throws ApiException, ConnectionException {
        return send(Command.RETURN, data("loanId", loanId)).dataAs(ReturnResult.class);
    }

    public Loan renewLoan(long loanId) throws ApiException, ConnectionException {
        return send(Command.RENEW, data("loanId", loanId)).dataAs(Loan.class);
    }

    public Reservation reserveBook(long bookId) throws ApiException, ConnectionException {
        return send(Command.RESERVE, data("bookId", bookId)).dataAs(Reservation.class);
    }

    public void cancelReservation(long reservationId) throws ApiException, ConnectionException {
        send(Command.CANCEL_RESERVATION, data("reservationId", reservationId));
    }

    public List<Loan> myLoans() throws ApiException, ConnectionException {
        return send(Command.MY_LOANS, null).dataAsList(Loan.class);
    }

    public List<Reservation> myReservations() throws ApiException, ConnectionException {
        return send(Command.MY_RESERVATIONS, null).dataAsList(Reservation.class);
    }

    /** @param months số tháng gần đây (≤ 0 = tất cả) */
    public HistoryResult history(int months) throws ApiException, ConnectionException {
        return send(Command.HISTORY, data("months", months)).dataAs(HistoryResult.class);
    }

    // ---------------- Hồ sơ ----------------

    public void changePassword(String oldPassword, String newPassword) throws ApiException, ConnectionException {
        JsonObject d = new JsonObject();
        d.addProperty("oldPassword", oldPassword);
        d.addProperty("newPassword", newPassword);
        send(Command.CHANGE_PASSWORD, d);
    }

    /** Cập nhật email/SĐT/ngày sinh; cập nhật luôn thông tin user trong phiên cục bộ. */
    public User updateProfile(String email, String phone, java.time.LocalDate birthDate) throws ApiException, ConnectionException {
        JsonObject d = new JsonObject();
        d.addProperty("email", email);
        d.addProperty("phone", phone);
        d.addProperty("birthDate", birthDate == null ? null : birthDate.toString());
        User updated = send(Command.UPDATE_PROFILE, d).dataAs(User.class);
        LoginResult s = session;
        if (s != null) {
            session = new LoginResult(s.getToken(), updated, s.getRules());
        }
        return updated;
    }

    // ======================================================================
    // API Thủ thư (giai đoạn 6)
    // ======================================================================

    /** Trạng thái server cho màn Giám sát (chỉ Thủ thư). */
    public edu.library.common.dto.ServerStatsDto serverStats() throws ApiException, ConnectionException {
        return send(Command.SERVER_STATS, null).dataAs(edu.library.common.dto.ServerStatsDto.class);
    }

    public DashboardStats dashboard() throws ApiException, ConnectionException {
        return send(Command.DASHBOARD, null).dataAs(DashboardStats.class);
    }

    /** @param type STUDENT | TEACHER | LIBRARIAN | null; @param status ACTIVE | LOCKED | null */
    public UserPage listUsers(String keyword, String type, String status, int page, int pageSize)
            throws ApiException, ConnectionException {
        JsonObject d = crud("LIST");
        d.addProperty("keyword", keyword);
        d.addProperty("type", type);
        d.addProperty("status", status);
        d.addProperty("page", page);
        d.addProperty("pageSize", pageSize);
        return send(Command.CRUD_USER, d).dataAs(UserPage.class);
    }

    public Response createUser(User user, String password) throws ApiException, ConnectionException {
        JsonObject d = crud("CREATE");
        d.add("user", JsonUtil.gson().toJsonTree(user));
        d.addProperty("password", password);
        return send(Command.CRUD_USER, d);
    }

    public Response updateUser(User user, String newPassword) throws ApiException, ConnectionException {
        JsonObject d = crud("UPDATE");
        d.add("user", JsonUtil.gson().toJsonTree(user));
        d.addProperty("newPassword", newPassword);
        return send(Command.CRUD_USER, d);
    }

    public Response deleteUser(long id) throws ApiException, ConnectionException {
        JsonObject d = crud("DELETE");
        d.addProperty("id", id);
        return send(Command.CRUD_USER, d);
    }

    public BookSearchResult adminListBooks(BookSearchCriteria c) throws ApiException, ConnectionException {
        JsonObject d = JsonUtil.gson().toJsonTree(c).getAsJsonObject();
        d.addProperty("action", "LIST");
        return send(Command.CRUD_BOOK, d).dataAs(BookSearchResult.class);
    }

    /** Đầu sách kèm danh sách bản sao. */
    public Book adminGetBook(long id) throws ApiException, ConnectionException {
        JsonObject d = crud("GET");
        d.addProperty("id", id);
        return send(Command.CRUD_BOOK, d).dataAs(Book.class);
    }

    public Response saveBook(Book book) throws ApiException, ConnectionException {
        JsonObject d = crud(book.getId() > 0 ? "UPDATE" : "CREATE");
        d.add("book", JsonUtil.gson().toJsonTree(book));
        return send(Command.CRUD_BOOK, d);
    }

    public Response deleteBook(long id) throws ApiException, ConnectionException {
        JsonObject d = crud("DELETE");
        d.addProperty("id", id);
        return send(Command.CRUD_BOOK, d);
    }

    public Response createCopy(long bookId, String code, String shelf, String note) throws ApiException, ConnectionException {
        JsonObject d = crud("CREATE");
        d.addProperty("bookId", bookId);
        d.addProperty("code", code);
        d.addProperty("shelfLocation", shelf);
        d.addProperty("note", note);
        return send(Command.CRUD_COPY, d);
    }

    public Response updateCopy(long copyId, String shelf, String note, CopyStatus status) throws ApiException, ConnectionException {
        JsonObject d = crud("UPDATE");
        d.addProperty("id", copyId);
        d.addProperty("shelfLocation", shelf);
        d.addProperty("note", note);
        d.addProperty("status", status == null ? null : status.name());
        return send(Command.CRUD_COPY, d);
    }

    public Response deleteCopy(long copyId) throws ApiException, ConnectionException {
        JsonObject d = crud("DELETE");
        d.addProperty("id", copyId);
        return send(Command.CRUD_COPY, d);
    }

    public List<OverdueEntry> listOverdue() throws ApiException, ConnectionException {
        return send(Command.LIST_OVERDUE, null).dataAsList(OverdueEntry.class);
    }

    public List<ReservationQueue> listReservationQueues() throws ApiException, ConnectionException {
        return send(Command.LIST_RESERVATIONS, null).dataAsList(ReservationQueue.class);
    }

    /** Xem trước giao dịch tại quầy (không ghi DB). */
    public TransactionPreview previewTransaction(TransactionPreview.Mode mode, String memberCode, String copyCode)
            throws ApiException, ConnectionException {
        JsonObject d = new JsonObject();
        d.addProperty("mode", mode.name());
        d.addProperty("memberCode", memberCode);
        d.addProperty("copyCode", copyCode);
        return send(Command.PREVIEW_TRANSACTION, d).dataAs(TransactionPreview.class);
    }

    /** Thủ thư cho mượn tại quầy (mượn hộ thành viên {@code userId}). */
    public Response counterBorrow(long userId, String copyCode) throws ApiException, ConnectionException {
        JsonObject d = new JsonObject();
        d.addProperty("userId", userId);
        d.addProperty("copyCode", copyCode);
        return send(Command.BORROW, d);
    }

    /** Thủ thư nhận trả tại quầy. */
    public Response counterReturn(String copyCode, boolean finePaid, boolean damaged) throws ApiException, ConnectionException {
        JsonObject d = new JsonObject();
        d.addProperty("copyCode", copyCode);
        d.addProperty("finePaid", finePaid);
        d.addProperty("damaged", damaged);
        return send(Command.RETURN, d);
    }

    private static JsonObject crud(String action) {
        JsonObject d = new JsonObject();
        d.addProperty("action", action);
        return d;
    }

    private static JsonObject data(String key, long value) {
        JsonObject d = new JsonObject();
        d.addProperty(key, value);
        return d;
    }

    // ======================================================================
    // Phiên & listener
    // ======================================================================

    public boolean isLoggedIn() {
        return session != null;
    }

    public User getCurrentUser() {
        LoginResult s = session;
        return s == null ? null : s.getUser();
    }

    public LibraryRules getRules() {
        LoginResult s = session;
        return s == null || s.getRules() == null ? LibraryRules.defaults() : s.getRules();
    }

    public void addStateListener(Consumer<ConnectionState> l) {
        stateListeners.add(l);
    }

    public void removeStateListener(Consumer<ConnectionState> l) {
        stateListeners.remove(l);
    }

    public void addSessionExpiredListener(Runnable l) {
        sessionExpiredListeners.add(l);
    }

    public void removeSessionExpiredListener(Runnable l) {
        sessionExpiredListeners.remove(l);
    }

    /** Dùng cho test. */
    void setRequestTimeoutMs(int ms) {
        this.requestTimeoutMs = ms;
    }

    @Override
    public void close() {
        logout();
        scheduler.shutdownNow();
        disconnect();
    }

    private static void closeQuietly(Socket s) {
        try {
            s.close();
        } catch (IOException ignored) {
            // đã đóng
        }
    }
}
