package edu.library.common.protocol;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Request gửi từ client lên server, tuần tự hóa thành MỘT dòng JSON:
 * <pre>{"requestId":"42","command":"BORROW","token":"...","data":{"copyId":12}}</pre>
 * requestId do client sinh để ghép đúng response (client có thể gửi nhiều request liên tiếp).
 */
public class Request {
    private String requestId;
    private Command command;
    private String token;
    private JsonObject data;

    public Request() {
    }

    public Request(Command command, String token, JsonObject data) {
        this.command = command;
        this.token = token;
        this.data = data;
    }

    /** Tạo request với data là một object bất kỳ (được chuyển thành JsonObject). */
    public static Request of(Command command, String token, Object payload) {
        JsonObject json = null;
        if (payload instanceof JsonObject jo) {
            json = jo;
        } else if (payload != null) {
            JsonElement el = JsonUtil.gson().toJsonTree(payload);
            json = el.isJsonObject() ? el.getAsJsonObject() : null;
        }
        return new Request(command, token, json);
    }

    // ---------- Truy cập data an toàn (trả về giá trị mặc định nếu thiếu) ----------

    /** Data luôn khác null để code xử lý không phải kiểm tra. */
    public JsonObject data() {
        if (data == null) {
            data = new JsonObject();
        }
        return data;
    }

    public boolean has(String key) {
        return data != null && data.has(key) && !data.get(key).isJsonNull();
    }

    public String getString(String key) {
        return has(key) ? data.get(key).getAsString() : null;
    }

    public long getLong(String key, long defaultValue) {
        try {
            return has(key) ? data.get(key).getAsLong() : defaultValue;
        } catch (NumberFormatException | UnsupportedOperationException | IllegalStateException e) {
            return defaultValue;
        }
    }

    public int getInt(String key, int defaultValue) {
        return (int) getLong(key, defaultValue);
    }

    public boolean getBoolean(String key, boolean defaultValue) {
        try {
            return has(key) ? data.get(key).getAsBoolean() : defaultValue;
        } catch (UnsupportedOperationException | IllegalStateException e) {
            return defaultValue;
        }
    }

    /** Chuyển toàn bộ data thành object kiểu {@code type} (ví dụ Book khi CRUD_BOOK CREATE). */
    public <T> T dataAs(Class<T> type) {
        return JsonUtil.gson().fromJson(data(), type);
    }

    /** Lấy một trường con của data rồi chuyển thành kiểu {@code type}. */
    public <T> T getObject(String key, Class<T> type) {
        return has(key) ? JsonUtil.gson().fromJson(data.get(key), type) : null;
    }

    public String getRequestId() { return requestId; }
    public void setRequestId(String requestId) { this.requestId = requestId; }
    public Command getCommand() { return command; }
    public void setCommand(Command command) { this.command = command; }
    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
    public JsonObject getData() { return data; }
    public void setData(JsonObject data) { this.data = data; }

    @Override
    public String toString() {
        // Không in token / mật khẩu ra log
        return "Request{" + requestId + ", " + command + "}";
    }
}
