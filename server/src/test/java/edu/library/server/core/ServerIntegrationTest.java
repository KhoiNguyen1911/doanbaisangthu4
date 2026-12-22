package edu.library.server.core;

import edu.library.common.LibraryRules;
import edu.library.common.dto.BookDetailResult;
import edu.library.common.dto.BookSearchResult;
import edu.library.common.dto.LoginResult;
import edu.library.common.model.CopyStatus;
import edu.library.common.model.ReservationStatus;
import edu.library.common.protocol.Command;
import edu.library.common.protocol.ErrorCode;
import edu.library.common.protocol.Response;
import edu.library.server.ServerBootstrap;
import edu.library.server.TestSupport;
import edu.library.server.config.ServerConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static edu.library.server.core.TestClient.json;
import static org.junit.jupiter.api.Assertions.*;

/** Test end-to-end: server thật trên cổng ngẫu nhiên + DB SQLite tạm + client socket. */
class ServerIntegrationTest {

    private ServerBootstrap app;
    private int port;

    @BeforeEach
    void startServer() throws Exception {
        app = startWithPool(64, true);
        port = app.getServer().getPort();
    }

    /** @param fresh true = xóa và tạo lại CSDL kiểm thử */
    private ServerBootstrap startWithPool(int poolSize, boolean fresh) throws Exception {
        ServerBootstrap b = ServerBootstrap.create(fresh ? TestSupport.freshTestConfig(poolSize) : TestSupport.testConfig(poolSize));
        b.getServer().start(0);
        return b;
    }

    @AfterEach
    void stopServer() {
        app.shutdown();
    }

    @Test
    void pingWithoutLogin() throws Exception {
        try (TestClient c = new TestClient(port)) {
            Response res = c.send(Command.PING, null);
            assertTrue(res.isOk());
            assertEquals("pong", res.getMessage());
        }
    }

    @Test
    void loginSuccessReturnsTokenUserAndRules() throws Exception {
        try (TestClient c = new TestClient(port)) {
            Response res = c.login("nguyenminhanh", "123456");
            assertTrue(res.isOk(), res.getMessage());
            LoginResult lr = res.dataAs(LoginResult.class);
            assertNotNull(lr.getToken());
            assertEquals("Nguyễn Minh Anh", lr.getUser().getFullName());
            assertEquals("Học sinh · 12A1", lr.getUser().getDisplayRole());
            assertEquals(5, lr.getRules().getMaxActiveLoans());
            // JSON gửi đi không được chứa hash mật khẩu
            assertFalse(res.getData().toString().contains("$2a$"));
        }
    }

    @Test
    void loginFailures() throws Exception {
        try (TestClient c = new TestClient(port)) {
            assertEquals(ErrorCode.UNAUTHORIZED, c.login("nguyenminhanh", "sai-mat-khau").getCode());
            assertEquals(ErrorCode.UNAUTHORIZED, c.login("khongtontai", "123456").getCode());
            assertEquals(ErrorCode.BAD_REQUEST, c.login("", "").getCode());
            // Tài khoản bị khóa
            Response locked = c.login("tranquocbao", "123456");
            assertEquals(ErrorCode.FORBIDDEN, locked.getCode());
            assertTrue(locked.getMessage().contains("khóa"));
            // Chọn vai trò Thủ thư nhưng tài khoản là Thành viên
            Response wrongRole = c.send(Command.LOGIN,
                    json("username", "nguyenminhanh", "password", "123456", "role", "LIBRARIAN"));
            assertEquals(ErrorCode.FORBIDDEN, wrongRole.getCode());
            // Tên đăng nhập không phân biệt hoa thường
            assertTrue(c.login("NguyenMinhAnh", "123456").isOk());
        }
    }

