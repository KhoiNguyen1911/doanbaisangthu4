package edu.library.server.service;

import edu.library.common.LibraryRules;
import edu.library.common.dto.BookDetailResult;
import edu.library.common.dto.BookSearchCriteria;
import edu.library.common.dto.BookSearchResult;
import edu.library.common.model.Book;
import edu.library.common.model.Reservation;
import edu.library.common.model.User;
import edu.library.server.dao.BookDao;
import edu.library.server.dao.CopyDao;
import edu.library.server.dao.LoanDao;
import edu.library.server.dao.ReservationDao;
import edu.library.server.db.Database;

/** Tìm kiếm và xem chi tiết sách. */
public class BookService {

    private final Database db;
    private final BookDao bookDao;
    private final CopyDao copyDao;
    private final LoanDao loanDao;
    private final ReservationDao reservationDao;
    private final LibraryRules rules;

    public BookService(Database db, BookDao bookDao, CopyDao copyDao, LoanDao loanDao,
                       ReservationDao reservationDao, LibraryRules rules) {
        this.db = db;
        this.bookDao = bookDao;
        this.copyDao = copyDao;
        this.loanDao = loanDao;
        this.reservationDao = reservationDao;
        this.rules = rules;
    }

    public BookSearchResult search(BookSearchCriteria criteria) throws Exception {
        BookSearchCriteria c = criteria == null ? new BookSearchCriteria() : criteria;
        c.sanitize();
        if (c.getYearFrom() != null && c.getYearTo() != null && c.getYearFrom() > c.getYearTo()) {
            throw ServiceException.badRequest("Năm bắt đầu phải nhỏ hơn hoặc bằng năm kết thúc.");
        }
        return db.read(conn -> {
            BookDao.Page page = bookDao.search(conn, c);
            return new BookSearchResult(page.items(), page.total(), c.getPage(), c.getPageSize(),
                    bookDao.listCategories(conn), bookDao.listAuthors(conn));
        });
    }

    /** Chi tiết sách + danh sách bản sao + trạng thái mượn/đặt trước của người xem. */
    public BookDetailResult getDetail(long bookId, User viewer) throws Exception {
        if (bookId <= 0) {
            throw ServiceException.badRequest("Thiếu mã sách.");
        }
        return db.read(conn -> {
            Book book = bookDao.findById(conn, bookId)
                    .orElseThrow(() -> ServiceException.notFound("Không tìm thấy sách."));
            book.setCopies(copyDao.listByBook(conn, bookId));
            boolean borrowed = loanDao.hasActiveLoanForBook(conn, viewer.getId(), bookId);
            Reservation reservation = reservationDao.findActive(conn, viewer.getId(), bookId).orElse(null);
            return new BookDetailResult(book, borrowed, reservation, rules.getLoanDays(), rules.getMaxRenewals());
        });
    }
}
