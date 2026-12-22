package edu.library.server.service;

import edu.library.common.LibraryRules;
import edu.library.common.dto.HistoryResult;
import edu.library.common.dto.ReturnResult;
import edu.library.common.model.CopyStatus;
import edu.library.common.model.Loan;
import edu.library.common.model.LoanStatus;
import edu.library.common.model.Reservation;
import edu.library.common.model.ReservationStatus;
import edu.library.common.model.User;
import edu.library.common.protocol.ErrorCode;
import edu.library.server.ServerBootstrap;
import edu.library.server.TestSupport;
import edu.library.server.config.ServerConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** Nghiệp vụ mượn/trả/gia hạn/đặt trước/phạt trên DB mẫu (gọi trực tiếp service). */
class LoanFlowTest {

    private ServerBootstrap app;
    private LoanService loans;
    private ReservationService reservations;
    private final LocalDate today = LocalDate.now();

    @BeforeEach
    void setUp() throws Exception {
        app = create(Clock.systemDefaultZone(), true);
        loans = app.getLoanService();
        reservations = app.getReservationService();
    }

    @org.junit.jupiter.api.AfterEach
    void tearDown() {
        app.shutdown();
    }

    /** @param fresh true = xóa và tạo lại CSDL kiểm thử */
    private ServerBootstrap create(Clock clock, boolean fresh) throws Exception {
        return ServerBootstrap.create(fresh ? TestSupport.freshTestConfig(8) : TestSupport.testConfig(8), clock);
    }

    private User user(String username) throws Exception {
        return app.getAuthService().login(username, "123456", null).getUser();
    }

    private ServiceException fails(ErrorCode code, Executable e) {
        ServiceException ex = assertThrows(ServiceException.class, e::run);
        assertEquals(code, ex.getCode(), ex.getMessage());
        return ex;
    }

    interface Executable {
        void run() throws Exception;
    }

    private CopyStatus copyStatus(long copyId) throws Exception {
        return app.getDatabase().read(c -> scalar(c, "SELECT status FROM book_copies WHERE id = " + copyId))
                .equals("AVAILABLE") ? CopyStatus.AVAILABLE
                : CopyStatus.valueOf(app.getDatabase().read(c -> scalar(c, "SELECT status FROM book_copies WHERE id = " + copyId)));
    }

