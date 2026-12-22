package edu.library.server.config;

import edu.library.common.AppConstants;
import edu.library.common.LibraryRules;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Cấu hình server. Thứ tự ưu tiên (sau ghi đè trước):
 * <ol>
 *   <li>server.properties trong classpath (mặc định đóng gói sẵn)</li>
 *   <li>server.local.properties ở thư mục gốc đồ án – cấu hình CSDL riêng của máy (database/setup.ps1 tạo)</li>
 *   <li>file ./server.properties cạnh nơi chạy (nếu có)</li>
 *   <li>System properties, ví dụ -Dserver.port=9090</li>
 * </ol>
 */
public final class ServerConfig {

    /** File cấu hình riêng từng máy (instance SQL Server, mật khẩu) – nằm ở thư mục gốc đồ án, có trong .gitignore. */
    public static final String LOCAL_FILE = "server.local.properties";

    private final int port;
    private final int threadPoolSize;
    private final String dbUrl;
    private final String dbUser;
    private final String dbPassword;
    private final boolean seedIfEmpty;
    private final LibraryRules rules;

    public ServerConfig(int port, int threadPoolSize, String dbUrl, String dbUser, String dbPassword,
                        boolean seedIfEmpty, LibraryRules rules) {
        if (port < 0 || port > 65535) {
            throw new IllegalArgumentException("Cổng không hợp lệ: " + port);
        }
        if (threadPoolSize < 1) {
            throw new IllegalArgumentException("server.threadPoolSize phải >= 1");
        }
        this.port = port;
        this.threadPoolSize = threadPoolSize;
        this.dbUrl = dbUrl;
        this.dbUser = dbUser;
        this.dbPassword = dbPassword;
        this.seedIfEmpty = seedIfEmpty;
        this.rules = rules;
    }

    public static ServerConfig load() throws IOException {
        return fromProperties(loadProperties());
    }

    /** Đọc toàn bộ thuộc tính theo thứ tự ưu tiên ở trên. */
    public static Properties loadProperties() throws IOException {
        Properties p = new Properties();
        try (InputStream in = ServerConfig.class.getResourceAsStream("/server.properties")) {
            if (in != null) {
                p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
        }
        // Cấu hình RIÊNG của từng máy (không đưa lên git): do database/setup.ps1 tạo ở thư mục gốc đồ án.
        // Tìm ở thư mục chạy và thư mục cha (test Maven chạy trong server/ hoặc client/).
        for (Path candidate : new Path[]{Path.of(LOCAL_FILE), Path.of("..", LOCAL_FILE)}) {
            if (Files.isRegularFile(candidate)) {
                try (Reader r = Files.newBufferedReader(candidate, StandardCharsets.UTF_8)) {
                    p.load(r);
                }
                break;
            }
        }
        Path external = Path.of("server.properties");
        if (Files.isRegularFile(external)) {
            try (Reader r = Files.newBufferedReader(external, StandardCharsets.UTF_8)) {
                p.load(r);
            }
        }
        for (String key : System.getProperties().stringPropertyNames()) {
            if (key.startsWith("server.") || key.startsWith("db.") || key.startsWith("rules.")) {
                p.setProperty(key, System.getProperty(key));
            }
        }
        return p;
    }

    public static ServerConfig fromProperties(Properties p) {
        return new ServerConfig(
                Integer.parseInt(p.getProperty("server.port", String.valueOf(AppConstants.DEFAULT_PORT)).trim()),
                Integer.parseInt(p.getProperty("server.threadPoolSize", "64").trim()),
                required(p, "db.url"),
                p.getProperty("db.user", "").trim(),
                p.getProperty("db.password", ""),
                Boolean.parseBoolean(p.getProperty("db.seedIfEmpty", "true").trim()),
                LibraryRules.fromProperties(p));
    }

    private static String required(Properties p, String key) {
        String v = p.getProperty(key);
        if (v == null || v.isBlank()) {
            throw new IllegalArgumentException("Thiếu cấu hình " + key + " trong server.properties");
        }
        return v.trim();
    }

    /** Bản sao với cổng khác (test dùng cổng 0). */
    public ServerConfig withPort(int newPort) {
        return new ServerConfig(newPort, threadPoolSize, dbUrl, dbUser, dbPassword, seedIfEmpty, rules);
    }

    /** Bản sao trỏ tới CSDL khác (test dùng db.testUrl). */
    public ServerConfig withDbUrl(String newUrl) {
        return new ServerConfig(port, threadPoolSize, newUrl, dbUser, dbPassword, seedIfEmpty, rules);
    }

    public ServerConfig withThreadPoolSize(int size) {
        return new ServerConfig(port, size, dbUrl, dbUser, dbPassword, seedIfEmpty, rules);
    }

    public int getPort() { return port; }
    public int getThreadPoolSize() { return threadPoolSize; }
    public String getDbUrl() { return dbUrl; }
    public String getDbUser() { return dbUser; }
    /** Không in ra log. */
    public String getDbPassword() { return dbPassword; }
    public boolean isSeedIfEmpty() { return seedIfEmpty; }
    public LibraryRules getRules() { return rules; }

    /** Mô tả CSDL để hiển thị (không chứa mật khẩu), ví dụ "SQLSERVER2022/LibraryDB". */
    public String describeDb() {
        String instance = extract(dbUrl, "instanceName=");
        String db = extract(dbUrl, "databaseName=");
        return (instance.isEmpty() ? "SQL Server" : instance) + (db.isEmpty() ? "" : "/" + db);
    }

    private static String extract(String url, String key) {
        int i = url.indexOf(key);
        if (i < 0) {
            return "";
        }
        int end = url.indexOf(';', i);
        return url.substring(i + key.length(), end < 0 ? url.length() : end);
    }
}
