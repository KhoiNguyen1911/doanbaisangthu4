package edu.library.common.model;

import java.time.LocalDateTime;
import java.util.Objects;

/** Khoản phạt phát sinh khi trả sách trễ hạn (mỗi phiếu mượn tối đa 1 khoản phạt). */
public class Fine {
    private long id;
    private long loanId;
    private long userId;
    /** Số tiền (VNĐ). */
    private long amount;
    private int overdueDays;
    private boolean paid;
    private LocalDateTime createdAt;
    private LocalDateTime paidAt;

    // Thông tin hiển thị
    private String bookTitle;
    private String userFullName;

    public Fine() {
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public long getLoanId() { return loanId; }
    public void setLoanId(long loanId) { this.loanId = loanId; }
    public long getUserId() { return userId; }
    public void setUserId(long userId) { this.userId = userId; }
    public long getAmount() { return amount; }
    public void setAmount(long amount) { this.amount = amount; }
    public int getOverdueDays() { return overdueDays; }
    public void setOverdueDays(int overdueDays) { this.overdueDays = overdueDays; }
    public boolean isPaid() { return paid; }
    public void setPaid(boolean paid) { this.paid = paid; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getPaidAt() { return paidAt; }
    public void setPaidAt(LocalDateTime paidAt) { this.paidAt = paidAt; }
    public String getBookTitle() { return bookTitle; }
    public void setBookTitle(String bookTitle) { this.bookTitle = bookTitle; }
    public String getUserFullName() { return userFullName; }
    public void setUserFullName(String userFullName) { this.userFullName = userFullName; }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof Fine f && f.id == id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
