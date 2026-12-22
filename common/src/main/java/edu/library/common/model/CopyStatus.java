package edu.library.common.model;

/** Trạng thái của một bản sao sách. */
public enum CopyStatus {
    /** Đang nằm trên kệ, có thể cho mượn. */
    AVAILABLE("Có sẵn"),
    /** Đang có một phiếu mượn chưa trả. */
    BORROWED("Đang mượn"),
    /** Đã được giữ cho người đặt trước (chờ nhận tại quầy). */
    RESERVED("Đã đặt"),
    /** Hỏng, không cho mượn. */
    DAMAGED("Hỏng");

    private final String label;

    CopyStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