    private static String scalar(Connection c, String sql) throws Exception {
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getString(1);
        }
    }

    // ------------------------------------------------------------------ MƯỢN

    @Test
    void borrowRespectsMaxLoansAndSameBookRule() throws Exception {
        User minhAnh = user("nguyenminhanh"); // đang mượn 3 cuốn
        Loan l = loans.borrow(minhAnh, null, null, 9L); // Truyện Kiều
        assertEquals(LoanStatus.BORROWED, l.getStatus());
        assertEquals(today.plusDays(14), l.getDueDate());
        assertEquals("Truyện Kiều", l.getBookTitle());

        assertTrue(fails(ErrorCode.RULE_VIOLATION, () -> loans.borrow(minhAnh, null, null, 9L))
                .getMessage().contains("đang mượn"));
        loans.borrow(minhAnh, null, null, 12L); // cuốn thứ 5
        assertTrue(fails(ErrorCode.RULE_VIOLATION, () -> loans.borrow(minhAnh, null, null, 14L))
                .getMessage().contains("giới hạn 5"));
    }

    @Test
    void borrowTakenOrDamagedOrHeldCopyFails() throws Exception {
        User huy = user("dogiahuy");
        ServiceException taken = fails(ErrorCode.CONFLICT, () -> loans.borrow(huy, null, 1L, null));
        assertEquals(LoanService.COPY_TAKEN, taken.getMessage());
        fails(ErrorCode.RULE_VIOLATION, () -> loans.borrow(huy, null, 41L, null)); // hỏng
        assertTrue(fails(ErrorCode.RULE_VIOLATION, () -> loans.borrow(huy, null, 6L, null)) // giữ cho Minh Anh
                .getMessage().contains("đang được giữ"));
        fails(ErrorCode.RULE_VIOLATION, () -> loans.borrow(huy, null, null, 6L)); // Đắc nhân tâm hết bản
    }

    @Test
    void memberCanCollectHeldCopy() throws Exception {
        User minhAnh = user("nguyenminhanh");
        Loan l = loans.borrow(minhAnh, null, null, 2L); // Dế Mèn đang giữ bản TV-000006
        assertEquals("TV-000006", l.getCopyCode());
        assertEquals(CopyStatus.BORROWED, copyStatus(6));
        assertTrue(reservations.myReservations(minhAnh).stream().noneMatch(r -> r.getBookId() == 2));
    }

    @Test
    void onlyLibrarianCanBorrowForOthers() throws Exception {
        User huy = user("dogiahuy");
        fails(ErrorCode.FORBIDDEN, () -> loans.borrow(huy, 3L, 38L, null));
        Loan l = loans.borrowByCode(user("thuthu.lan"), 8L, "tv-000038");
        assertEquals(8, l.getUserId());
    }

    // ------------------------------------------------------------------ TRẢ

    @Test
    void returnCalculatesFineAndServesQueueFifo() throws Exception {
        User librarian = user("thuthu.lan");
        // Hoàng Minh Đức trả Đắc nhân tâm (TV-000020) trễ 2 ngày, thủ thư thu tiền tại quầy
        ReturnResult r = loans.returnBook(librarian, null, "TV-000020", true, false);
        assertEquals(2, r.getOverdueDays());
        assertEquals(10_000, r.getFineAmount());
        assertTrue(r.isFinePaid());
        assertEquals("Lê Hải Yến", r.getReservedForName()); // người đặt đầu tiên
        assertEquals(CopyStatus.RESERVED, copyStatus(20));

        Reservation minhAnhQueue = reservations.myReservations(user("nguyenminhanh")).stream()
                .filter(x -> x.getBookId() == 6).findFirst().orElseThrow();
        assertEquals(1, minhAnhQueue.getQueuePosition()); // tiến lên đầu hàng

        fails(ErrorCode.CONFLICT, () -> loans.returnBook(librarian, r.getLoan().getId(), null, false, false));
    }

    @Test
    void memberReturnsOnlyOwnLoans() throws Exception {
        User minhAnh = user("nguyenminhanh");
        fails(ErrorCode.FORBIDDEN, () -> loans.returnBook(minhAnh, 4L, null, false, false));
        ReturnResult r = loans.returnBook(minhAnh, 1L, null, true, true); // thành viên không tự đánh dấu đã trả tiền/hỏng
        assertEquals(15_000, r.getFineAmount());
        assertFalse(r.isFinePaid());
        assertEquals(CopyStatus.AVAILABLE, copyStatus(1));
    }

    @Test
    void librarianCanMarkDamagedOnReturn() throws Exception {
        loans.returnBook(user("thuthu.lan"), 11L, null, false, true);
        assertEquals(CopyStatus.DAMAGED, copyStatus(35));
    }

    // ------------------------------------------------------------------ GIA HẠN

    @Test
    void renewRules() throws Exception {
        User minhAnh = user("nguyenminhanh");
        Loan l = loans.renew(minhAnh, 2L);
        assertEquals(today.plusDays(2 + 14), l.getDueDate());
        assertEquals(1, l.getRenewCount());
        loans.renew(minhAnh, 2L);
        assertTrue(fails(ErrorCode.RULE_VIOLATION, () -> loans.renew(minhAnh, 2L)).getMessage().contains("tối đa 2"));
        assertTrue(fails(ErrorCode.RULE_VIOLATION, () -> loans.renew(minhAnh, 1L)).getMessage().contains("quá hạn"));
        fails(ErrorCode.FORBIDDEN, () -> loans.renew(minhAnh, 9L));
        assertTrue(fails(ErrorCode.RULE_VIOLATION, () -> loans.renew(user("lehoangnam"), 9L))
                .getMessage().contains("chờ đặt trước"));
    }

    // ------------------------------------------------------------------ ĐẶT TRƯỚC

    @Test
    void reserveAndCancel() throws Exception {
        User minhAnh = user("nguyenminhanh");
        assertTrue(fails(ErrorCode.RULE_VIOLATION, () -> reservations.reserve(minhAnh, 3L))
                .getMessage().contains("còn bản có sẵn"));

        User huy = user("nguyenthanhha"); // chưa mượn / chưa đặt Đắc nhân tâm
        Reservation r = reservations.reserve(huy, 6L);
        assertEquals(ReservationStatus.WAITING, r.getStatus());
        assertEquals(4, r.getQueuePosition());
        assertEquals(4, r.getQueueSize());
        fails(ErrorCode.RULE_VIOLATION, () -> reservations.reserve(huy, 6L));
        fails(ErrorCode.FORBIDDEN, () -> reservations.cancel(minhAnh, r.getId()));
        assertEquals(ReservationStatus.CANCELLED, reservations.cancel(huy, r.getId()).getStatus());

        // Hủy lượt READY → bản sao được nhả (không ai chờ Dế Mèn → về Có sẵn)
        assertEquals(ReservationStatus.CANCELLED, reservations.cancel(minhAnh, 1L).getStatus());
        assertEquals(CopyStatus.AVAILABLE, copyStatus(6));
    }

    @Test
    void expiredReadyReservationReleasesCopy() throws Exception {
        // "Hôm nay" + 5 ngày: lượt giữ Dế Mèn (hạn +2 ngày) đã quá hạn
        ServerBootstrap future = create(Clock.offset(Clock.systemDefaultZone(), Duration.ofDays(5)), false);
        // Job nền cũng chạy khi khởi động; gọi thêm lần nữa phải an toàn (kiểm tra lại dưới khóa)
        try {
            future.getReservationService().expireOverdueReservations();
            future.getReservationService().expireOverdueReservations();
            String status = future.getDatabase().read(c -> scalar(c, "SELECT status FROM reservations WHERE id = 1"));
            assertEquals("EXPIRED", status);
            assertEquals("AVAILABLE", future.getDatabase().read(c -> scalar(c, "SELECT status FROM book_copies WHERE id = 6")));
        } finally {
            future.shutdown();
        }
    }

    // ------------------------------------------------------------------ LỊCH SỬ

    @Test
    void historyAndFines() throws Exception {
        HistoryResult h = loans.history(user("nguyenminhanh"), 3);
        assertEquals(6, h.getTotalLoans());
        assertEquals(35_000, h.getTotalFine());
        assertEquals(20_000, h.getUnpaidFine());
        assertEquals(3, h.getLateReturns()); // 2 lần trả trễ + 1 cuốn đang quá hạn

        List<Loan> active = loans.myLoans(user("nguyenminhanh"));
        assertEquals(3, active.size());
        assertEquals(15_000, active.get(0).getFineAmount()); // quá hạn 3 ngày, tạm tính
    }

    // ------------------------------------------------------------------ ĐỒNG THỜI

    @Test
    void manyThreadsBorrowSameCopyOnlyOneWins() throws Exception {
        String[] members = {"nguyenminhanh", "lehoangnam", "phamgiahan", "nguyenthanhha",
                "dogiahuy", "lethutrang", "hoangminhduc", "lehaiyen"};
        List<User> users = new ArrayList<>();
        for (String m : members) {
            users.add(user(m));
        }
        int threads = 40;
        CyclicBarrier barrier = new CyclicBarrier(threads);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        AtomicInteger success = new AtomicInteger();
        ConcurrentLinkedQueue<String> errors = new ConcurrentLinkedQueue<>();
        List<Future<?>> fs = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            User u = users.get(i % users.size());
            fs.add(pool.submit(() -> {
                barrier.await(); // tất cả bắt đầu cùng lúc
                try {
                    loans.borrow(u, null, 38L, null); // cùng bản sao TV-000038
                    success.incrementAndGet();
                } catch (ServiceException e) {
                    errors.add(e.getCode() + ": " + e.getMessage());
                }
                return null;
            }));
        }
        for (Future<?> f : fs) {
            f.get();
        }
        pool.shutdown();
        assertEquals(1, success.get());
        assertEquals(threads - 1, errors.size());
        assertTrue(errors.stream().allMatch(e -> e.equals("CONFLICT: " + LoanService.COPY_TAKEN)), errors.toString());
        assertEquals("1", app.getDatabase().read(c ->
                scalar(c, "SELECT COUNT(*) FROM loans WHERE copy_id = 38 AND status = 'BORROWED'")));
    }
}
