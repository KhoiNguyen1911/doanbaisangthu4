package edu.library.common.model;

/** Trạng thái đặt trước. Hàng chờ xử lý theo FIFO (reservedAt tăng dần). */
public enum ReservationStatus {
    /** Đang xếp hàng chờ có bản sao được trả. */
    WAITING("Đang chờ"),
    /** Đã có bản sao được giữ riêng, chờ thành viên đến nhận trước expireDate. */
    READY("Sẵn sàng nhận"),
    /** Thành viên đã nhận sách (đã tạo phiếu mượn). */
    FULFILLED("Đã nhận"),
    CANCELLED("Đã hủy"),
    /** Quá hạn nhận mà không đến lấy. */
    EXPIRED("Hết hạn");

    private final String label;

    ReservationStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** Đặt trước còn hiệu lực (đang chờ hoặc đang giữ sách). */
    public boolean isActive() {
        return this == WAITING || this == READY;
    }
}
