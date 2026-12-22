package edu.library.client.network;

import edu.library.common.LibraryRules;
import edu.library.common.dto.BookSearchCriteria;
import edu.library.common.dto.BookSearchResult;
import edu.library.common.dto.LoginResult;
import edu.library.common.model.Role;
import edu.library.common.protocol.ErrorCode;
import edu.library.server.ServerBootstrap;
import edu.library.server.TestSupport;
import edu.library.server.config.ServerConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Kiểm tra ClientService với server thật (cổng ngẫu nhiên, DB tạm). */
class ClientServiceTest {

    private ServerBootstrap app;
    private ClientService client;

    @BeforeEach
    void setUp() throws Exception {
        app = ServerBootstrap.create(TestSupport.freshTestConfig(32));
        app.getServer().start(0);
        client = new ClientService();
        client.setServer("127.0.0.1", app.getServer().getPort());
    }

    @AfterEach
    void tearDown() {
        client.close();
        app.shutdown();
    }

    @Test
    void loginSearchAndDetail() throws Exception {
        LoginResult lr = client.login("nguyenminhanh", "123456", Role.MEMBER);
        assertEquals("Nguyễn Minh Anh", lr.getUser().getFullName());
        assertTrue(client.isLoggedIn());
        assertEquals(ConnectionState.CONNECTED, client.getState());

        BookSearchResult r = client.searchBooks(BookSearchCriteria.keyword("de men"));
        assertEquals(1, r.getTotal());
        long id = r.getItems().get(0).getId();
        assertEquals(3, client.getBookDetail(id).getBook().getCopies().size());
    }

    @Test
    void wrongPasswordThrowsApiException() {
        ApiException e = assertThrows(ApiException.class, () -> client.login("nguyenminhanh", "sai", null));
        assertEquals(ErrorCode.UNAUTHORIZED, e.getCode());
        assertEquals("Tên đăng nhập hoặc mật khẩu không đúng.", e.getMessage());
        assertFalse(client.isLoggedIn());
    }

    @Test
    void probeUsesSeparateConnection() throws Exception {
        assertDoesNotThrow(() -> ClientService.probe("127.0.0.1", app.getServer().getPort()));
        assertThrows(ConnectionException.class, () -> ClientService.probe("127.0.0.1", 1));
        // Kết nối chính không bị ảnh hưởng
        assertEquals(ConnectionState.DISCONNECTED, client.getState());
    }

    @Test
    void cannotConnectToClosedPort() {
        client.setServer("127.0.0.1", 1); // cổng không có server
        assertThrows(ConnectionException.class, () -> client.ping());
        assertEquals(ConnectionState.DISCONNECTED, client.getState());
    }

    @Test
    void manyThreadsShareOneConnection() throws Exception {
        client.login("thuthu.lan", "123456", Role.LIBRARIAN);
        ExecutorService pool = Executors.newFixedThreadPool(20);
        List<Future<Integer>> results = new ArrayList<>();
        String[][] cases = {
                {"nha gia kim", "Nhà giả kim"}, {"truyen kieu", "Truyện Kiều"},
                {"sapiens", "Sapiens: Lược sử loài người"}, {"clean code", "Clean Code"}, {"vu tru", "Vũ trụ"}};
        for (int i = 0; i < 100; i++) {
            String[] c = cases[i % cases.length];
            results.add(pool.submit(() -> {
                BookSearchResult r = client.searchBooks(BookSearchCriteria.keyword(c[0]));
                // Mỗi thread phải nhận đúng kết quả của request của mình (ghép theo requestId)
                assertEquals(c[1], r.getItems().get(0).getTitle());
                return r.getTotal();
            }));
        }
        for (Future<Integer> f : results) {
            assertEquals(1, f.get());
        }
        pool.shutdown();
    }

    @Test
    void detectsServerStopAndReconnectsAfterRestart() throws Exception {
        List<ConnectionState> states = new CopyOnWriteArrayList<>();
        CountDownLatch lost = new CountDownLatch(1);
        client.addStateListener(s -> {
            states.add(s);
            if (s == ConnectionState.DISCONNECTED) {
                lost.countDown();
            }
        });
        client.login("nguyenminhanh", "123456", null);

        app.getServer().stop();
        assertTrue(lost.await(5, TimeUnit.SECONDS), "Phải phát hiện mất kết nối");
        assertThrows(ConnectionException.class, () -> client.ping());

        app.getServer().start(0);
        client.setServer("127.0.0.1", app.getServer().getPort());
        client.ping(); // tự kết nối lại
        assertTrue(client.isConnected());
    }

    @Test
    void sessionExpiredListenerFiresWhenTokenInvalid() throws Exception {
        CountDownLatch expired = new CountDownLatch(1);
        client.addSessionExpiredListener(expired::countDown);
        client.login("nguyenminhanh", "123456", null);
        app.getSessions().clear(); // giả lập phiên bị hủy phía server

        ApiException e = assertThrows(ApiException.class, () -> client.searchBooks(new BookSearchCriteria()));
        assertEquals(ErrorCode.UNAUTHORIZED, e.getCode());
        assertTrue(expired.await(1, TimeUnit.SECONDS));
        assertFalse(client.isLoggedIn());
    }
}
