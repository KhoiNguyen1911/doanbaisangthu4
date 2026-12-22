package edu.library.common.model;

/** Vai trò đăng nhập: Thành viên (học sinh/giáo viên) hoặc Thủ thư (quản trị). */
public enum Role {
    MEMBER("Thành viên"),
    LIBRARIAN("Thủ thư");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    /** Nhãn tiếng Việt để hiển thị trên giao diện. */
    public String getLabel() {
        return label;
    }
}
