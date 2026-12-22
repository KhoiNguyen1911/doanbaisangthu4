package edu.library.server.core;

import edu.library.common.AppConstants;
import edu.library.common.protocol.ErrorCode;
import edu.library.common.protocol.JsonUtil;
import edu.library.common.protocol.Response;
import edu.library.server.dispatch.RequestDispatcher;
import edu.library.server.logging.RequestLog;
import edu.library.server.logging.RequestLogEntry;
import edu.library.server.logging.ServerMetrics;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Server TCP.
 * <ul>
 *   <li>Một thread "acceptor" chờ kết nối (ServerSocket.accept).</li>
 *   <li>Mỗi kết nối được giao cho một thread trong thread pool (ExecutorService) chạy {@link ClientHandler}.</li>
 *   <li>Pool có kích thước tối đa cố định; khi đầy, client mới nhận lỗi "Server quá tải" thay vì treo.</li>
 * </ul>
 * Có thể start/stop nhiều lần (nút Start/Stop trên màn Giám sát).
 */
public class LibraryServer {

    private static final Logger LOG = Logger.getLogger(LibraryServer.class.getName());

    private final RequestDispatcher dispatcher;
    private final SessionManager sessions;
    private final int threadPoolSize;
    private final RequestLog requestLog = new RequestLog(1000);
    private final ServerMetrics metrics = new ServerMetrics();
    private final List<ServerListener> listeners = new CopyOnWriteArrayList<>();
    private final Map<Long, ClientHandler> handlers = new ConcurrentHashMap<>();
    private final AtomicLong clientIdSeq = new AtomicLong();

    private volatile boolean running;
    private volatile java.time.LocalDateTime startedAt;
    private ServerSocket serverSocket;
    private ThreadPoolExecutor pool;
    private Thread acceptThread;

    public LibraryServer(RequestDispatcher dispatcher, SessionManager sessions, int threadPoolSize) {
        this.dispatcher = dispatcher;
        this.sessions = sessions;
        this.threadPoolSize = threadPoolSize;
    }

    /** Mở cổng và bắt đầu nhận kết nối. Port 0 = để hệ điều hành chọn cổng trống (dùng cho test). */
    public synchronized void start(int port) throws IOException {
        if (running) {
            throw new IllegalStateException("Server đang chạy");
        }
        ServerSocket ss = new ServerSocket();
        ss.setReuseAddress(true);
        try {
            ss.bind(new InetSocketAddress(port), 100);
        } catch (IOException e) {
            ss.close();
            throw new IOException("Không mở được cổng " + port + ": " + e.getMessage(), e);
        }
        serverSocket = ss;
        // core = max = threadPoolSize; SynchronousQueue: không xếp hàng, hết thread thì từ chối ngay
        pool = new ThreadPoolExecutor(threadPoolSize, threadPoolSize, 60, TimeUnit.SECONDS,
                new SynchronousQueue<>(), namedThreadFactory("client-handler-"));
        pool.allowCoreThreadTimeOut(true);
        running = true;

        acceptThread = new Thread(this::acceptLoop, "acceptor");
        acceptThread.setDaemon(true);
        acceptThread.start();

        int actualPort = ss.getLocalPort();
        startedAt = java.time.LocalDateTime.now();
        LOG.info("Server đã khởi động trên cổng " + actualPort);
        listeners.forEach(l -> safe(() -> l.onServerStarted(actualPort)));
    }

    private void acceptLoop() {
        while (running) {
            Socket socket;
            try {
                socket = serverSocket.accept();
            } catch (SocketException e) {
                break; // serverSocket đã đóng do stop()
            } catch (IOException e) {
                if (running) {
                    LOG.log(Level.WARNING, "Lỗi khi chấp nhận kết nối", e);
                    notifyMessage("Lỗi khi chấp nhận kết nối: " + e.getMessage());
                }
                continue;
            }
            onAccepted(socket);
        }
    }

    private void onAccepted(Socket socket) {
        try {
            socket.setTcpNoDelay(true);
            socket.setKeepAlive(true);
        } catch (SocketException ignored) {
            // không quan trọng
        }
        ClientInfo info = new ClientInfo(clientIdSeq.incrementAndGet(),
                socket.getInetAddress().getHostAddress() + ":" + socket.getPort());
        ClientHandler handler = new ClientHandler(socket, info, dispatcher, this);
        handlers.put(info.getId(), handler);
        // Báo "đã kết nối" trước khi chạy handler để sự kiện "ngắt kết nối" luôn đến sau
        listeners.forEach(l -> safe(() -> l.onClientConnected(info)));
        try {
            pool.execute(handler);
        } catch (RejectedExecutionException e) {
            if (handlers.remove(info.getId()) != null) {
                listeners.forEach(l -> safe(() -> l.onClientDisconnected(info)));
            }
            rejectBusy(socket);
            notifyMessage("Từ chối kết nối " + info.getRemoteAddress() + ": server quá tải");
        }
    }

