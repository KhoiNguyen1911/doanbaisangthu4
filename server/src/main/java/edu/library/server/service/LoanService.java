package edu.library.server.service;

import edu.library.common.LibraryRules;
import edu.library.common.dto.HistoryResult;
import edu.library.common.dto.ReturnResult;
import edu.library.common.model.BookCopy;
import edu.library.common.model.CopyStatus;
import edu.library.common.model.Loan;
import edu.library.common.model.LoanStatus;
import edu.library.common.model.Reservation;
import edu.library.common.model.ReservationStatus;
import edu.library.common.model.User;
import edu.library.common.protocol.ErrorCode;
import edu.library.server.concurrency.LockRegistry;
import edu.library.server.dao.CopyDao;
import edu.library.server.dao.FineDao;
import edu.library.server.dao.LoanDao;
import edu.library.server.dao.ReservationDao;
import edu.library.server.dao.UserDao;
import edu.library.server.db.Database;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Mượn, trả, gia hạn, tính phạt.
 *
 * <h3>Chống mượn trùng một bản sao (xử lý đồng thời)</h3>
 * Mỗi thao tác trên một bản sao:
 * <ol>
 *   <li>Lấy {@code ReentrantLock} riêng của bản sao đó (LockRegistry) – phạm vi khóa nhỏ nhất.</li>
 *   <li>Mở transaction, ĐỌC LẠI trạng thái bản sao trong DB (không tin dữ liệu client gửi lên).</li>
 *   <li>Cập nhật có điều kiện {@code UPDATE ... WHERE status = <trạng thái vừa đọc>}; nếu 0 dòng → xung đột.</li>
 *   <li>COMMIT rồi mới nhả khóa.</li>
 * </ol>
 * Thêm chốt chặn cuối ở DB: unique index "một bản sao chỉ một phiếu mượn đang mở".
 * Client đến sau nhận lỗi CONFLICT: "Bản sao vừa được người khác mượn".
 */
public class LoanService {

    public static final String COPY_TAKEN = "Bản sao vừa được người khác mượn.";

    private final Database db;
    private final LoanDao loans;
    private final CopyDao copies;
    private final ReservationDao reservations;
    private final FineDao fines;
    private final UserDao users;
    private final ReservationService reservationService;
    private final LockRegistry locks;
    private final LibraryRules rules;
    private final Clock clock;

    public LoanService(Database db, LoanDao loans, CopyDao copies, ReservationDao reservations, FineDao fines,
                       UserDao users, ReservationService reservationService, LockRegistry locks,
                       LibraryRules rules, Clock clock) {
        this.db = db;
        this.loans = loans;
        this.copies = copies;
        this.reservations = reservations;
        this.fines = fines;
        this.users = users;
        this.reservationService = reservationService;
        this.locks = locks;
        this.rules = rules;
        this.clock = clock;
    }

    // ======================================================================
    // MƯỢN
    // ======================================================================

    /**
     * Mượn sách.
     * @param targetUserId người mượn – chỉ Thủ thư được chỉ định (mượn hộ tại quầy); null = chính mình
     * @param copyId       mượn đúng bản sao này (lỗi CONFLICT nếu vừa bị người khác mượn)
     * @param bookId       hoặc: mượn một bản bất kỳ còn sẵn của đầu sách (ưu tiên bản đang giữ cho mình)
     */
    public Loan borrow(User actor, Long targetUserId, Long copyId, Long bookId) throws Exception {
        long userId = resolveTarget(actor, targetUserId);
        if (copyId != null && copyId > 0) {
            return borrowCopy(userId, copyId);
        }
        if (bookId == null || bookId <= 0) {
            throw ServiceException.badRequest("Thiếu mã sách hoặc mã bản sao.");
        }
        // 1) Có bản sao đang được giữ cho mình → nhận bản đó
        Optional<Reservation> mine = db.read(conn -> reservations.findActive(conn, userId, bookId));
        if (mine.isPresent() && mine.get().getStatus() == ReservationStatus.READY) {
            return borrowCopy(userId, mine.get().getCopyId());
        }
        // 2) Thử lần lượt các bản còn sẵn; bản nào vừa bị người khác lấy thì thử bản kế tiếp
        List<Long> candidates = db.read(conn -> copies.listIdsByStatus(conn, bookId, CopyStatus.AVAILABLE));
        if (candidates.isEmpty()) {
            throw rule("Sách hiện đã hết bản có sẵn. Bạn có thể đặt trước.");
        }
        for (long id : candidates) {
            try {
                return borrowCopy(userId, id);
            } catch (ServiceException e) {
                if (e.getCode() != ErrorCode.CONFLICT) {
                    throw e;
                }
            }
        }
        throw new ServiceException(ErrorCode.CONFLICT, COPY_TAKEN + " Sách đã hết bản có sẵn.");
    }

    /** Mượn theo mã bản sao (Quầy Mượn/Trả quét mã TV-xxxxxx). */
    public Loan borrowByCode(User actor, Long targetUserId, String copyCode) throws Exception {
        if (copyCode == null || copyCode.isBlank()) {
            throw ServiceException.badRequest("Thiếu mã bản sao.");
        }
        BookCopy c = db.read(conn -> copies.findByCode(conn, copyCode.trim()))
                .orElseThrow(() -> ServiceException.notFound("Không tìm thấy bản sao " + copyCode.trim() + "."));
        return borrow(actor, targetUserId, c.getId(), null);
    }

