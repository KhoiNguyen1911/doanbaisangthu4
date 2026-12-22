package edu.library.common.model;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/** Phiếu mượn: một thành viên mượn một bản sao. */
public class Loan {
    private long id;
    private long userId;
    private long copyId;
    private LocalDate borrowDate;
    private LocalDate dueDate;
    private LocalDate returnDate;
    private int renewCount;
    private LoanStatus status = LoanStatus.BORROWED;

    // Thông tin hiển thị (server JOIN sẵn, không lưu ở bảng loans)
    private long bookId;
    private String bookTitle;
    private String bookAuthor;
    private String copyCode;
    private String userFullName;
    /** Tiền phạt (VNĐ): tạm tính nếu đang mượn quá hạn, chính thức nếu đã trả. */
    private long fineAmount;
    /** Khoản phạt đã thanh toán chưa (chỉ có nghĩa khi fineAmount > 0 và đã trả sách). */
    private boolean finePaid;
    /** Có người đang chờ đặt trước đầu sách này (không gia hạn được). */
    private boolean hasWaitingReservations;

    public Loan() {
    }

    /**
     * Số ngày trễ tính đến ngày {@code today} (đang mượn) hoặc đến ngày trả (đã trả).
     * Trả về 0 nếu không trễ.
     */
    public long getOverdueDays(LocalDate today) {
        if (dueDate == null) {
            return 0;
        }
        LocalDate end = returnDate != null ? returnDate : today;
        return Math.max(0, ChronoUnit.DAYS.between(dueDate, end));
    }

    /** Đang mượn và đã quá hạn tại ngày {@code today}. */
    public boolean isOverdue(LocalDate today) {
        return status == LoanStatus.BORROWED && getOverdueDays(today) > 0;
    }

    /** Số ngày còn lại tới hạn trả (âm nếu đã quá hạn). */
    public long getDaysUntilDue(LocalDate today) {
        return dueDate == null ? 0 : ChronoUnit.DAYS.between(today, dueDate);
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public long getUserId() { return userId; }
    public void setUserId(long userId) { this.userId = userId; }
    public long getCopyId() { return copyId; }
    public void setCopyId(long copyId) { this.copyId = copyId; }
    public LocalDate getBorrowDate() { return borrowDate; }
    public void setBorrowDate(LocalDate borrowDate) { this.borrowDate = borrowDate; }
    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }
    public LocalDate getReturnDate() { return returnDate; }
    public void setReturnDate(LocalDate returnDate) { this.returnDate = returnDate; }
    public int getRenewCount() { return renewCount; }
    public void setRenewCount(int renewCount) { this.renewCount = renewCount; }
    public LoanStatus getStatus() { return status; }
    public void setStatus(LoanStatus status) { this.status = status; }
    public long getBookId() { return bookId; }
    public void setBookId(long bookId) { this.bookId = bookId; }
    public String getBookTitle() { return bookTitle; }
    public void setBookTitle(String bookTitle) { this.bookTitle = bookTitle; }
    public String getBookAuthor() { return bookAuthor; }
    public void setBookAuthor(String bookAuthor) { this.bookAuthor = bookAuthor; }
    public String getCopyCode() { return copyCode; }
    public void setCopyCode(String copyCode) { this.copyCode = copyCode; }
    public String getUserFullName() { return userFullName; }
    public void setUserFullName(String userFullName) { this.userFullName = userFullName; }
    public long getFineAmount() { return fineAmount; }
    public void setFineAmount(long fineAmount) { this.fineAmount = fineAmount; }
    public boolean isFinePaid() { return finePaid; }
    public void setFinePaid(boolean finePaid) { this.finePaid = finePaid; }
    public boolean isHasWaitingReservations() { return hasWaitingReservations; }
    public void setHasWaitingReservations(boolean v) { this.hasWaitingReservations = v; }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof Loan l && l.id == id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