    /** Gửi lỗi quá tải rồi đóng kết nối (chạy trên thread acceptor, không chặn lâu). */
    private void rejectBusy(Socket socket) {
        try (socket) {
            socket.setSoTimeout(1000);
            OutputStream os = socket.getOutputStream();
            String line = JsonUtil.toLine(Response.error(ErrorCode.INTERNAL,
                    "Server đang quá tải, vui lòng thử lại sau.")) + "\n";
            os.write(line.getBytes(AppConstants.CHARSET));
            os.flush();
        } catch (IOException ignored) {
            // client đã đi
        }
    }

    /** Dừng server: đóng cổng, ngắt mọi client, tắt thread pool, xóa mọi phiên đăng nhập. */
    public synchronized void stop() {
        if (!running) {
            return;
        }
        running = false;
        try {
            serverSocket.close();
        } catch (IOException ignored) {
            // đã đóng
        }
        new ArrayList<>(handlers.values()).forEach(ClientHandler::close);
        pool.shutdown();
        try {
            if (!pool.awaitTermination(3, TimeUnit.SECONDS)) {
                pool.shutdownNow();
            }
        } catch (InterruptedException e) {
            pool.shutdownNow();
            Thread.currentThread().interrupt();
        }
        handlers.clear();
        sessions.clear();
        LOG.info("Server đã dừng");
        listeners.forEach(l -> safe(l::onServerStopped));
    }

    // ---------- Callback từ ClientHandler ----------

    void onHandlerFinished(ClientHandler handler) {
        if (handlers.remove(handler.getInfo().getId()) != null) {
            listeners.forEach(l -> safe(() -> l.onClientDisconnected(handler.getInfo())));
        }
    }

    void recordRequest(RequestLogEntry entry) {
        metrics.record(entry.status(), entry.errorCode());
        requestLog.add(entry);
        listeners.forEach(l -> safe(() -> l.onRequest(entry)));
    }

    void notifyClientUpdated(ClientInfo info) {
        listeners.forEach(l -> safe(() -> l.onClientUpdated(info)));
    }

    void notifyMessage(String message) {
        listeners.forEach(l -> safe(() -> l.onMessage(message)));
    }

    // ---------- Truy vấn trạng thái (màn Giám sát / SERVER_STATS) ----------

    public boolean isRunning() {
        return running;
    }

    /** Thời điểm khởi động gần nhất (null nếu chưa từng chạy). */
    public java.time.LocalDateTime getStartedAt() {
        return startedAt;
    }

    /** Ảnh chụp trạng thái cho lệnh SERVER_STATS. */
    public edu.library.common.dto.ServerStatsDto snapshot() {
        var s = new edu.library.common.dto.ServerStatsDto();
        s.running = running;
        s.port = getPort();
        s.startedAt = startedAt;
        s.clientCount = getClientCount();
        s.activeSessions = getActiveSessionCount();
        s.threadPoolSize = threadPoolSize;
        s.totalRequests = metrics.getTotal();
        s.errors = metrics.getErrors();
        s.conflicts = metrics.getConflicts();
        s.successRate = metrics.successRate();
        s.currentRate = metrics.currentRate();
        s.averageRate = metrics.averageRate();
        s.peakPerSecond = metrics.getPeakPerSecond();
        s.history = metrics.history(60);
        for (ClientInfo c : getClients()) {
            s.clients.add(new edu.library.common.dto.ServerStatsDto.ClientDto(c.getId(), c.getRemoteAddress(),
                    c.getUsername(), c.getConnectedAt(), c.getRequestCount()));
        }
        List<RequestLogEntry> log = requestLog.snapshot();
        for (RequestLogEntry e : log.subList(Math.max(0, log.size() - 50), log.size())) {
            s.recentLog.add(e.format());
        }
        return s;
    }

    public synchronized int getPort() {
        return running ? serverSocket.getLocalPort() : -1;
    }

    public List<ClientInfo> getClients() {
        return handlers.values().stream().map(ClientHandler::getInfo).toList();
    }

    public int getClientCount() {
        return handlers.size();
    }

    public int getActiveSessionCount() {
        return sessions.activeCount();
    }

    public int getThreadPoolSize() {
        return threadPoolSize;
    }

    public RequestLog getRequestLog() {
        return requestLog;
    }

    public ServerMetrics getMetrics() {
        return metrics;
    }

    public void addListener(ServerListener l) {
        listeners.add(l);
    }

    public void removeListener(ServerListener l) {
        listeners.remove(l);
    }

    /** Lỗi trong listener (ví dụ UI) không được làm hỏng thread mạng. */
    private static void safe(Runnable r) {
        try {
            r.run();
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Lỗi trong ServerListener", e);
        }
    }

    private static ThreadFactory namedThreadFactory(String prefix) {
        AtomicInteger n = new AtomicInteger();
        return r -> {
            Thread t = new Thread(r, prefix + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        };
    }
}
