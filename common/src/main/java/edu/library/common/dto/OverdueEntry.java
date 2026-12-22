package edu.library.common.dto;

import edu.library.common.model.Loan;

/** Một phiếu mượn quá hạn kèm thông tin liên hệ người mượn (LIST_OVERDUE). */
public class OverdueEntry {
    private Loan loan;
    private String className;
    private String phone;
    private String email;
    private long overdueDays;
    private long fineAmount;

    public OverdueEntry() {
    }

    public OverdueEntry(Loan loan, String className, String phone, String email, long overdueDays, long fineAmount) {
        this.loan = loan;
        this.className = className;
        this.phone = phone;
        this.email = email;
        this.overdueDays = overdueDays;
        this.fineAmount = fineAmount;
    }

    public Loan getLoan() { return loan; }
    public String getClassName() { return className; }
    public String getPhone() { return phone; }
    public String getEmail() { return email; }
    public long getOverdueDays() { return overdueDays; }
    public long getFineAmount() { return fineAmount; }
}
