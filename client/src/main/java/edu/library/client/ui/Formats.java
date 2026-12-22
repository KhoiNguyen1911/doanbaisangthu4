package edu.library.client.ui;

import edu.library.client.ui.component.Badges;
import edu.library.common.AppConstants;
import edu.library.common.LibraryRules;
import edu.library.common.model.Loan;
import edu.library.common.model.LoanStatus;
import javafx.scene.control.Label;

import java.time.LocalDate;

/** Định dạng hiển thị dùng chung (ngày dd/MM/yyyy, tiền "15.000đ", badge hạn trả). */
public final class Formats {

    private Formats() {
    }

    public static String date(LocalDate d) {
        return d == null ? "—" : d.format(AppConstants.DISPLAY_DATE);
    }

    public static String money(long amount) {
        return LibraryRules.formatMoney(amount);
    }

    /** "Còn 16 ngày" / "Hôm nay đến hạn" / "Quá hạn 3 ngày" cho sách đang mượn. */
    public static String dueText(Loan loan, LocalDate today) {
        long days = loan.getDaysUntilDue(today);
        if (days < 0) {
            return "Quá hạn " + (-days) + " ngày";
        }
        return days == 0 ? "Hôm nay đến hạn" : "Còn " + days + " ngày";
    }

    /** Badge màu theo hạn trả: đỏ = quá hạn, vàng = còn ≤ 3 ngày, xanh dương = còn lâu. */
    public static Label dueBadge(Loan loan, LocalDate today) {
        long days = loan.getDaysUntilDue(today);
        String variant = days < 0 ? "danger" : days <= 3 ? "warning" : "info";
        return Badges.of(dueText(loan, today), variant);
    }

    /** Trạng thái một phiếu trong lịch sử. */
    public static Label historyBadge(Loan loan, LocalDate today) {
        if (loan.getStatus() == LoanStatus.BORROWED) {
            return loan.isOverdue(today) ? Badges.of("Quá hạn " + loan.getOverdueDays(today) + " ngày", "danger")
                    : Badges.of("Đang mượn", "info");
        }
        long late = loan.getOverdueDays(today);
        return late > 0 ? Badges.of("Trả trễ " + late + " ngày", "warning") : Badges.of("Đã trả đúng hạn", "success");
    }

    /** Tên gọi thân mật: hai chữ cuối ("Nguyễn Minh Anh" → "Minh Anh"). */
    public static String shortName(String fullName) {
        String[] parts = fullName.trim().split("\\s+");
        return parts.length >= 3 ? parts[parts.length - 2] + " " + parts[parts.length - 1] : parts[parts.length - 1];
    }
}
