package edu.library.common.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Tài khoản người dùng gửi qua mạng.
 * Lưu ý: KHÔNG có trường mật khẩu – hash mật khẩu chỉ tồn tại ở tầng DAO phía server.
 */
public class User {
    private long id;
    private String username;
    private String fullName;
    private Role role;
    /** Chỉ có giá trị khi role = MEMBER. */
    private MemberType memberType;
    /** Lớp (học sinh) hoặc tổ/đơn vị (giáo viên, thủ thư). */
    private String className;
    private String email;
    private String phone;
    private LocalDate birthDate;
    private UserStatus status = UserStatus.ACTIVE;
    private LocalDateTime createdAt;
    /** Số sách đang mượn – chỉ điền khi trả về danh sách cho Thủ thư. */
    private int activeLoanCount;

    public User() {
    }

    public User(long id, String username, String fullName, Role role) {
        this.id = id;
        this.username = username;
        this.fullName = fullName;
        this.role = role;
    }

    public boolean isLibrarian() {
        return role == Role.LIBRARIAN;
    }

    public boolean isActive() {
        return status == UserStatus.ACTIVE;
    }

    /** Mô tả ngắn kiểu "Học sinh · 12A1" như trên Figma. */
    public String getDisplayRole() {
        String type = role == Role.LIBRARIAN ? Role.LIBRARIAN.getLabel()
                : memberType != null ? memberType.getLabel() : Role.MEMBER.getLabel();
        return className == null || className.isBlank() ? type : type + " · " + className;
    }

    /** Mã thành viên hiển thị, ví dụ TV0003. */
    public String getMemberCode() {
        return String.format("TV%04d", id);
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public MemberType getMemberType() { return memberType; }
    public void setMemberType(MemberType memberType) { this.memberType = memberType; }
    public String getClassName() { return className; }
    public void setClassName(String className) { this.className = className; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public LocalDate getBirthDate() { return birthDate; }
    public void setBirthDate(LocalDate birthDate) { this.birthDate = birthDate; }
    public UserStatus getStatus() { return status; }
    public void setStatus(UserStatus status) { this.status = status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public int getActiveLoanCount() { return activeLoanCount; }
    public void setActiveLoanCount(int activeLoanCount) { this.activeLoanCount = activeLoanCount; }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof User u && u.id == id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return fullName + " (" + username + ")";
    }
}
