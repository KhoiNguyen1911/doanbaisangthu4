package edu.library.server.service;

import edu.library.common.LibraryRules;
import edu.library.common.dto.DashboardStats;
import edu.library.common.dto.OverdueEntry;
import edu.library.common.dto.ReservationQueue;
import edu.library.common.dto.TransactionPreview;
import edu.library.common.dto.UserPage;
import edu.library.common.model.Book;
import edu.library.common.model.BookCopy;
import edu.library.common.model.CopyStatus;
import edu.library.common.model.MemberType;
import edu.library.common.model.ReservationStatus;
import edu.library.common.model.Role;
import edu.library.common.model.User;
import edu.library.common.model.UserStatus;
import edu.library.common.protocol.ErrorCode;
import edu.library.server.ServerBootstrap;
import edu.library.server.TestSupport;
import edu.library.server.config.ServerConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Nghiệp vụ của Thủ thư: tài khoản, sách/bản sao, báo cáo, xem trước giao dịch tại quầy. */
class AdminFlowTest {

    private ServerBootstrap app;
    private UserAdminService users;
    private CatalogService catalog;
    private ReportService reports;
    private User librarian;

    @BeforeEach
    void setUp() throws Exception {
        app = ServerBootstrap.create(TestSupport.freshTestConfig(8));
        users = app.getUserAdminService();
        catalog = app.getCatalogService();
        reports = app.getReportService();
        librarian = app.getAuthService().login("thuthu.lan", "123456", null).getUser();
    }

    @AfterEach
    void tearDown() {
        app.shutdown();
    }

    interface Executable {
        void run() throws Exception;
    }

    private ServiceException fails(ErrorCode code, Executable e) {
        ServiceException ex = assertThrows(ServiceException.class, e::run);
        assertEquals(code, ex.getCode(), ex.getMessage());
        return ex;
    }

    private static User newStudent(String username) {
        User u = new User();
        u.setUsername(username);
        u.setFullName("Trần Văn Test");
        u.setRole(Role.MEMBER);
        u.setMemberType(MemberType.STUDENT);
        u.setClassName("10A1");
        return u;
    }

    // ------------------------------------------------------------------ TÀI KHOẢN

    @Test
    void listUsersWithFilters() throws Exception {
        UserPage all = users.list(null, null, null, 1, 5);
        assertEquals(11, all.getTotal());
        assertEquals(5, all.getItems().size());
        assertEquals(3, all.getTotalPages());
        assertEquals(2, users.list(null, "LIBRARIAN", null, 1, 10).getTotal());
        assertEquals(2, users.list(null, "TEACHER", null, 1, 10).getTotal());
        assertEquals(1, users.list(null, null, "LOCKED", 1, 10).getTotal());
        UserPage minh = users.list("minh anh", null, null, 1, 10);
        assertEquals(1, minh.getTotal());
        assertEquals(3, minh.getItems().get(0).getActiveLoanCount());
        assertEquals(1, users.list("TV0003", null, null, 1, 10).getTotal());
    }

    @Test
    void createUpdateLockDeleteUser() throws Exception {
        User created = users.create(newStudent("test.user"), "matkhau1");
        assertTrue(created.getId() > 0);
        assertTrue(app.getAuthService().login("test.user", "matkhau1", null).getToken().length() > 20);

        fails(ErrorCode.CONFLICT, () -> users.create(newStudent("test.user"), "matkhau1"));
        fails(ErrorCode.BAD_REQUEST, () -> users.create(newStudent("Có Dấu"), "matkhau1"));
        fails(ErrorCode.BAD_REQUEST, () -> users.create(newStudent("ngan"), "123"));

        // Khóa → đăng nhập bị từ chối, phiên cũ bị hủy
        String token = app.getAuthService().login("test.user", "matkhau1", null).getToken();
        created.setStatus(UserStatus.LOCKED);
        assertEquals(UserStatus.LOCKED, users.update(librarian, created, null).getStatus());
        assertTrue(app.getSessions().validate(token).isEmpty());
        fails(ErrorCode.FORBIDDEN, () -> app.getAuthService().login("test.user", "matkhau1", null));

        users.delete(librarian, created.getId()); // chưa có lịch sử → xóa được
        fails(ErrorCode.NOT_FOUND, () -> users.get(created.getId()));
    }

    @Test
    void protectiveRules() throws Exception {
        assertTrue(fails(ErrorCode.RULE_VIOLATION, () -> users.delete(librarian, 3))
                .getMessage().contains("khóa tài khoản"));
        fails(ErrorCode.RULE_VIOLATION, () -> users.delete(librarian, librarian.getId()));
        librarian.setStatus(UserStatus.LOCKED);
        fails(ErrorCode.RULE_VIOLATION, () -> users.update(librarian, librarian, null));
    }

    // ------------------------------------------------------------------ SÁCH & BẢN SAO

