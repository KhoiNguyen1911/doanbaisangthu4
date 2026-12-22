package edu.library.server.service;

import edu.library.common.LibraryRules;
import edu.library.common.model.CopyStatus;
import edu.library.common.model.Reservation;
import edu.library.common.model.ReservationStatus;
import edu.library.common.model.User;
import edu.library.common.protocol.ErrorCode;
import edu.library.server.concurrency.LockRegistry;
import edu.library.server.dao.BookDao;
import edu.library.server.dao.CopyDao;
import edu.library.server.dao.LoanDao;
import edu.library.server.dao.ReservationDao;
import edu.library.server.dao.UserDao;
import edu.library.server.db.Database;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Đặt trước với hàng chờ FIFO.
 * <ul>
 *   <li>Chỉ đặt trước được khi đầu sách đã hết bản có sẵn.</li>
 *   <li>Khi có bản sao được trả / được nhả, người ĐẦU hàng chờ chuyển sang READY ("Sẵn sàng nhận"),
 *       bản sao chuyển sang RESERVED và được giữ {@code reservationHoldDays} ngày.</li>
 *   <li>Quá hạn nhận → EXPIRED, bản sao chuyển cho người tiếp theo (job chạy định kỳ).</li>
 * </ul>
 */
public class ReservationService {

    private static final Logger LOG = Logger.getLogger(ReservationService.class.getName());

    private final Database db;
    private final ReservationDao reservations;
    private final CopyDao copies;
    private final LoanDao loans;
    private final BookDao books;
    private final UserDao users;
    private final LockRegistry locks;
    private final LibraryRules rules;
    private final Clock clock;

    public ReservationService(Database db, ReservationDao reservations, CopyDao copies, LoanDao loans, BookDao books,
                              UserDao users, LockRegistry locks, LibraryRules rules, Clock clock) {
        this.db = db;
        this.reservations = reservations;
        this.copies = copies;
        this.loans = loans;
        this.books = books;
        this.users = users;
        this.locks = locks;
        this.rules = rules;
        this.clock = clock;
    }

    /** Đặt trước một đầu sách cho chính mình. */
    public Reservation reserve(User actor, long bookId) throws Exception {
        if (bookId <= 0) {
            throw ServiceException.badRequest("Thiếu mã sách.");
        }
        long userId = actor.getId();
        return locks.withLocks(() -> db.inTransaction(conn -> {
            requireActiveUser(conn, userId);
            books.findById(conn, bookId).orElseThrow(() -> ServiceException.notFound("Không tìm thấy sách."));
            if (loans.hasActiveLoanForBook(conn, userId, bookId)) {
                throw rule("Bạn đang mượn một bản của sách này.");
            }
            if (reservations.findActive(conn, userId, bookId).isPresent()) {
                throw rule("Bạn đã đặt trước sách này rồi.");
            }
            if (copies.countByStatus(conn, bookId, CopyStatus.AVAILABLE) > 0) {
                throw rule("Sách vẫn còn bản có sẵn, bạn có thể mượn ngay.");
            }
            long id = reservations.insertWaiting(conn, userId, bookId, LocalDateTime.now(clock));
            return reservations.findById(conn, id).orElseThrow();
        }), LockRegistry.book(bookId));
    }

    /** Hủy đặt trước (của mình, hoặc Thủ thư hủy hộ). Nếu đang giữ sách thì nhả bản sao cho người kế tiếp. */
    public Reservation cancel(User actor, long reservationId) throws Exception {
        Reservation r = db.read(conn -> reservations.findById(conn, reservationId))
                .orElseThrow(() -> ServiceException.notFound("Không tìm thấy lượt đặt trước."));
        if (!actor.isLibrarian() && r.getUserId() != actor.getId()) {
            throw new ServiceException(ErrorCode.FORBIDDEN, "Bạn không thể hủy đặt trước của người khác.");
        }
        String[] keys = r.getCopyId() != null
                ? new String[]{LockRegistry.copy(r.getCopyId()), LockRegistry.book(r.getBookId())}
                : new String[]{LockRegistry.book(r.getBookId())};
        return locks.withLocks(() -> db.inTransaction(conn -> {
            Reservation cur = reservations.findById(conn, reservationId).orElseThrow();
            if (!cur.getStatus().isActive()) {
                throw rule("Lượt đặt trước này đã kết thúc (" + cur.getStatus().getLabel() + ").");
            }
            if (reservations.updateStatusIf(conn, cur.getId(), cur.getStatus(), ReservationStatus.CANCELLED) != 1) {
                throw new ServiceException(ErrorCode.CONFLICT, "Đặt trước vừa được cập nhật bởi người khác. Vui lòng thử lại.");
            }
            if (cur.getStatus() == ReservationStatus.READY && cur.getCopyId() != null) {
                releaseHeldCopy(conn, cur.getCopyId(), cur.getBookId());
            }
            return reservations.findById(conn, reservationId).orElseThrow();
        }), keys);
    }

