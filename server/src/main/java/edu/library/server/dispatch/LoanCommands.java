package edu.library.server.dispatch;

import edu.library.common.protocol.Command;
import edu.library.common.protocol.Request;
import edu.library.common.protocol.Response;
import edu.library.server.service.LoanService;
import edu.library.server.service.ReservationService;

/** Ánh xạ lệnh mượn/trả/gia hạn/đặt trước/lịch sử → LoanService, ReservationService. */
public final class LoanCommands {

    private LoanCommands() {
    }

    public static void register(RequestDispatcher d, LoanService loans, ReservationService reservations) {
        // data: {copyId} | {bookId} | {copyCode}; Thủ thư thêm {userId} để mượn hộ tại quầy
        d.register(Command.BORROW, ctx -> {
            Request r = ctx.request();
            Long userId = optLong(r, "userId");
            var loan = r.has("copyCode")
                    ? loans.borrowByCode(ctx.user(), userId, r.getString("copyCode"))
                    : loans.borrow(ctx.user(), userId, optLong(r, "copyId"), optLong(r, "bookId"));
            return Response.ok("Mượn sách thành công. Hạn trả: "
                    + loan.getDueDate().format(edu.library.common.AppConstants.DISPLAY_DATE) + ".", loan);
        });

        // data: {loanId} | {copyCode}, Thủ thư: {finePaid, damaged}
        d.register(Command.RETURN, ctx -> {
            Request r = ctx.request();
            var result = loans.returnBook(ctx.user(), optLong(r, "loanId"), r.getString("copyCode"),
                    r.getBoolean("finePaid", false), r.getBoolean("damaged", false));
            String msg = result.getFineAmount() > 0
                    ? "Đã nhận trả sách. Trễ " + result.getOverdueDays() + " ngày, tiền phạt "
                      + edu.library.common.LibraryRules.formatMoney(result.getFineAmount()) + "."
                    : "Đã nhận trả sách đúng hạn.";
            return Response.ok(msg, result);
        });

        // data: {loanId}
        d.register(Command.RENEW, ctx -> {
            var loan = loans.renew(ctx.user(), ctx.request().getLong("loanId", -1));
            return Response.ok("Gia hạn thành công. Hạn trả mới: "
                    + loan.getDueDate().format(edu.library.common.AppConstants.DISPLAY_DATE) + ".", loan);
        });

        d.register(Command.MY_LOANS, ctx -> Response.ok(loans.myLoans(ctx.user())));

        // data: {months} (≤ 0 = tất cả)
        d.register(Command.HISTORY, ctx -> Response.ok(loans.history(ctx.user(), ctx.request().getInt("months", 3))));

        // data: {bookId}
        d.register(Command.RESERVE, ctx -> {
            var res = reservations.reserve(ctx.user(), ctx.request().getLong("bookId", -1));
            return Response.ok("Đặt trước thành công. Bạn đang ở vị trí thứ " + res.getQueuePosition() + " trong hàng chờ.", res);
        });

        // data: {reservationId}
        d.register(Command.CANCEL_RESERVATION, ctx -> {
            var res = reservations.cancel(ctx.user(), ctx.request().getLong("reservationId", -1));
            return Response.ok("Đã hủy đặt trước.", res);
        });

        d.register(Command.MY_RESERVATIONS, ctx -> Response.ok(reservations.myReservations(ctx.user())));
    }

    private static Long optLong(Request r, String key) {
        long v = r.getLong(key, -1);
        return v > 0 ? v : null;
    }
}