    @Test
    void bookCrud() throws Exception {
        Book b = new Book(0, "Sách thử nghiệm", "Tác giả A", "Tin học", 2024);
        Book created = catalog.createBook(b);
        created.setTitle("Sách thử nghiệm 2");
        assertEquals("Sách thử nghiệm 2", catalog.updateBook(created).getTitle());
        fails(ErrorCode.BAD_REQUEST, () -> catalog.createBook(new Book(0, "", "x", "y", 2020)));
        catalog.deleteBook(created.getId());
        fails(ErrorCode.NOT_FOUND, () -> catalog.getBook(created.getId()));

        assertTrue(fails(ErrorCode.RULE_VIOLATION, () -> catalog.deleteBook(6))
                .getMessage().contains("đang có bản sao được mượn"));
        assertTrue(fails(ErrorCode.RULE_VIOLATION, () -> catalog.deleteBook(9)).getMessage().contains("lịch sử"));
    }

    @Test
    void newCopyGoesToReservationQueue() throws Exception {
        BookCopy c = catalog.createCopy(6, null, "Kệ B2", null); // Đắc nhân tâm có 3 người chờ
        assertEquals("TV-000046", c.getCode());
        assertEquals(CopyStatus.RESERVED, c.getStatus());
        var queue = reports.reservationQueues().stream().filter(q -> q.getBookId() == 6).findFirst().orElseThrow();
        assertEquals(ReservationStatus.READY, queue.getEntries().get(0).getStatus());
        assertEquals("Lê Hải Yến", queue.getEntries().get(0).getUserFullName());

        fails(ErrorCode.CONFLICT, () -> catalog.createCopy(1, "TV-000001", null, null));
    }

    @Test
    void copyStatusTransitionsAndDelete() throws Exception {
        assertEquals(CopyStatus.DAMAGED, catalog.updateCopy(3, "Kệ A1", "Ố vàng", CopyStatus.DAMAGED).getStatus());
        assertEquals(CopyStatus.AVAILABLE, catalog.updateCopy(3, "Kệ A1", null, CopyStatus.AVAILABLE).getStatus());
        fails(ErrorCode.RULE_VIOLATION, () -> catalog.updateCopy(1, null, null, CopyStatus.DAMAGED)); // đang mượn
        fails(ErrorCode.RULE_VIOLATION, () -> catalog.deleteCopy(1));
        fails(ErrorCode.RULE_VIOLATION, () -> catalog.deleteCopy(5)); // đã có lịch sử
        BookCopy fresh = catalog.createCopy(12, "TV-NEW-01", "Kệ E1", null);
        catalog.deleteCopy(fresh.getId());
    }

    // ------------------------------------------------------------------ BÁO CÁO

    @Test
    void dashboardOverdueAndQueues() throws Exception {
        DashboardStats s = reports.dashboard();
        assertEquals(15, s.totalBooks);
        assertEquals(45, s.totalCopies);
        assertEquals(11, s.borrowedCopies);
        assertEquals(4, s.overdueLoans);
        assertEquals(1, s.readyReservations);
        assertEquals(7, s.loansLast7Days.size());
        assertFalse(s.topBooksThisMonth.isEmpty());

        List<OverdueEntry> overdue = reports.overdue();
        assertEquals(4, overdue.size());
        assertEquals("Phạm Gia Hân", overdue.get(0).getLoan().getUserFullName());
        assertEquals(8, overdue.get(0).getOverdueDays());
        assertEquals(40_000, overdue.get(0).getFineAmount());

        List<ReservationQueue> queues = reports.reservationQueues();
        assertEquals(3, queues.size());
        ReservationQueue dnt = queues.stream().filter(q -> q.getBookId() == 6).findFirst().orElseThrow();
        assertEquals(3, dnt.getWaitingCount());
        assertEquals(3, dnt.getBorrowedCopies());
    }

    @Test
    void counterPreview() throws Exception {
        TransactionPreview ok = reports.preview(TransactionPreview.Mode.BORROW, "TV0005", "tv-000003");
        assertTrue(ok.isCanProceed());
        assertEquals("Phạm Gia Hân", ok.getMember().getFullName());
        assertNotNull(ok.getExpectedDueDate());

        TransactionPreview busy = reports.preview(TransactionPreview.Mode.BORROW, "nguyenminhanh", "TV-000038");
        assertTrue(busy.isCanProceed());
        TransactionPreview taken = reports.preview(TransactionPreview.Mode.BORROW, "dogiahuy", "TV-000001");
        assertFalse(taken.isCanProceed());
        assertEquals("Bản sao đang được mượn.", taken.getBlockReason());
        TransactionPreview held = reports.preview(TransactionPreview.Mode.BORROW, "dogiahuy", "TV-000006");
        assertTrue(held.getBlockReason().contains("Nguyễn Minh Anh"));

        TransactionPreview ret = reports.preview(TransactionPreview.Mode.RETURN, null, "TV-000020");
        assertEquals("Hoàng Minh Đức", ret.getMember().getFullName());
        assertEquals(2, ret.getOverdueDays());
        assertEquals(10_000, ret.getFineAmount());
        assertEquals("Lê Hải Yến", ret.getNextReservationName());

        fails(ErrorCode.NOT_FOUND, () -> reports.preview(TransactionPreview.Mode.RETURN, null, "TV-000003"));
        fails(ErrorCode.NOT_FOUND, () -> reports.preview(TransactionPreview.Mode.BORROW, "TV9999", "TV-000003"));
    }
}
