package edu.library.server.service;

import edu.library.common.dto.BookSearchCriteria;
import edu.library.common.dto.BookSearchResult;
import edu.library.common.model.Book;
import edu.library.common.model.BookCopy;
import edu.library.common.model.CopyStatus;
import edu.library.common.protocol.ErrorCode;
import edu.library.common.util.TextUtil;
import edu.library.server.concurrency.LockRegistry;
import edu.library.server.dao.BookDao;
import edu.library.server.dao.CopyDao;
import edu.library.server.db.Database;

import java.time.Year;
import java.util.List;

/** Quản lý đầu sách (CRUD_BOOK) và bản sao (CRUD_COPY) – chỉ Thủ thư. */
public class CatalogService {

    private final Database db;
    private final BookDao books;
    private final CopyDao copies;
    private final BookService bookService;
    private final ReservationService reservationService;
    private final LockRegistry locks;

    public CatalogService(Database db, BookDao books, CopyDao copies, BookService bookService,
                          ReservationService reservationService, LockRegistry locks) {
        this.db = db;
        this.books = books;
        this.copies = copies;
        this.bookService = bookService;
        this.reservationService = reservationService;
        this.locks = locks;
    }

    // ---------------- Đầu sách ----------------

    public BookSearchResult listBooks(BookSearchCriteria c) throws Exception {
        return bookService.search(c);
    }

    /** Đầu sách kèm danh sách bản sao. */
    public Book getBook(long id) throws Exception {
        return db.read(conn -> {
            Book b = books.findById(conn, id).orElseThrow(() -> ServiceException.notFound("Không tìm thấy sách."));
            b.setCopies(copies.listByBook(conn, id));
            return b;
        });
    }

    public Book createBook(Book input) throws Exception {
        Book b = validate(input);
        return db.inTransaction(conn -> {
            long id = books.insert(conn, b);
            return books.findById(conn, id).orElseThrow();
        });
    }

    public Book updateBook(Book input) throws Exception {
        if (input == null || input.getId() <= 0) {
            throw ServiceException.badRequest("Thiếu mã sách.");
        }
        Book b = validate(input);
        return db.inTransaction(conn -> {
            if (books.update(conn, b) != 1) {
                throw ServiceException.notFound("Không tìm thấy sách.");
            }
            return books.findById(conn, b.getId()).orElseThrow();
        });
    }

    /** Xóa đầu sách: không được có bản sao đang mượn/đang giữ, và chưa từng có lịch sử mượn. */
    public void deleteBook(long id) throws Exception {
        locks.withLocks(() -> db.inTransaction(conn -> {
            Book b = books.findById(conn, id).orElseThrow(() -> ServiceException.notFound("Không tìm thấy sách."));
            boolean inUse = copies.listByBook(conn, id).stream()
                    .anyMatch(c -> c.getStatus() == CopyStatus.BORROWED || c.getStatus() == CopyStatus.RESERVED);
            if (inUse) {
                throw new ServiceException(ErrorCode.RULE_VIOLATION, "Không thể xóa đầu sách đang có bản sao được mượn hoặc đang giữ.");
            }
            if (books.countHistory(conn, id) > 0) {
                throw new ServiceException(ErrorCode.RULE_VIOLATION,
                        "“" + b.getTitle() + "” đã có lịch sử mượn/đặt nên không thể xóa (cần giữ để tra cứu lịch sử).");
            }
            books.deleteWithCopies(conn, id);
            return null;
        }), LockRegistry.book(id));
    }

    private static Book validate(Book b) throws ServiceException {
        if (b == null) {
            throw ServiceException.badRequest("Thiếu thông tin sách.");
        }
        b.setTitle(TextUtil.trimToNull(b.getTitle()));
        b.setAuthor(TextUtil.trimToNull(b.getAuthor()));
        b.setCategory(TextUtil.trimToNull(b.getCategory()));
        if (b.getTitle() == null || b.getAuthor() == null || b.getCategory() == null) {
            throw ServiceException.badRequest("Vui lòng nhập tên sách, tác giả và thể loại.");
        }
        int year = b.getPublishYear();
        if (year != 0 && (year < 1000 || year > Year.now().getValue())) {
            throw ServiceException.badRequest("Năm xuất bản không hợp lệ.");
        }
        b.setIsbn(TextUtil.trimToNull(b.getIsbn()));
        b.setPublisher(TextUtil.trimToNull(b.getPublisher()));
        b.setDescription(TextUtil.trimToNull(b.getDescription()));
        return b;
    }

    // ---------------- Bản sao ----------------

