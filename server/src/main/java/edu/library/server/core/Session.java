package edu.library.server.core;

import edu.library.common.model.User;

import java.time.Instant;

/** Phiên đăng nhập gắn với một token. User có thể được cập nhật (đổi hồ sơ) nên dùng volatile. */
public class Session {

    private final String token;
    private final Instant createdAt = Instant.now();
    private volatile User user;
    private volatile Instant lastAccess = Instant.now();

    public Session(String token, User user) {
        this.token = token;
        this.user = user;
    }

    void touch() {
        lastAccess = Instant.now();
    }

    public String getToken() { return token; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getLastAccess() { return lastAccess; }
}
