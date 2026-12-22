package edu.library.common.dto;

import edu.library.common.model.BookCopy;
import edu.library.common.model.Loan;
import edu.library.common.model.User;

import java.time.LocalDate;

/**
 * Xem trước giao dịch tại Quầy Mượn/Trả (PREVIEW_TRANSACTION) – KHÔNG ghi DB.
 * Server vẫn kiểm tra lại toàn bộ khi Thủ thư bấm xác nhận (dữ liệu có thể đã đổi).
 */
public class TransactionPreview {

    public enum Mode { BORROW, RETURN }

    private Mode mode;
    /** Người mượn (BORROW: người được nhập; RETURN: người đang giữ sách). */
    private User member;
    private long unpaidFine;
    private BookCopy copy;
    /** RETURN: phiếu mượn đang mở của bản sao. */
    private Loan loan;
    /** BORROW: hạn trả nếu cho mượn hôm nay. */
    private LocalDate expectedDueDate;
    /** RETURN: số ngày trễ và tiền phạt nếu nhận trả hôm nay. */
    private long overdueDays;
    private long fineAmount;
    /** Có thể thực hiện giao dịch không; nếu không thì lý do. */
    private boolean canProceed;
    private String blockReason;
    /** RETURN: người đầu hàng chờ sẽ được giữ sách sau khi trả. */
    private String nextReservationName;

    public TransactionPreview() {
    }

    public Mode getMode() { return mode; }
    public void setMode(Mode mode) { this.mode = mode; }
    public User getMember() { return member; }
    public void setMember(User member) { this.member = member; }
    public long getUnpaidFine() { return unpaidFine; }
    public void setUnpaidFine(long unpaidFine) { this.unpaidFine = unpaidFine; }
    public BookCopy getCopy() { return copy; }
    public void setCopy(BookCopy copy) { this.copy = copy; }
    public Loan getLoan() { return loan; }
    public void setLoan(Loan loan) { this.loan = loan; }
    public LocalDate getExpectedDueDate() { return expectedDueDate; }
    public void setExpectedDueDate(LocalDate d) { this.expectedDueDate = d; }
    public long getOverdueDays() { return overdueDays; }
    public void setOverdueDays(long overdueDays) { this.overdueDays = overdueDays; }
    public long getFineAmount() { return fineAmount; }
    public void setFineAmount(long fineAmount) { this.fineAmount = fineAmount; }
    public boolean isCanProceed() { return canProceed; }
    public void setCanProceed(boolean canProceed) { this.canProceed = canProceed; }
    public String getBlockReason() { return blockReason; }
    public void setBlockReason(String blockReason) { this.blockReason = blockReason; }
    public String getNextReservationName() { return nextReservationName; }
    public void setNextReservationName(String name) { this.nextReservationName = name; }
}
