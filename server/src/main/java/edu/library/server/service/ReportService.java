package edu.library.server.service;

import edu.library.common.LibraryRules;
import edu.library.common.dto.DashboardStats;
import edu.library.common.dto.OverdueEntry;
import edu.library.common.dto.ReservationQueue;
import edu.library.common.dto.TransactionPreview;
import edu.library.common.model.Book;
import edu.library.common.model.BookCopy;
import edu.library.common.model.CopyStatus;
import edu.library.common.model.Loan;
import edu.library.common.model.Reservation;
import edu.library.common.model.User;
import edu.library.server.dao.BookDao;
import edu.library.server.dao.CopyDao;
import edu.library.server.dao.FineDao;
import edu.library.server.dao.LoanDao;
import edu.library.server.dao.ReservationDao;
import edu.library.server.dao.StatsDao;
import edu.library.server.dao.UserDao;
import edu.library.server.db.Database;

import java.sql.Connection;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Báo cáo cho Thủ thư: Tổng quan, danh sách quá hạn, hàng chờ đặt trước, xem trước giao dịch tại quầy. */
public class ReportService {

    private final Database db;
    private final StatsDao stats;
    private final LoanDao loans;
    private final ReservationDao reservations;
    private final UserDao users;
    private final CopyDao copies;
    private final BookDao books;
    private final FineDao fines;
    private final LibraryRules rules;
    private final Clock clock;

    public ReportService(Database db, StatsDao stats, LoanDao loans, ReservationDao reservations, UserDao users,
                         CopyDao copies, BookDao books, FineDao fines, LibraryRules rules, Clock clock) {
        this.db = db;
        this.stats = stats;
        this.loans = loans;
        this.reservations = reservations;
        this.users = users;
        this.copies = copies;
        this.books = books;
        this.fines = fines;
        this.rules = rules;
        this.clock = clock;
    }

    public DashboardStats dashboard() throws Exception {
        return db.read(conn -> stats.load(conn, LocalDate.now(clock)));
    }

    public List<OverdueEntry> overdue() throws Exception {
        LocalDate today = LocalDate.now(clock);
        return db.read(conn -> {
            List<OverdueEntry> out = new ArrayList<>();
            for (Loan l : loans.listOverdue(conn, today)) {
                User u = users.findById(conn, l.getUserId()).orElseThrow().user();
                long days = l.getOverdueDays(today);
                long fine = rules.calculateFine(days);
                l.setFineAmount(fine);
                out.add(new OverdueEntry(l, u.getDisplayRole(), u.getPhone(), u.getEmail(), days, fine));
            }
            return out;
        });
    }

    /** Hàng chờ đặt trước, nhóm theo đầu sách. */
    public List<ReservationQueue> reservationQueues() throws Exception {
        return db.read(conn -> {
            Map<Long, ReservationQueue> byBook = new LinkedHashMap<>();
            for (Reservation r : reservations.listAllActive(conn)) {
                ReservationQueue q = byBook.get(r.getBookId());
                if (q == null) {
                    Book b = books.findById(conn, r.getBookId()).orElseThrow();
                    q = new ReservationQueue(b.getId(), b.getTitle(), b.getAuthor(), b.getTotalCopies(),
                            copies.countByStatus(conn, b.getId(), CopyStatus.BORROWED));
                    byBook.put(r.getBookId(), q);
                }
                q.getEntries().add(r);
            }
            return new ArrayList<>(byBook.values());
        });
    }