    @Test
    void registerCreatesMemberOnlyAndCanLogin() throws Exception {
        try (TestClient c = new TestClient(port)) {
            // Cố tình gửi kèm role LIBRARIAN / status LOCKED: server phải bỏ qua
            Response res = c.send(Command.REGISTER, json("fullName", "Võ Thị Đăng Ký", "username", "dangky.moi",
                    "password", "matkhau1", "memberType", "TEACHER", "className", "Tổ Tin học",
                    "role", "LIBRARIAN", "status", "LOCKED"));
            assertTrue(res.isOk(), res.getMessage());
            assertTrue(res.getMessage().contains("TV0012"));
            assertEquals("MEMBER", res.getData().getAsJsonObject().get("role").getAsString());

            Response login = c.login("dangky.moi", "matkhau1");
            assertTrue(login.isOk());
            assertEquals(ErrorCode.FORBIDDEN, c.send(Command.LIST_OVERDUE, null).getCode());

            // Trùng tên đăng nhập (không phân biệt hoa thường), dữ liệu sai
            assertEquals(ErrorCode.CONFLICT, c.send(Command.REGISTER, json("fullName", "A", "username", "DangKy.Moi",
                    "password", "matkhau1", "memberType", "STUDENT", "className", "10A1")).getCode());
            assertEquals(ErrorCode.BAD_REQUEST, c.send(Command.REGISTER, json("fullName", "B", "username", "ok.user",
                    "password", "123", "memberType", "STUDENT", "className", "10A1")).getCode());
            assertEquals(ErrorCode.BAD_REQUEST, c.send(Command.REGISTER, json("fullName", "C", "username", "ok.user2",
                    "password", "matkhau1", "memberType", "STUDENT")).getCode());

            // Tìm được bằng tên không dấu (cột search_norm)
            c.login("thuthu.lan", "123456");
            var page = c.send(Command.CRUD_USER, json("action", "LIST", "keyword", "vo thi dang ky")).dataAs(edu.library.common.dto.UserPage.class);
            assertEquals(1, page.getTotal());
        }
    }

    @Test
    void authorizationIsEnforced() throws Exception {
        try (TestClient c = new TestClient(port)) {
            // Chưa đăng nhập
            assertEquals(ErrorCode.UNAUTHORIZED, c.send(Command.SEARCH_BOOK, null).getCode());
            // Token giả
            c.token = "token-gia";
            assertEquals(ErrorCode.UNAUTHORIZED, c.send(Command.SEARCH_BOOK, null).getCode());
            // Thành viên gọi lệnh của Thủ thư
            c.login("nguyenminhanh", "123456");
            assertEquals(ErrorCode.FORBIDDEN, c.send(Command.LIST_OVERDUE, null).getCode());
        }
    }

    @Test
    void logoutInvalidatesToken() throws Exception {
        try (TestClient c = new TestClient(port)) {
            c.login("thuthu.lan", "123456");
            assertTrue(c.send(Command.SEARCH_BOOK, null).isOk());
            assertTrue(c.send(Command.LOGOUT, null).isOk());
            assertEquals(ErrorCode.UNAUTHORIZED, c.send(Command.SEARCH_BOOK, null).getCode());
        }
    }

    @Test
    void searchIgnoresCaseAndVietnameseAccents() throws Exception {
        try (TestClient c = new TestClient(port)) {
            c.login("nguyenminhanh", "123456");
            BookSearchResult r = c.send(Command.SEARCH_BOOK, json("keyword", "nha gia KIM")).dataAs(BookSearchResult.class);
            assertEquals(1, r.getTotal());
            assertEquals("Nhà giả kim", r.getItems().get(0).getTitle());
            assertEquals("Còn 2/4 bản", r.getItems().get(0).getAvailabilityText());
            assertFalse(r.getCategories().isEmpty());

            // Tìm theo tác giả có dấu
            r = c.send(Command.SEARCH_BOOK, json("keyword", "Nguyễn Nhật Ánh", "field", "AUTHOR")).dataAs(BookSearchResult.class);
            assertEquals(2, r.getTotal());

            // Ký tự đặc biệt của LIKE / SQL injection không gây lỗi
            r = c.send(Command.SEARCH_BOOK, json("keyword", "%' OR 1=1 --")).dataAs(BookSearchResult.class);
            assertEquals(0, r.getTotal());
        }
    }

