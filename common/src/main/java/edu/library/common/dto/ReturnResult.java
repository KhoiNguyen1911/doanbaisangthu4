package edu.library.common.dto;

import edu.library.common.model.Loan;

/** Kết quả RETURN: phiếu mượn đã trả, tiền phạt (nếu trễ) và người đặt trước được giữ sách (nếu có). */
public class ReturnResult {
    private Loan loan;
    private long overdueDays;
    private long fineAmount;
    private boolean finePaid;
    /** Tên người đứng đầu hàng chờ vừa được chuyển sang "Sẵn sàng nhận", null nếu không có. */
    private String reservedForName;

    public ReturnResult() {
    }

    public ReturnResult(Loan loan, long overdueDays, long fineAmount, boolean finePaid, String reservedForName) {
        this.loan = loan;
        this.overdueDays = overdueDays;
        this.fineAmount = fineAmount;
        this.finePaid = finePaid;
        this.reservedForName = reservedForName;
    }

    public Loan getLoan() { return loan; }
    public long getOverdueDays() { return overdueDays; }
    public long getFineAmount() { return fineAmount; }
    public boolean isFinePaid() { return finePaid; }
    public String getReservedForName() { return reservedForName; }
}