    public List<Reservation> myReservations(User user) throws Exception {
        return db.read(conn -> reservations.listActiveByUser(conn, user.getId()));
    }

    /**
     * Chuyển các lượt READY quá hạn nhận sang EXPIRED và nhả bản sao (chạy định kỳ).
     * @return số lượt đã hết hạn
     */
    public int expireOverdueReservations() {
        LocalDate today = LocalDate.now(clock);
        List<Reservation> expired;
        try {
            expired = db.read(conn -> reservations.listExpiredReady(conn, today));
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Không đọc được danh sách đặt trước quá hạn", e);
            return 0;
        }
        int count = 0;
        for (Reservation r : expired) {
            try {
                Boolean done = locks.withLocks(() -> db.inTransaction(conn -> {
                    Optional<Reservation> cur = reservations.findById(conn, r.getId());
                    if (cur.isEmpty() || cur.get().getStatus() != ReservationStatus.READY
                            || !cur.get().getExpireDate().isBefore(today)) {
                        return false; // đã được nhận / hủy trong lúc chờ khóa
                    }
                    reservations.updateStatusIf(conn, r.getId(), ReservationStatus.READY, ReservationStatus.EXPIRED);
                    releaseHeldCopy(conn, r.getCopyId(), r.getBookId());
                    return true;
                }), LockRegistry.copy(r.getCopyId()), LockRegistry.book(r.getBookId()));
                if (done) {
                    count++;
                }
            } catch (Exception e) {
                LOG.log(Level.WARNING, "Không xử lý được đặt trước hết hạn #" + r.getId(), e);
            }
        }
        if (count > 0) {
            LOG.info("Đã hết hạn " + count + " lượt giữ sách quá hạn nhận");
        }
        return count;
    }

    // ----------------------------------------------------------------------
    // Dùng chung với LoanService (người gọi PHẢI đang giữ khóa copy + book và ở trong transaction)
    // ----------------------------------------------------------------------

    /**
     * Giao bản sao vừa rảnh cho người đầu hàng chờ (FIFO).
     * @return lượt đặt trước vừa chuyển sang READY, hoặc empty nếu không ai chờ
     */
    Optional<Reservation> assignToNextInQueue(Connection conn, long copyId, long bookId) throws SQLException {
        Optional<Reservation> next = reservations.firstWaiting(conn, bookId);
        if (next.isPresent()) {
            LocalDate expire = LocalDate.now(clock).plusDays(rules.getReservationHoldDays());
            reservations.markReady(conn, next.get().getId(), copyId, LocalDateTime.now(clock), expire);
        }
        return next;
    }

    /** Bản sao đang RESERVED được nhả: giao cho người kế tiếp, không còn ai thì về AVAILABLE. */
    private void releaseHeldCopy(Connection conn, long copyId, long bookId) throws SQLException {
        if (assignToNextInQueue(conn, copyId, bookId).isEmpty()) {
            copies.updateStatusIf(conn, copyId, CopyStatus.RESERVED, CopyStatus.AVAILABLE);
        }
    }

    private void requireActiveUser(Connection conn, long userId) throws Exception {
        User u = users.findById(conn, userId).orElseThrow(() -> ServiceException.notFound("Không tìm thấy tài khoản.")).user();
        if (!u.isActive()) {
            throw new ServiceException(ErrorCode.FORBIDDEN, "Tài khoản đã bị khóa.");
        }
    }

    private static ServiceException rule(String message) {
        return new ServiceException(ErrorCode.RULE_VIOLATION, message);
    }
}
