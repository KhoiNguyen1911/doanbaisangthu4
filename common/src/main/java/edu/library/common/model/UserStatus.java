package edu.library.common.model;

/** Trạng thái tài khoản. Tài khoản LOCKED không thể đăng nhập. */
public enum UserStatus {
    ACTIVE("Đang hoạt động"),
    LOCKED("Đã khóa");

    private final String label;

    UserStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
