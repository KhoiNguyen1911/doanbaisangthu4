package edu.library.common.model;

import java.time.LocalDate;
import java.util.Objects;

/** Một bản sao vật lý của đầu sách, có mã riêng (ví dụ TV-000012) và vị trí kệ. */
public class BookCopy {
    private long id;
    private long bookId;
    private String code;
    private String shelfLocation;
    private CopyStatus status = CopyStatus.AVAILABLE;
    private String note;

    /** Hạn trả dự kiến nếu đang mượn – chỉ để hiển thị ("Dự kiến trả 28/06"). */
    private LocalDate expectedReturnDate;
    /** Tên sách – điền sẵn khi trả về cho Quầy Mượn/Trả. */
    private String bookTitle;

    public BookCopy() {
    }

    public BookCopy(long id, long bookId, String code, String shelfLocation, CopyStatus status) {
        this.id = id;
        this.bookId = bookId;
        this.code = code;
        this.shelfLocation = shelfLocation;
        this.status = status;
    }

    public boolean isAvailable() {
        return status == CopyStatus.AVAILABLE;
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public long getBookId() { return bookId; }
    public void setBookId(long bookId) { this.bookId = bookId; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getShelfLocation() { return shelfLocation; }
    public void setShelfLocation(String shelfLocation) { this.shelfLocation = shelfLocation; }
    public CopyStatus getStatus() { return status; }
    public void setStatus(CopyStatus status) { this.status = status; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public LocalDate getExpectedReturnDate() { return expectedReturnDate; }
    public void setExpectedReturnDate(LocalDate expectedReturnDate) { this.expectedReturnDate = expectedReturnDate; }
    public String getBookTitle() { return bookTitle; }
    public void setBookTitle(String bookTitle) { this.bookTitle = bookTitle; }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof BookCopy c && c.id == id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return code + " (" + status.getLabel() + ")";
    }
}
