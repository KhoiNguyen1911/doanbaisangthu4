package edu.library.common.model;

/**
 * Trạng thái phiếu mượn. "Quá hạn" không lưu trong DB mà được tính
 * từ dueDate so với ngày hiện tại (xem {@link Loan#getOverdueDays}).
 */
public enum LoanStatus {
    BORROWED("Đang mượn"),
    RETURNED("Đã trả");

    private final String label;

    LoanStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
