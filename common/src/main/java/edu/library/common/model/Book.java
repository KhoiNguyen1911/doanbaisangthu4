package edu.library.common.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Đầu sách. Mỗi đầu sách có nhiều bản sao ({@link BookCopy}).
 * totalCopies/availableCopies do server tính sẵn khi tìm kiếm.
 */
public class Book {
    private long id;
    private String isbn;
    private String title;
    private String author;
    private String category;
    private String publisher;
    private int publishYear;
    private String description;

    /** Tổng số bản sao (không tính bản sao hỏng). */
    private int totalCopies;
    /** Số bản sao có trạng thái AVAILABLE. */
    private int availableCopies;
    /** Số người đang chờ trong hàng đặt trước. */
    private int waitingCount;
    /** Danh sách bản sao – chỉ điền ở GET_BOOK_DETAIL. */
    private List<BookCopy> copies = new ArrayList<>();

    public Book() {
    }

    public Book(long id, String title, String author, String category, int publishYear) {
        this.id = id;
        this.title = title;
        this.author = author;
        this.category = category;
        this.publishYear = publishYear;
    }

    public boolean isAvailable() {
        return availableCopies > 0;
    }

    /** Chuỗi "Còn 3/5 bản" hoặc "Hết sách" như trên Figma. */
    public String getAvailabilityText() {
        return availableCopies > 0
                ? "Còn " + availableCopies + "/" + totalCopies + " bản"
                : "Hết sách";
    }

    /** Mã đầu sách hiển thị, ví dụ S0012. */
    public String getCode() {
        return String.format("S%04d", id);
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getIsbn() { return isbn; }
    public void setIsbn(String isbn) { this.isbn = isbn; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getAuthor() { return author; }
    public void setAuthor(String author) { this.author = author; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getPublisher() { return publisher; }
    public void setPublisher(String publisher) { this.publisher = publisher; }
    public int getPublishYear() { return publishYear; }
    public void setPublishYear(int publishYear) { this.publishYear = publishYear; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public int getTotalCopies() { return totalCopies; }
    public void setTotalCopies(int totalCopies) { this.totalCopies = totalCopies; }
    public int getAvailableCopies() { return availableCopies; }
    public void setAvailableCopies(int availableCopies) { this.availableCopies = availableCopies; }
    public int getWaitingCount() { return waitingCount; }
    public void setWaitingCount(int waitingCount) { this.waitingCount = waitingCount; }
    public List<BookCopy> getCopies() { return copies; }
    public void setCopies(List<BookCopy> copies) { this.copies = copies == null ? new ArrayList<>() : copies; }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof Book b && b.id == id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return title + " – " + author;
    }
}
