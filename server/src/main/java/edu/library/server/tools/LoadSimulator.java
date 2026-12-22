package edu.library.server.tools;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import edu.library.common.AppConstants;
import edu.library.common.protocol.Command;
import edu.library.common.protocol.ErrorCode;
import edu.library.common.protocol.JsonUtil;
import edu.library.common.protocol.LineReader;
import edu.library.common.protocol.Request;
import edu.library.common.protocol.Response;

import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * CÔNG CỤ DEMO xử lý đồng thời trên server ĐANG CHẠY (xem kết quả trên cửa sổ Giám sát).
 * <p>
 * Mở N kết nối TCP, mỗi kết nối đăng nhập Thủ thư rồi cùng lúc gửi BORROW cho CÙNG một bản sao
 * (mượn hộ các thành viên khác nhau). Kỳ vọng: 1 thành công, N-1 "Bản sao vừa được người khác mượn".
 * Cuối cùng trả lại sách để có thể chạy lại demo.
 * </p>
 * Tham số (đều tùy chọn): {@code [host] [port] [sốClient] [mãBảnSao] [tênĐăngNhập] [mậtKhẩu]}
 * – mặc định: 127.0.0.1 8080 50 TV-000038 thuthu.lan 123456
 */
public final class LoadSimulator {

    private LoadSimulator() {
    }

    /** Client socket tối giản (đồng bộ, một request một lúc). */
    private static final class SimpleClient implements AutoCloseable {
        private final Socket socket;
        private final LineReader in;
        private final Writer out;
        private String token;
        private int seq;

        SimpleClient(String host, int port) throws Exception {
            socket = new Socket(host, port);
            socket.setSoTimeout(30_000);
            in = new LineReader(new InputStreamReader(socket.getInputStream(), AppConstants.CHARSET), AppConstants.MAX_MESSAGE_LENGTH);
            out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), AppConstants.CHARSET));
        }

        Response send(Command cmd, JsonObject data) throws Exception {
            Request r = new Request(cmd, token, data);
            r.setRequestId(String.valueOf(++seq));
            out.write(JsonUtil.toLine(r) + "\n");
            out.flush();
            return JsonUtil.parseResponse(in.readLine());
        }

        void login(String user, String pass) throws Exception {
            JsonObject d = new JsonObject();
            d.addProperty("username", user);
            d.addProperty("password", pass);
            Response r = send(Command.LOGIN, d);
            if (!r.isOk()) {
                throw new IllegalStateException("Đăng nhập thất bại: " + r.getMessage());
            }
            token = r.getData().getAsJsonObject().get("token").getAsString();
        }

        @Override
        public void close() throws Exception {
            socket.close();
        }
    }

    public static void main(String[] args) throws Exception {
        String host = arg(args, 0, AppConstants.DEFAULT_HOST);
        int port = Integer.parseInt(arg(args, 1, String.valueOf(AppConstants.DEFAULT_PORT)));
        int n = Integer.parseInt(arg(args, 2, "50"));
        String copyCode = arg(args, 3, "TV-000038");
        String user = arg(args, 4, "thuthu.lan");
        String pass = arg(args, 5, "123456");

        System.out.printf("== Mô phỏng %d client cùng mượn bản sao %s trên %s:%d ==%n", n, copyCode, host, port);

        // 1) Lấy danh sách thành viên đang hoạt động để mượn hộ
        List<Long> memberIds = new ArrayList<>();
        try (SimpleClient admin = new SimpleClient(host, port)) {
            admin.login(user, pass);
            for (String type : new String[]{"STUDENT", "TEACHER"}) {
                JsonObject d = new JsonObject();
                d.addProperty("action", "LIST");
                d.addProperty("type", type);
                d.addProperty("status", "ACTIVE");
                d.addProperty("pageSize", 100);
                Response r = admin.send(Command.CRUD_USER, d);
                for (JsonElement e : r.getData().getAsJsonObject().getAsJsonArray("items")) {
                    memberIds.add(e.getAsJsonObject().get("id").getAsLong());
                }
            }
            admin.send(Command.LOGOUT, null);
        }
        if (memberIds.isEmpty()) {
            System.out.println("Không có thành viên nào đang hoạt động.");
            return;
        }

        // 2) Mở N kết nối và đăng nhập song song
        ExecutorService pool = Executors.newFixedThreadPool(n);
        List<Future<SimpleClient>> connecting = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            connecting.add(pool.submit(() -> {
                SimpleClient c = new SimpleClient(host, port);
                c.login(user, pass);
                return c;
            }));
        }
        List<SimpleClient> clients = new ArrayList<>();
        for (Future<SimpleClient> f : connecting) {
            clients.add(f.get(60, TimeUnit.SECONDS));
        }
        System.out.println("Đã mở " + clients.size() + " kết nối. Chờ 2 giây (xem số client trên màn Giám sát)...");
        Thread.sleep(2000);

        // 3) Cùng xuất phát
        CyclicBarrier startLine = new CyclicBarrier(n);
        List<Future<Response>> results = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            SimpleClient c = clients.get(i);
            long memberId = memberIds.get(i % memberIds.size());
            results.add(pool.submit(() -> {
                JsonObject d = new JsonObject();
                d.addProperty("userId", memberId);
                d.addProperty("copyCode", copyCode);
                startLine.await();
                return c.send(Command.BORROW, d);
            }));
        }
        long start = System.nanoTime();
        Map<String, Integer> summary = new TreeMap<>();
        int ok = 0;
        for (Future<Response> f : results) {
            Response r = f.get(60, TimeUnit.SECONDS);
            if (r.isOk()) {
                ok++;
                System.out.println("  ✔ THÀNH CÔNG: " + r.getMessage());
            }
            String key = r.isOk() ? "OK" : r.getCode() + ": " + r.getMessage();
            summary.merge(key, 1, Integer::sum);
        }
        long ms = (System.nanoTime() - start) / 1_000_000;
        System.out.println("Kết quả sau " + ms + " ms:");
        summary.forEach((k, v) -> System.out.printf("  %3d × %s%n", v, k));
        System.out.println(ok == 1 ? "=> ĐÚNG: chỉ 1 client mượn được, các client còn lại bị từ chối."
                : ok == 0 ? "=> Không ai mượn được (bản sao có thể không ở trạng thái Có sẵn)."
                : "=> SAI: có " + ok + " client cùng mượn được một bản sao!");

        // 4) Trả lại sách để chạy lại demo được
        if (ok > 0) {
            JsonObject d = new JsonObject();
            d.addProperty("copyCode", copyCode);
            Response r = clients.get(0).send(Command.RETURN, d);
            System.out.println("Dọn dẹp: " + (r.isOk() ? "đã trả lại " + copyCode : r.getMessage()));
        }
        // Đăng xuất để server hủy phiên ngay (không để phiên treo tới khi hết hạn)
        for (SimpleClient c : clients) {
            try {
                c.send(Command.LOGOUT, null);
            } catch (Exception ignored) {
                // kết nối đã đóng
            }
            c.close();
        }
        pool.shutdown();
        if (summary.keySet().stream().anyMatch(k -> k.startsWith(ErrorCode.INTERNAL.name()))) {
            System.exit(2);
        }
    }

    private static String arg(String[] args, int i, String def) {
        return args.length > i && !args[i].isBlank() ? args[i] : def;
    }
}
