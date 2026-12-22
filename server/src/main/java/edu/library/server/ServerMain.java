package edu.library.server;

import edu.library.server.config.ServerConfig;
import edu.library.server.core.ClientInfo;
import edu.library.server.core.LibraryServer;
import edu.library.server.core.ServerListener;
import edu.library.server.logging.RequestLogEntry;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Điểm khởi chạy server.
 * <ul>
 *   <li>Mặc định: mở cửa sổ <b>Giám sát Server</b> (JavaFX) và tự khởi động.</li>
 *   <li>Tham số {@code --console}: chạy không giao diện; gõ "status", "stop", "start" vào console.</li>
 * </ul>
 * Lớp này không kế thừa Application nên chạy được khi JavaFX nằm trên classpath (VS Code).
 */
public final class ServerMain {

    private ServerMain() {
    }

    public static void main(String[] args) throws Exception {
        configureLogging();
        if (java.util.Arrays.asList(args).contains("--console")) {
            runConsole();
        } else {
            javafx.application.Application.launch(edu.library.server.ui.MonitorApp.class, args);
        }
    }

    private static void runConsole() throws Exception {
        ServerConfig config = ServerConfig.load();
        ServerBootstrap app = ServerBootstrap.create(config);
        LibraryServer server = app.getServer();

        server.addListener(new ServerListener() {
            @Override
            public void onClientConnected(ClientInfo c) {
                System.out.println("[+] Kết nối " + c);
            }

            @Override
            public void onClientDisconnected(ClientInfo c) {
                System.out.println("[-] Ngắt kết nối " + c);
            }

            @Override
            public void onRequest(RequestLogEntry e) {
                System.out.println("    " + e.format());
            }

            @Override
            public void onMessage(String message) {
                System.out.println("[!] " + message);
            }
        });

        Runtime.getRuntime().addShutdownHook(new Thread(app::shutdown, "shutdown"));
        server.start(config.getPort());
        System.out.println("Server đã khởi động trên cổng " + server.getPort()
                + " (CSDL: SQL Server " + config.describeDb() + ", pool: " + config.getThreadPoolSize() + " thread)");
        System.out.println("Gõ 'status', 'stop' hoặc 'start'.");

        BufferedReader console = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String cmd;
        while ((cmd = console.readLine()) != null) {
            switch (cmd.trim().toLowerCase()) {
                case "stop", "exit", "quit" -> {
                    server.stop();
                    System.out.println("Server đã dừng.");
                    return;
                }
                case "start" -> {
                    if (!server.isRunning()) {
                        server.start(config.getPort());
                    }
                }
                case "status" -> System.out.printf("Đang chạy: %s | client: %d | phiên: %d | tổng request: %d | %.1f req/s%n",
                        server.isRunning(), server.getClientCount(), server.getActiveSessionCount(),
                        server.getMetrics().getTotal(), server.getMetrics().averageRate());
                case "" -> { }
                default -> System.out.println("Lệnh không hợp lệ.");
            }
        }
        // stdin đóng (chạy nền) → giữ server chạy cho tới khi tiến trình bị dừng
        Thread.currentThread().join();
    }

    /**
     * Log một dòng, mã hóa UTF-8. Mặc định ConsoleHandler dùng bảng mã của Windows (Cp1252)
     * nên tiếng Việt bị lỗi dấu.
     */
    static void configureLogging() {
        System.setProperty("java.util.logging.SimpleFormatter.format", "%1$tH:%1$tM:%1$tS %4$s %5$s%6$s%n");
        java.util.logging.Logger root = java.util.logging.Logger.getLogger("");
        for (java.util.logging.Handler h : root.getHandlers()) {
            try {
                h.setFormatter(new java.util.logging.SimpleFormatter());
                h.setEncoding("UTF-8");
            } catch (java.io.UnsupportedEncodingException e) {
                // UTF-8 luôn được hỗ trợ
            }
        }
    }
}