    @Test
    void searchFiltersSortAndPaging() throws Exception {
        try (TestClient c = new TestClient(port)) {
            c.login("nguyenminhanh", "123456");
            BookSearchResult all = c.send(Command.SEARCH_BOOK, json()).dataAs(BookSearchResult.class);
            assertEquals(15, all.getTotal());

            BookSearchResult cat = c.send(Command.SEARCH_BOOK, json("category", "Kỹ năng sống")).dataAs(BookSearchResult.class);
            assertEquals(2, cat.getTotal());

            // "Chỉ hiện sách còn": Đắc nhân tâm và Đại Việt sử ký đã hết bản
            BookSearchResult avail = c.send(Command.SEARCH_BOOK, json("onlyAvailable", true)).dataAs(BookSearchResult.class);
            assertEquals(13, avail.getTotal());
            assertTrue(avail.getItems().stream().allMatch(b -> b.getAvailableCopies() > 0));

            BookSearchResult years = c.send(Command.SEARCH_BOOK, json("yearFrom", 2021, "yearTo", 2022)).dataAs(BookSearchResult.class);
            assertTrue(years.getItems().stream().allMatch(b -> b.getPublishYear() >= 2021 && b.getPublishYear() <= 2022));
            assertEquals(4, years.getTotal()); // Dế Mèn, Tuổi trẻ, Sapiens (2021) + Mạng máy tính (2022)

            BookSearchResult page2 = c.send(Command.SEARCH_BOOK, json("pageSize", 10, "page", 2, "sort", "TITLE")).dataAs(BookSearchResult.class);
            assertEquals(5, page2.getItems().size());
            assertEquals(2, page2.getTotalPages());

            assertEquals(ErrorCode.BAD_REQUEST,
                    c.send(Command.SEARCH_BOOK, json("yearFrom", 2022, "yearTo", 2020)).getCode());
        }
    }

    @Test
    void bookDetailShowsCopiesAndViewerState() throws Exception {
        try (TestClient c = new TestClient(port)) {
            c.login("nguyenminhanh", "123456");
            // Dế Mèn (2): Minh Anh có đặt trước READY, bản TV-000006 đang được giữ
            BookDetailResult d = c.send(Command.GET_BOOK_DETAIL, json("bookId", 2)).dataAs(BookDetailResult.class);
            assertEquals(3, d.getBook().getCopies().size());
            assertEquals(CopyStatus.RESERVED, d.getBook().getCopies().get(1).getStatus());
            assertEquals(ReservationStatus.READY, d.getMyReservation().getStatus());
            assertEquals("TV-000006", d.getMyReservation().getCopyCode());
            assertFalse(d.isBorrowedByMe());

            // Đắc nhân tâm (6): Minh Anh đứng thứ 2 trong hàng chờ
            d = c.send(Command.GET_BOOK_DETAIL, json("bookId", 6)).dataAs(BookDetailResult.class);
            assertEquals(2, d.getMyReservation().getQueuePosition());
            assertEquals(3, d.getBook().getWaitingCount());
            assertNotNull(d.getBook().getCopies().get(0).getExpectedReturnDate());

            // Nhà giả kim (1): đang mượn
            assertTrue(c.send(Command.GET_BOOK_DETAIL, json("bookId", 1)).dataAs(BookDetailResult.class).isBorrowedByMe());

            assertEquals(ErrorCode.NOT_FOUND, c.send(Command.GET_BOOK_DETAIL, json("bookId", 999)).getCode());
            assertEquals(ErrorCode.BAD_REQUEST, c.send(Command.GET_BOOK_DETAIL, json()).getCode());
        }
    }

