package edu.library.server.core;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicLong;

/** Thông tin một kết nối client – hiển thị trên màn Giám sát Server. */
public class ClientInfo {

    private final long id;
    private final String remoteAddress;
    private final LocalDateTime connectedAt = LocalDateTime.now();
    private final AtomicLong requestCount = new AtomicLong();
    private volatile String username;
    private volatile LocalDateTime lastActivity = connectedAt;

    public ClientInfo(long id, String remoteAddress) {
        this.id = id;
        this.remoteAddress = remoteAddress;
    }

    void recordRequest() {
        requestCount.incrementAndGet();
        lastActivity = LocalDateTime.now();
    }

    public long getId() { return id; }
    public String getRemoteAddress() { return remoteAddress; }
    public LocalDateTime getConnectedAt() { return connectedAt; }
    public long getRequestCount() { return requestCount.get(); }
    public LocalDateTime getLastActivity() { return lastActivity; }
    /** Tên đăng nhập, null nếu kết nối chưa đăng nhập. */
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    @Override
    public String toString() {
        return "#" + id + " " + remoteAddress + (username != null ? " (" + username + ")" : "");
    }
}