    /**
     * Xem trước giao dịch tại quầy (KHÔNG ghi DB).
     * @param memberRef mã thành viên "TV0003", username, hoặc id (chỉ cần khi cho mượn)
     */
    public TransactionPreview preview(TransactionPreview.Mode mode, String memberRef, String copyCode) throws Exception {
        if (mode == null) {
            throw ServiceException.badRequest("Thiếu loại giao dịch.");
        }
        if (copyCode == null || copyCode.isBlank()) {
            throw ServiceException.badRequest("Vui lòng nhập mã bản sao.");
        }
        LocalDate today = LocalDate.now(clock);
        return db.read(conn -> {
            TransactionPreview p = new TransactionPreview();
            p.setMode(mode);
            BookCopy copy = copies.findByCode(conn, copyCode.trim())
                    .orElseThrow(() -> ServiceException.notFound("Không tìm thấy bản sao " + copyCode.trim() + "."));
            p.setCopy(copy);

            if (mode == TransactionPreview.Mode.RETURN) {
                Loan loan = loans.findActiveByCopy(conn, copy.getId()).orElseThrow(() ->
                        ServiceException.notFound("Bản sao " + copy.getCode() + " không có phiếu mượn đang mở (trạng thái: "
                                + copy.getStatus().getLabel() + ")."));
                User member = users.findById(conn, loan.getUserId()).orElseThrow().user();
                fillMember(conn, p, member);
                p.setLoan(loan);
                p.setOverdueDays(loan.getOverdueDays(today));
                p.setFineAmount(rules.calculateFine(p.getOverdueDays()));
                reservations.firstWaiting(conn, copy.getBookId()).ifPresent(r -> p.setNextReservationName(r.getUserFullName()));
                p.setCanProceed(true);
                return p;
            }

            if (memberRef == null || memberRef.isBlank()) {
                throw ServiceException.badRequest("Vui lòng nhập mã thành viên.");
            }
            User member = findMember(conn, memberRef.trim())
                    .orElseThrow(() -> ServiceException.notFound("Không tìm thấy thành viên “" + memberRef.trim() + "”."));
            fillMember(conn, p, member);
            p.setExpectedDueDate(today.plusDays(rules.getLoanDays()));
            p.setBlockReason(borrowBlockReason(conn, member, copy));
            p.setCanProceed(p.getBlockReason() == null);
            return p;
        });
    }

    private void fillMember(Connection conn, TransactionPreview p, User member) throws Exception {
        member.setActiveLoanCount(loans.countActiveByUser(conn, member.getId()));
        p.setMember(member);
        p.setUnpaidFine(fines.sumUnpaid(conn, member.getId()));
    }

    /** Cùng quy tắc với LoanService (LoanService vẫn kiểm tra lại khi ghi). */
    private String borrowBlockReason(Connection conn, User member, BookCopy copy) throws Exception {
        if (!member.isActive()) {
            return "Tài khoản đã bị khóa.";
        }
        switch (copy.getStatus()) {
            case BORROWED -> {
                return "Bản sao đang được mượn.";
            }
            case DAMAGED -> {
                return "Bản sao đang hỏng.";
            }
            case RESERVED -> {
                Optional<Reservation> held = reservations.findReadyByCopy(conn, copy.getId());
                if (held.isEmpty() || held.get().getUserId() != member.getId()) {
                    return "Bản sao đang được giữ cho " + held.map(Reservation::getUserFullName).orElse("người đặt trước") + ".";
                }
            }
            case AVAILABLE -> { }
        }
        if (member.getActiveLoanCount() >= rules.getMaxActiveLoans()) {
            return "Thành viên đã mượn tối đa " + rules.getMaxActiveLoans() + " sách.";
        }
        if (loans.hasActiveLoanForBook(conn, member.getId(), copy.getBookId())) {
            return "Thành viên đang mượn một bản của sách này.";
        }
        return null;
    }

    /** "TV0003" → id 3; số → id; còn lại → username. */
    private Optional<User> findMember(Connection conn, String ref) throws Exception {
        String r = ref.toUpperCase();
        Optional<UserDao.UserWithHash> found;
        if (r.matches("TV\\d+")) {
            found = users.findById(conn, Long.parseLong(r.substring(2)));
        } else if (r.matches("\\d+")) {
            found = users.findById(conn, Long.parseLong(r));
        } else {
            found = users.findByUsername(conn, ref);
        }
        return found.map(UserDao.UserWithHash::user);
    }

    /** Tìm user theo mã/username (Quầy cho mượn cần userId). */
    public long resolveMemberId(String ref) throws Exception {
        return db.read(conn -> findMember(conn, ref.trim()))
                .orElseThrow(() -> ServiceException.notFound("Không tìm thấy thành viên “" + ref.trim() + "”.")).getId();
    }
}
