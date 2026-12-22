package edu.library.common.dto;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Ảnh chụp trạng thái server (lệnh SERVER_STATS) – màn Giám sát phía Thủ thư. */
public class ServerStatsDto {

    /** Một kết nối client. */
    public static class ClientDto {
        private long id;
        private String address;
        private String username;
        private LocalDateTime connectedAt;
        private long requestCount;

        public ClientDto() {
        }

        public ClientDto(long id, String address, String username, LocalDateTime connectedAt, long requestCount) {
            this.id = id;
            this.address = address;
            this.username = username;
            this.connectedAt = connectedAt;
            this.requestCount = requestCount;
        }

        public long getId() { return id; }
        public String getAddress() { return address; }
        public String getUsername() { return username; }
        public LocalDateTime getConnectedAt() { return connectedAt; }
        public long getRequestCount() { return requestCount; }
    }

    public boolean running;
    public int port;
    public LocalDateTime startedAt;
    public int clientCount;
    public int activeSessions;
    public int threadPoolSize;
    public long totalRequests;
    public long errors;
    public long conflicts;
    public double successRate;
    public int currentRate;
    public double averageRate;
    public int peakPerSecond;
    /** Số request mỗi giây trong 60 giây gần nhất (cũ → mới). */
    public int[] history = new int[0];
    public List<ClientDto> clients = new ArrayList<>();
    /** Các dòng log gần nhất (mới nhất cuối). */
    public List<String> recentLog = new ArrayList<>();
}
