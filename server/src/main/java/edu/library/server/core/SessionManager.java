package edu.library.server.core;

import edu.library.common.model.User;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Quản lý token phiên. Thread-safe nhờ ConcurrentHashMap.
 * Token là 32 byte ngẫu nhiên (SecureRandom) → không đoán được.
 * Phiên hết hạn nếu không hoạt động quá idleTimeout.
 */
public class SessionManager {

    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final Duration idleTimeout;

    public SessionManager(Duration idleTimeout) {
        this.idleTimeout = idleTimeout;
    }

    public Session create(User user) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Session s = new Session(token, user);
        sessions.put(token, s);
        return s;
    }

    /** Trả về phiên còn hiệu lực và cập nhật thời điểm hoạt động; xóa phiên đã hết hạn. */
    public Optional<Session> validate(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        Session s = sessions.get(token);
        if (s == null) {
            return Optional.empty();
        }
        if (Duration.between(s.getLastAccess(), Instant.now()).compareTo(idleTimeout) > 0) {
            sessions.remove(token, s);
            return Optional.empty();
        }
        s.touch();
        return Optional.of(s);
    }

    public void remove(String token) {
        if (token != null) {
            sessions.remove(token);
        }
    }

    /** Hủy mọi phiên của một user (dùng khi khóa tài khoản / đổi mật khẩu). */
    public void invalidateUser(long userId, String exceptToken) {
        sessions.values().removeIf(s -> s.getUser().getId() == userId && !s.getToken().equals(exceptToken));
    }

    /** Cập nhật thông tin user trong mọi phiên đang mở của user đó. */
    public void updateUser(User user) {
        sessions.values().forEach(s -> {
            if (s.getUser().getId() == user.getId()) {
                s.setUser(user);
            }
        });
    }

    public int activeCount() {
        return sessions.size();
    }

    public void clear() {
        sessions.clear();
    }
}