    private Loan borrowCopy(long userId, long copyId) throws Exception {
        return locks.withLocks(() -> db.inTransaction(conn -> {
            User user = users.findById(conn, userId)
                    .orElseThrow(() -> ServiceException.notFound("Không tìm thấy thành viên.")).user();
            if (!user.isActive()) {
                throw new ServiceException(ErrorCode.FORBIDDEN, "Tài khoản " + user.getFullName() + " đã bị khóa.");
            }
            // Đọc lại trạng thái MỚI NHẤT trong lúc giữ khóa
            BookCopy copy = copies.findById(conn, copyId)
                    .orElseThrow(() -> ServiceException.notFound("Không tìm thấy bản sao."));
            Reservation heldForUser = null;
            switch (copy.getStatus()) {
                case BORROWED -> throw new ServiceException(ErrorCode.CONFLICT, COPY_TAKEN);
                case DAMAGED -> throw rule("Bản sao " + copy.getCode() + " đang hỏng, không thể cho mượn.");
                case RESERVED -> {
                    heldForUser = reservations.findReadyByCopy(conn, copyId)
                            .filter(r -> r.getUserId() == userId)
                            .orElseThrow(() -> rule("Bản sao " + copy.getCode() + " đang được giữ cho người đặt trước."));
                }
                case AVAILABLE -> { }
            }
            int max = rules.getMaxActiveLoans();
            if (loans.countActiveByUser(conn, userId) >= max) {
                throw rule("Đã đạt giới hạn " + max + " sách đang mượn. Vui lòng trả bớt sách trước.");
            }
            if (loans.hasActiveLoanForBook(conn, userId, copy.getBookId())) {
                throw rule("Bạn đang mượn một bản của sách này rồi.");
            }
            // Ghi có điều kiện: chỉ thành công nếu trạng thái vẫn đúng như vừa đọc
            if (copies.updateStatusIf(conn, copyId, copy.getStatus(), CopyStatus.BORROWED) != 1) {
                throw new ServiceException(ErrorCode.CONFLICT, COPY_TAKEN);
            }
            // Hoàn tất đặt trước (đang giữ cho mình, hoặc đang xếp hàng mà mượn được bản khác)
            Optional<Reservation> active = heldForUser != null ? Optional.of(heldForUser)
                    : reservations.findActive(conn, userId, copy.getBookId());
            if (active.isPresent()) {
                reservations.updateStatusIf(conn, active.get().getId(), active.get().getStatus(), ReservationStatus.FULFILLED);
            }
            LocalDate today = LocalDate.now(clock);
            long loanId = loans.insert(conn, userId, copyId, today, today.plusDays(rules.getLoanDays()));
            return loans.findById(conn, loanId).orElseThrow();
        }), LockRegistry.copy(copyId));
    }

    // ======================================================================
    // TRẢ
    // ======================================================================

    /**
     * Trả sách theo loanId hoặc mã bản sao. Tính phạt nếu trễ; giao bản sao cho người đầu hàng chờ.
     * @param finePaid Thủ thư xác nhận đã thu tiền phạt tại quầy
     * @param damaged  sách bị hỏng khi trả → bản sao chuyển DAMAGED
     */
    public ReturnResult returnBook(User actor, Long loanId, String copyCode, boolean finePaid, boolean damaged) throws Exception {
        Loan loan = db.read(conn -> {
            if (loanId != null && loanId > 0) {
                return loans.findById(conn, loanId);
            }
            if (copyCode != null && !copyCode.isBlank()) {
                Optional<BookCopy> c = copies.findByCode(conn, copyCode.trim());
                return c.isEmpty() ? Optional.<Loan>empty() : loans.findActiveByCopy(conn, c.get().getId());
            }
            throw ServiceException.badRequest("Thiếu mã phiếu mượn hoặc mã bản sao.");
        }).orElseThrow(() -> ServiceException.notFound("Không tìm thấy phiếu mượn đang mở."));

        if (!actor.isLibrarian() && loan.getUserId() != actor.getId()) {
            throw new ServiceException(ErrorCode.FORBIDDEN, "Bạn chỉ có thể trả sách của chính mình.");
        }
        boolean paid = finePaid && actor.isLibrarian();
        boolean markDamaged = damaged && actor.isLibrarian();

        return locks.withLocks(() -> db.inTransaction(conn -> {
            Loan cur = loans.findById(conn, loan.getId()).orElseThrow();
            if (cur.getStatus() != LoanStatus.BORROWED) {
                throw new ServiceException(ErrorCode.CONFLICT, "Phiếu mượn này đã được trả trước đó.");
            }
            LocalDate today = LocalDate.now(clock);
            long overdueDays = cur.getOverdueDays(today);
            long fine = rules.calculateFine(overdueDays);
            if (loans.markReturned(conn, cur.getId(), today) != 1) {
                throw new ServiceException(ErrorCode.CONFLICT, "Phiếu mượn này đã được trả trước đó.");
            }
            if (fine > 0) {
                fines.insert(conn, cur.getId(), cur.getUserId(), fine, overdueDays, paid, LocalDateTime.now(clock));
            }
            String reservedFor = null;
            CopyStatus newStatus;
            if (markDamaged) {
                newStatus = CopyStatus.DAMAGED;
            } else {
                Optional<Reservation> next = reservationService.assignToNextInQueue(conn, cur.getCopyId(), cur.getBookId());
                newStatus = next.isPresent() ? CopyStatus.RESERVED : CopyStatus.AVAILABLE;
                reservedFor = next.map(Reservation::getUserFullName).orElse(null);
            }
            if (copies.updateStatusIf(conn, cur.getCopyId(), CopyStatus.BORROWED, newStatus) != 1) {
                throw new ServiceException(ErrorCode.CONFLICT, "Trạng thái bản sao vừa thay đổi. Vui lòng thử lại.");
            }
            Loan returned = loans.findById(conn, cur.getId()).orElseThrow();
            return new ReturnResult(returned, overdueDays, fine, fine > 0 && paid, reservedFor);
        }), LockRegistry.copy(loan.getCopyId()), LockRegistry.book(loan.getBookId()));
    }

