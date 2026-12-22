package edu.library.server.core;

import com.google.gson.JsonObject;
import edu.library.common.AppConstants;
import edu.library.common.protocol.Command;
import edu.library.common.protocol.JsonUtil;
import edu.library.common.protocol.LineReader;
import edu.library.common.protocol.Request;
import edu.library.common.protocol.Response;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicInteger;

/** Client socket tối giản cho test (client thật ở module client, giai đoạn 4). */
class TestClient implements AutoCloseable {

    private final Socket socket;
    private final LineReader in;
    private final Writer out;
    private final AtomicInteger seq = new AtomicInteger();
    String token;

    TestClient(int port) throws IOException {
        socket = new Socket("127.0.0.1", port);
        socket.setSoTimeout(10_000);
        in = new LineReader(new InputStreamReader(socket.getInputStream(), AppConstants.CHARSET), AppConstants.MAX_MESSAGE_LENGTH);
        out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), AppConstants.CHARSET));
    }

    Response send(Command command, JsonObject data) throws Exception {
        Request req = new Request(command, token, data);
        req.setRequestId(String.valueOf(seq.incrementAndGet()));
        Response res = sendRaw(JsonUtil.toLine(req));
        if (!req.getRequestId().equals(res.getRequestId())) {
            throw new AssertionError("requestId không khớp: " + res.getRequestId());
        }
        return res;
    }

    Response sendRaw(String line) throws Exception {
        out.write(line);
        out.write('\n');
        out.flush();
        return readResponse();
    }

    Response readResponse() throws Exception {
        String reply = in.readLine();
        if (reply == null) {
            throw new IOException("Server đã đóng kết nối");
        }
        return JsonUtil.parseResponse(reply);
    }

    Response login(String username, String password) throws Exception {
        Response res = send(Command.LOGIN, json("username", username, "password", password));
        if (res.isOk()) {
            token = res.getData().getAsJsonObject().get("token").getAsString();
        }
        return res;
    }

    static JsonObject json(Object... kv) {
        JsonObject o = new JsonObject();
        for (int i = 0; i < kv.length; i += 2) {
            Object v = kv[i + 1];
            if (v instanceof Number n) {
                o.addProperty((String) kv[i], n);
            } else if (v instanceof Boolean b) {
                o.addProperty((String) kv[i], b);
            } else {
                o.addProperty((String) kv[i], v == null ? null : v.toString());
            }
        }
        return o;
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }
}