    public List<BookCopy> listCopies(long bookId) throws Exception {
        return db.read(conn -> copies.listByBook(conn, bookId));
    }

    /**
     * Thêm bản sao mới (mã tự sinh TV-xxxxxx nếu bỏ trống). Nếu đầu sách đang có người chờ,
     * bản sao mới được giao ngay cho người đầu hàng chờ (READY).
     */
    public BookCopy createCopy(long bookId, String code, String shelf, String note) throws Exception {
        return locks.withLocks(() -> db.inTransaction(conn -> {
            books.findById(conn, bookId).orElseThrow(() -> ServiceException.notFound("Không tìm thấy sách."));
            String c = TextUtil.trimToNull(code);
            if (c == null) {
                c = copies.nextCode(conn);
            } else if (copies.findByCode(conn, c).isPresent()) {
                throw new ServiceException(ErrorCode.CONFLICT, "Mã bản sao " + c + " đã tồn tại.");
            }
            long id = copies.insert(conn, bookId, c.toUpperCase(), TextUtil.trimToNull(shelf), TextUtil.trimToNull(note));
            if (reservationService.assignToNextInQueue(conn, id, bookId).isPresent()) {
                copies.updateStatusIf(conn, id, CopyStatus.AVAILABLE, CopyStatus.RESERVED);
            }
            return copies.findById(conn, id).orElseThrow();
        }), LockRegistry.book(bookId));
    }

    /**
     * Sửa vị trí kệ, ghi chú, và chuyển trạng thái Có sẵn ↔ Hỏng.
     * Không cho sửa tay trạng thái Đang mượn / Đã đặt (do nghiệp vụ mượn/đặt quản lý).
     */
    public BookCopy updateCopy(long copyId, String shelf, String note, CopyStatus newStatus) throws Exception {
        BookCopy before = db.read(conn -> copies.findById(conn, copyId))
                .orElseThrow(() -> ServiceException.notFound("Không tìm thấy bản sao."));
        return locks.withLocks(() -> db.inTransaction(conn -> {
            BookCopy cur = copies.findById(conn, copyId).orElseThrow();
            copies.updateInfo(conn, copyId, TextUtil.trimToNull(shelf), TextUtil.trimToNull(note));
            if (newStatus != null && newStatus != cur.getStatus()) {
                boolean allowed = (cur.getStatus() == CopyStatus.AVAILABLE && newStatus == CopyStatus.DAMAGED)
                        || (cur.getStatus() == CopyStatus.DAMAGED && newStatus == CopyStatus.AVAILABLE);
                if (!allowed) {
                    throw new ServiceException(ErrorCode.RULE_VIOLATION, "Không thể chuyển bản sao từ “"
                            + cur.getStatus().getLabel() + "” sang “" + newStatus.getLabel() + "”.");
                }
                CopyStatus target = newStatus;
                // Sửa xong (Hỏng → Có sẵn) mà có người chờ → giữ cho người đầu hàng
                if (newStatus == CopyStatus.AVAILABLE
                        && reservationService.assignToNextInQueue(conn, copyId, cur.getBookId()).isPresent()) {
                    target = CopyStatus.RESERVED;
                }
                if (copies.updateStatusIf(conn, copyId, cur.getStatus(), target) != 1) {
                    throw new ServiceException(ErrorCode.CONFLICT, "Bản sao vừa thay đổi trạng thái. Vui lòng thử lại.");
                }
            }
            return copies.findById(conn, copyId).orElseThrow();
        }), LockRegistry.copy(copyId), LockRegistry.book(before.getBookId()));
    }

    /** Chỉ xóa bản sao Có sẵn/Hỏng chưa từng được mượn; có lịch sử thì nên đánh dấu Hỏng. */
    public void deleteCopy(long copyId) throws Exception {
        locks.withLocks(() -> db.inTransaction(conn -> {
            BookCopy cur = copies.findById(conn, copyId).orElseThrow(() -> ServiceException.notFound("Không tìm thấy bản sao."));
            if (cur.getStatus() == CopyStatus.BORROWED || cur.getStatus() == CopyStatus.RESERVED) {
                throw new ServiceException(ErrorCode.RULE_VIOLATION, "Không thể xóa bản sao đang được mượn hoặc đang giữ.");
            }
            if (copies.countHistory(conn, copyId) > 0) {
                throw new ServiceException(ErrorCode.RULE_VIOLATION,
                        "Bản sao " + cur.getCode() + " đã có lịch sử mượn nên không thể xóa. Hãy đánh dấu “Hỏng”.");
            }
            copies.delete(conn, copyId);
            return null;
        }), LockRegistry.copy(copyId));
    }
}
