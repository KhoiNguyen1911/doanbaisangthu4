package edu.library.client.ui.component;

import edu.library.common.model.CopyStatus;
import edu.library.common.model.ReservationStatus;
import javafx.scene.control.Label;

/** Tạo badge trạng thái màu như Figma (Có sẵn = xanh lá, Đã đặt = vàng, Hỏng/Quá hạn = đỏ...). */
public final class Badges {

    private Badges() {
    }

    public static Label of(String text, String variant) {
        Label l = new Label(text);
        l.getStyleClass().addAll("badge", "badge-" + variant);
        l.setMinWidth(Label.USE_PREF_SIZE);
        return l;
    }

    public static Label copyStatus(CopyStatus status) {
        return of(status.getLabel(), switch (status) {
            case AVAILABLE -> "success";
            case BORROWED -> "info";
            case RESERVED -> "warning";
            case DAMAGED -> "danger";
        });
    }

    public static Label reservationStatus(ReservationStatus status) {
        return of(status.getLabel(), switch (status) {
            case READY -> "success";
            case WAITING -> "warning";
            case FULFILLED -> "info";
            case CANCELLED, EXPIRED -> "neutral";
        });
    }

    /** "Còn 3/5 bản" (xanh) hoặc "Hết sách" (đỏ). */
    public static Label availability(int available, int total) {
        return available > 0
                ? of("Còn " + available + "/" + total + " bản", "success")
                : of("Hết sách", "danger");
    }
}
