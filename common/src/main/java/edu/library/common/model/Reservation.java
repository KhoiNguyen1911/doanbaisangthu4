package edu.library.common.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Đặt trước một đầu sách. Khi có bản sao được trả, người đứng đầu hàng chờ
 * (reservedAt sớm nhất) chuyển sang READY và bản sao được giữ (copyId).
 */
public class Reservation {
    private long id;
    private long userId;
    private long bookId;
    /** Bản sao được giữ – chỉ có khi status = READY. */
    private Long copyId;
    private LocalDateTime reservedAt;
    private LocalDateTime readyAt;
    /** Hạn cuối đến nhận sách (khi READY). */
    private LocalDate expireDate;
    private ReservationStatus status = ReservationStatus.WAITING;

    // Thông tin hiển thị
    private String bookTitle;
    private String bookAuthor;
    private String copyCode;
    private String userFullName;
    /** Vị trí trong hàng chờ (1 = đầu hàng), server tính khi trả về. */
    private int queuePosition;
    /** Tổng số người đang chờ đầu sách này. */
    private int queueSize;

    public Reservation() {
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public long getUserId() { return userId; }
    public void setUserId(long userId) { this.userId = userId; }
    public long getBookId() { return bookId; }
    public void setBookId(long bookId) { this.bookId = bookId; }
    public Long getCopyId() { return copyId; }
    public void setCopyId(Long copyId) { this.copyId = copyId; }
    public LocalDateTime getReservedAt() { return reservedAt; }
    public void setReservedAt(LocalDateTime reservedAt) { this.reservedAt = reservedAt; }
    public LocalDateTime getReadyAt() { return readyAt; }
    public void setReadyAt(LocalDateTime readyAt) { this.readyAt = readyAt; }
    public LocalDate getExpireDate() { return expireDate; }
    public void setExpireDate(LocalDate expireDate) { this.expireDate = expireDate; }
    public ReservationStatus getStatus() { return status; }
    public void setStatus(ReservationStatus status) { this.status = status; }
    public String getBookTitle() { return bookTitle; }
    public void setBookTitle(String bookTitle) { this.bookTitle = bookTitle; }
    public String getBookAuthor() { return bookAuthor; }
    public void setBookAuthor(String bookAuthor) { this.bookAuthor = bookAuthor; }
    public String getCopyCode() { return copyCode; }
    public void setCopyCode(String copyCode) { this.copyCode = copyCode; }
    public String getUserFullName() { return userFullName; }
    public void setUserFullName(String userFullName) { this.userFullName = userFullName; }
    public int getQueuePosition() { return queuePosition; }
    public void setQueuePosition(int queuePosition) { this.queuePosition = queuePosition; }
    public int getQueueSize() { return queueSize; }
    public void setQueueSize(int queueSize) { this.queueSize = queueSize; }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof Reservation r && r.id == id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
