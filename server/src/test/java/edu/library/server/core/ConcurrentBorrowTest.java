package edu.library.server.core;

import edu.library.common.LibraryRules;
import edu.library.common.model.MemberType;
import edu.library.common.model.Role;
import edu.library.common.model.User;
import edu.library.common.protocol.Command;
import edu.library.common.protocol.ErrorCode;
import edu.library.common.protocol.Response;
import edu.library.server.ServerBootstrap;
import edu.library.server.TestSupport;
import edu.library.server.config.ServerConfig;
import edu.library.server.service.LoanService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static edu.library.server.core.TestClient.json;
import static org.junit.jupiter.api.Assertions.*;

/**
 * KIỂM THỬ ĐỒNG THỜI (yêu cầu bắt buộc của đồ án):
 * 50 client TCP thật, mỗi client một tài khoản riêng, đăng nhập xong thì chờ ở "vạch xuất phát"
 * (CyclicBarrier) rồi cùng lúc gửi BORROW cho CÙNG MỘT bản sao.
 * Kỳ vọng: đúng 1 client mượn được, 49 client nhận lỗi CONFLICT "Bản sao vừa được người khác mượn."
 * và DB chỉ có đúng 1 phiếu mượn đang mở cho bản sao đó.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ConcurrentBorrowTest {

    private static final int CLIENTS = 50;
    private static final String PASSWORD = "matkhau123";

    private ServerBootstrap app;
    private int port;
    private final List<String> usernames = new ArrayList<>();

    @BeforeAll
    void setUp() throws Exception {
        app = ServerBootstrap.create(TestSupport.freshTestConfig(64)); // CSDL LibraryDB_Test, tạo lại sạch
        app.getServer().start(0);
        port = app.getServer().getPort();
        // Tạo 50 tài khoản học sinh để test
        for (int i = 1; i <= CLIENTS; i++) {
            User u = new User();
            u.setUsername(String.format("loadtest%02d", i));
            u.setFullName("Học sinh thử tải " + i);
            u.setRole(Role.MEMBER);
            u.setMemberType(MemberType.STUDENT);
            u.setClassName("10T");
            app.getUserAdminService().create(u, PASSWORD);
            usernames.add(u.getUsername());
        }
    }

    @AfterAll
    void tearDown() {
        app.shutdown();
    }

    /** 50 client đăng nhập song song, giữ kết nối mở. */
    private List<TestClient> connectAll() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(CLIENTS);
        List<Future<TestClient>> fs = new ArrayList<>();
        for (String u : usernames) {
            fs.add(pool.submit(() -> {
                TestClient c = new TestClient(port);
                assertTrue(c.login(u, PASSWORD).isOk());
                return c;
            }));
        }
        List<TestClient> clients = new ArrayList<>();
        for (Future<TestClient> f : fs) {
            clients.add(f.get(30, TimeUnit.SECONDS));
        }
        pool.shutdown();
        return clients;
    }

    /** Mọi client cùng gửi một lệnh tại cùng thời điểm; trả về response theo thứ tự client. */
    private List<Response> fireTogether(List<TestClient> clients, Command cmd, com.google.gson.JsonObject data) throws Exception {
        CyclicBarrier startLine = new CyclicBarrier(clients.size());
        ExecutorService pool = Executors.newFixedThreadPool(clients.size());
        List<Future<Response>> fs = new ArrayList<>();
        for (TestClient c : clients) {
            fs.add(pool.submit(() -> {
                startLine.await(10, TimeUnit.SECONDS);
                return c.send(cmd, data);
            }));
        }
        List<Response> out = new ArrayList<>();
        for (Future<Response> f : fs) {
            out.add(f.get(30, TimeUnit.SECONDS));
        }
        pool.shutdown();
        return out;
    }

    private int activeLoansForCopy(long copyId) throws Exception {
        return app.getDatabase().read(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COUNT(*) FROM loans WHERE copy_id = ? AND status = 'BORROWED'")) {
                ps.setLong(1, copyId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        });
    }

    @Test
    void fiftyClientsBorrowTheSameCopy_onlyOneWins_fiveRounds() throws Exception {
        List<TestClient> clients = connectAll();
        assertEquals(CLIENTS, app.getServer().getClientCount());
        try {
            long copyId = 38; // TV-000038 (Clean Code) – đang Có sẵn
            for (int round = 1; round <= 5; round++) {
                List<Response> responses = fireTogether(clients, Command.BORROW, json("copyId", copyId));

                long ok = responses.stream().filter(Response::isOk).count();
                List<Response> failed = responses.stream().filter(r -> !r.isOk()).toList();
                assertEquals(1, ok, "Vòng " + round + ": phải có đúng 1 client mượn được");
                assertEquals(CLIENTS - 1, failed.size());
                for (Response r : failed) {
                    assertEquals(ErrorCode.CONFLICT, r.getCode(), r.getMessage());
                    assertEquals(LoanService.COPY_TAKEN, r.getMessage());
                }
                assertEquals(1, activeLoansForCopy(copyId), "DB chỉ được có 1 phiếu mượn đang mở");

                // Người thắng trả sách để chuẩn bị vòng sau
                int winner = 0;
                while (!responses.get(winner).isOk()) {
                    winner++;
                }
                long loanId = responses.get(winner).getData().getAsJsonObject().get("id").getAsLong();
                assertTrue(clients.get(winner).send(Command.RETURN, json("loanId", loanId)).isOk());
                assertEquals(0, activeLoansForCopy(copyId));
            }
            assertTrue(app.getServer().getMetrics().getConflicts() >= 5L * (CLIENTS - 1));
        } finally {
            for (TestClient c : clients) {
                c.close();
            }
        }
    }

    @Test
    void fiftyClientsBorrowByBook_eachAvailableCopyGoesToExactlyOnePerson() throws Exception {
        List<TestClient> clients = connectAll();
        try {
            // "Hoàng tử bé" (book 14) có 3 bản Có sẵn: 50 người cùng mượn theo đầu sách
            List<Response> responses = fireTogether(clients, Command.BORROW, json("bookId", 14));
            List<Response> ok = responses.stream().filter(Response::isOk).toList();
            assertEquals(3, ok.size(), "3 bản sao → đúng 3 người mượn được");

            Set<String> copies = new HashSet<>();
            for (Response r : ok) {
                copies.add(r.getData().getAsJsonObject().get("copyCode").getAsString());
            }
            assertEquals(3, copies.size(), "Mỗi bản sao chỉ thuộc về một người");
            responses.stream().filter(r -> !r.isOk()).forEach(r ->
                    assertTrue(r.getCode() == ErrorCode.CONFLICT || r.getCode() == ErrorCode.RULE_VIOLATION, r.getMessage()));
        } finally {
            for (TestClient c : clients) {
                c.close();
            }
        }
    }
}