    // ======================================================================
    // GIA HẠN
    // ======================================================================

    public Loan renew(User actor, long loanId) throws Exception {
        Loan loan = db.read(conn -> loans.findById(conn, loanId))
                .orElseThrow(() -> ServiceException.notFound("Không tìm thấy phiếu mượn."));
        if (!actor.isLibrarian() && loan.getUserId() != actor.getId()) {
            throw new ServiceException(ErrorCode.FORBIDDEN, "Bạn chỉ có thể gia hạn sách của chính mình.");
        }
        return locks.withLocks(() -> db.inTransaction(conn -> {
            Loan cur = loans.findById(conn, loanId).orElseThrow();
            if (cur.getStatus() != LoanStatus.BORROWED) {
                throw rule("Sách đã được trả, không thể gia hạn.");
            }
            int max = rules.getMaxRenewals();
            if (cur.getRenewCount() >= max) {
                throw rule("Sách đã được gia hạn tối đa " + max + " lần.");
            }
            LocalDate today = LocalDate.now(clock);
            if (cur.isOverdue(today)) {
                throw rule("Sách đã quá hạn " + cur.getOverdueDays(today) + " ngày, không thể gia hạn. Vui lòng trả sách.");
            }
            if (reservations.countWaiting(conn, cur.getBookId()) > 0) {
                throw rule("Đang có người chờ đặt trước sách này nên không thể gia hạn.");
            }
            LocalDate newDue = cur.getDueDate().plusDays(rules.getRenewDays());
            if (loans.renew(conn, loanId, newDue, cur.getRenewCount()) != 1) {
                throw new ServiceException(ErrorCode.CONFLICT, "Phiếu mượn vừa được cập nhật. Vui lòng thử lại.");
            }
            return loans.findById(conn, loanId).orElseThrow();
        }), LockRegistry.copy(loan.getCopyId()));
    }

    // ======================================================================
    // TRA CỨU
    // ======================================================================

    /** Sách đang mượn của user, kèm tiền phạt tạm tính nếu quá hạn. */
    public List<Loan> myLoans(User user) throws Exception {
        List<Loan> list = db.read(conn -> loans.listActiveByUser(conn, user.getId()));
        LocalDate today = LocalDate.now(clock);
        list.forEach(l -> l.setFineAmount(rules.calculateFine(l.getOverdueDays(today))));
        return list;
    }

    /** Lịch sử mượn trả trong {@code months} tháng gần đây (≤ 0 = tất cả) + tổng hợp tiền phạt. */
    public HistoryResult history(User user, int months) throws Exception {
        LocalDate today = LocalDate.now(clock);
        LocalDate since = months > 0 ? today.minusMonths(months) : null;
        return db.read(conn -> {
            List<Loan> list = loans.listByUserSince(conn, user.getId(), since);
            long total = 0;
            int late = 0;
            for (Loan l : list) {
                if (l.getStatus() == LoanStatus.BORROWED) {
                    l.setFineAmount(rules.calculateFine(l.getOverdueDays(today))); // tạm tính
                } else {
                    total += l.getFineAmount();
                }
                if (l.getOverdueDays(today) > 0) {
                    late++;
                }
            }
            return new HistoryResult(list, list.size(), late, total, fines.sumUnpaid(conn, user.getId()));
        });
    }

    private static long resolveTarget(User actor, Long targetUserId) throws ServiceException {
        if (targetUserId == null || targetUserId <= 0 || targetUserId == actor.getId()) {
            return actor.getId();
        }
        if (!actor.isLibrarian()) {
            throw new ServiceException(ErrorCode.FORBIDDEN, "Bạn chỉ có thể mượn sách cho chính mình.");
        }
        return targetUserId;
    }

    private static ServiceException rule(String message) {
        return new ServiceException(ErrorCode.RULE_VIOLATION, message);
    }
}
