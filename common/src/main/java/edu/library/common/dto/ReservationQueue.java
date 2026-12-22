package edu.library.common.dto;

import edu.library.common.model.Reservation;

import java.util.ArrayList;
import java.util.List;

/** Hàng chờ đặt trước của một đầu sách (LIST_RESERVATIONS). */
public class ReservationQueue {
    private long bookId;
    private String title;
    private String author;
    private int totalCopies;
    private int borrowedCopies;
    /** READY trước, sau đó WAITING theo thứ tự FIFO. */
    private List<Reservation> entries = new ArrayList<>();

    public ReservationQueue() {
    }

    public ReservationQueue(long bookId, String title, String author, int totalCopies, int borrowedCopies) {
        this.bookId = bookId;
        this.title = title;
        this.author = author;
        this.totalCopies = totalCopies;
        this.borrowedCopies = borrowedCopies;
    }

    public long getWaitingCount() {
        return entries.stream().filter(r -> r.getStatus() == edu.library.common.model.ReservationStatus.WAITING).count();
    }

    public long getBookId() { return bookId; }
    public String getTitle() { return title; }
    public String getAuthor() { return author; }
    public int getTotalCopies() { return totalCopies; }
    public int getBorrowedCopies() { return borrowedCopies; }
    public List<Reservation> getEntries() { return entries; }
}
