package edu.library.common.model;

/** Loại thành viên (chỉ áp dụng cho Role.MEMBER). */
public enum MemberType {
    STUDENT("Học sinh"),
    TEACHER("Giáo viên");

    private final String label;

    MemberType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
