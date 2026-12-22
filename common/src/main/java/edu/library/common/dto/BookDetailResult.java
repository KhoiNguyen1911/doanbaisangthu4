package edu.library.common.dto;

import edu.library.common.model.Book;
import edu.library.common.model.Reservation;

/**
 * Kết quả GET_BOOK_DETAIL: sách (kèm danh sách bản sao) và trạng thái của người đang xem,
 * để màn Chi tiết sách quyết định hiển thị nút "Mượn sách", "Đặt trước" hay "Đã mượn".
 */
public class BookDetailResult {
    private Book book;
    /** Người xem đang mượn một bản sao của đầu sách này. */
    private boolean borrowedByMe;
    /** Đặt trước còn hiệu lực của người xem (WAITING/READY), null nếu không có. */
    private Reservation myReservation;
    private int loanDays;
    private int maxRenewals;

    public BookDetailResult() {
    }

    public BookDetailResult(Book book, boolean borrowedByMe, Reservation myReservation, int loanDays, int maxRenewals) {
        this.book = book;
        this.borrowedByMe = borrowedByMe;
        this.myReservation = myReservation;
        this.loanDays = loanDays;
        this.maxRenewals = maxRenewals;
    }

    public Book getBook() { return book; }
    public boolean isBorrowedByMe() { return borrowedByMe; }
    public Reservation getMyReservation() { return myReservation; }
    public int getLoanDays() { return loanDays; }
    public int getMaxRenewals() { return maxRenewals; }
}
