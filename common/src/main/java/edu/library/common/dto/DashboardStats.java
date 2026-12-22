package edu.library.common.dto;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Số liệu màn Tổng quan của Thủ thư (lệnh DASHBOARD). */
public class DashboardStats {

    /** Số lượt mượn trong một ngày (biểu đồ "Lượt mượn theo tuần"). */
    public static class DailyCount {
        private LocalDate date;
        private int count;

        public DailyCount() {
        }

        public DailyCount(LocalDate date, int count) {
            this.date = date;
            this.count = count;
        }

        public LocalDate getDate() { return date; }
        public int getCount() { return count; }
    }

    /** Một dòng "Sách mượn nhiều nhất". */
    public static class TopBook {
        private long bookId;
        private String title;
        private String author;
        private String category;
        private int count;

        public TopBook() {
        }

        public TopBook(long bookId, String title, String author, String category, int count) {
            this.bookId = bookId;
            this.title = title;
            this.author = author;
            this.category = category;
            this.count = count;
        }

        public long getBookId() { return bookId; }
        public String getTitle() { return title; }
        public String getAuthor() { return author; }
        public String getCategory() { return category; }
        public int getCount() { return count; }
    }

    public int totalBooks;
    public int booksAddedThisMonth;
    public int totalCopies;
    public int availableCopies;
    public int borrowedCopies;
    public int reservedCopies;
    public int damagedCopies;
    public int loansToday;
    public int overdueLoans;
    public int waitingReservations;
    public int readyReservations;
    public int totalMembers;
    public long unpaidFines;
    public List<DailyCount> loansLast7Days = new ArrayList<>();
    public List<TopBook> topBooksThisMonth = new ArrayList<>();

    /** Tỷ lệ bản sao đang dùng được (không hỏng), %. */
    public int getUsablePercent() {
        return totalCopies == 0 ? 100 : Math.round(100f * (totalCopies - damagedCopies) / totalCopies);
    }

    public int getLoansThisWeek() {
        return loansLast7Days.stream().mapToInt(DailyCount::getCount).sum();
    }
}