    @Test
    void changePasswordAndProfile() throws Exception {
        try (TestClient c = new TestClient(port); TestClient other = new TestClient(port)) {
            other.login("phamgiahan", "123456");
            c.login("phamgiahan", "123456");
            assertEquals(ErrorCode.BAD_REQUEST,
                    c.send(Command.CHANGE_PASSWORD, json("oldPassword", "sai", "newPassword", "abcdef")).getCode());
            assertEquals(ErrorCode.BAD_REQUEST,
                    c.send(Command.CHANGE_PASSWORD, json("oldPassword", "123456", "newPassword", "123")).getCode());
            assertTrue(c.send(Command.CHANGE_PASSWORD, json("oldPassword", "123456", "newPassword", "matkhaumoi")).isOk());
            // Phiên trên máy khác bị đăng xuất, phiên hiện tại vẫn dùng được
            assertEquals(ErrorCode.UNAUTHORIZED, other.send(Command.SEARCH_BOOK, null).getCode());
            assertTrue(c.send(Command.SEARCH_BOOK, null).isOk());

            try (TestClient again = new TestClient(port)) {
                assertFalse(again.login("phamgiahan", "123456").isOk());
                assertTrue(again.login("phamgiahan", "matkhaumoi").isOk());
            }

            Response profile = c.send(Command.UPDATE_PROFILE, json("email", "han@example.com", "phone", "0987 654 321", "birthDate", "2009-02-14"));
            assertTrue(profile.isOk(), profile.getMessage());
            assertEquals(ErrorCode.BAD_REQUEST, c.send(Command.UPDATE_PROFILE, json("email", "khong-hop-le")).getCode());
        }
    }

    @Test
    void malformedMessagesDoNotKillConnection() throws Exception {
        try (TestClient c = new TestClient(port)) {
            assertEquals(ErrorCode.BAD_REQUEST, c.sendRaw("day khong phai json").getCode());
            assertEquals(ErrorCode.BAD_REQUEST, c.sendRaw("{\"command\":\"KHONG_CO\"}").getCode());
            assertEquals(ErrorCode.UNAUTHORIZED, c.sendRaw("{\"command\":\"BORROW\",\"token\":null}").getCode());
            // Kết nối vẫn dùng được
            assertTrue(c.send(Command.PING, null).isOk());
        }
    }

    @Test
    void fiftyClientsConcurrently() throws Exception {
        int n = 50;
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        String[] users = {"nguyenminhanh", "lehoangnam", "dogiahuy", "lethutrang", "hoangminhduc", "lehaiyen", "thuthu.lan"};
        for (int i = 0; i < n; i++) {
            String user = users[i % users.length];
            Callable<Boolean> task = () -> {
                try (TestClient c = new TestClient(port)) {
                    start.await();
                    return c.login(user, "123456").isOk()
                            && c.send(Command.SEARCH_BOOK, json("keyword", "sach")).isOk()
                            && c.send(Command.GET_BOOK_DETAIL, json("bookId", 1)).isOk();
                }
            };
            results.add(pool.submit(task));
        }
        start.countDown();
        for (Future<Boolean> f : results) {
            assertTrue(f.get());
        }
        pool.shutdown();
        assertEquals(n * 3, app.getServer().getMetrics().getTotal());
        assertEquals(0, app.getServer().getMetrics().getErrors());
    }

    @Test
    void rejectsClientsWhenPoolIsFull() throws Exception {
        ServerBootstrap small = startWithPool(2, false);
        int p = small.getServer().getPort();
        try (TestClient a = new TestClient(p); TestClient b = new TestClient(p)) {
            // Đảm bảo 2 client đầu đã chiếm 2 thread
            assertTrue(a.send(Command.PING, null).isOk());
            assertTrue(b.send(Command.PING, null).isOk());
            try (TestClient c = new TestClient(p)) {
                Response busy = c.readResponse();
                assertEquals(ErrorCode.INTERNAL, busy.getCode());
                assertTrue(busy.getMessage().contains("quá tải"));
            }
        } finally {
            small.shutdown();
        }
    }

    @Test
    void serverCanStopAndRestart() throws Exception {
        LibraryServer server = app.getServer();
        TestClient c = new TestClient(port);
        c.login("nguyenminhanh", "123456");
        assertEquals(1, server.getClientCount());

        server.stop();
        assertFalse(server.isRunning());
        assertThrows(Exception.class, () -> c.send(Command.PING, null));
        c.close();

        server.start(0);
        try (TestClient c2 = new TestClient(server.getPort())) {
            assertTrue(c2.send(Command.PING, null).isOk());
            // Dừng server xóa mọi phiên
            c2.token = c.token;
            assertEquals(ErrorCode.UNAUTHORIZED, c2.send(Command.SEARCH_BOOK, null).getCode());
        }
    }
}
