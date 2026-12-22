package edu.library.common.protocol;

import com.google.gson.JsonElement;
import com.google.gson.reflect.TypeToken;

import java.util.Collections;
import java.util.List;

/**
 * Response server trả về, MỘT dòng JSON:
 * <pre>{"requestId":"42","status":"ERROR","code":"CONFLICT","message":"Bản sao vừa được người khác mượn","data":null}</pre>
 */
public class Response {
    private String requestId;
    private Status status;
    /** Chỉ có khi status = ERROR. */
    private ErrorCode code;
    private String message;
    private JsonElement data;

    public Response() {
    }

    public static Response ok(String message, Object payload) {
        Response r = new Response();
        r.status = Status.OK;
        r.message = message;
        r.data = payload == null ? null : JsonUtil.gson().toJsonTree(payload);
        return r;
    }

    public static Response ok(Object payload) {
        return ok("OK", payload);
    }

    public static Response error(ErrorCode code, String message) {
        Response r = new Response();
        r.status = Status.ERROR;
        r.code = code;
        r.message = message;
        return r;
    }

    public boolean isOk() {
        return status == Status.OK;
    }

    /** Chuyển data thành object kiểu {@code type}; null nếu không có data. */
    public <T> T dataAs(Class<T> type) {
        return data == null || data.isJsonNull() ? null : JsonUtil.gson().fromJson(data, type);
    }

    /** Chuyển data (mảng JSON) thành List; danh sách rỗng nếu không có data. */
    public <T> List<T> dataAsList(Class<T> elementType) {
        if (data == null || !data.isJsonArray()) {
            return Collections.emptyList();
        }
        return JsonUtil.gson().fromJson(data, TypeToken.getParameterized(List.class, elementType).getType());
    }

    /** Gắn requestId của request tương ứng (server gọi trước khi gửi). */
    public Response withRequestId(String requestId) {
        this.requestId = requestId;
        return this;
    }

    public String getRequestId() { return requestId; }
    public void setRequestId(String requestId) { this.requestId = requestId; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public ErrorCode getCode() { return code; }
    public void setCode(ErrorCode code) { this.code = code; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public JsonElement getData() { return data; }
    public void setData(JsonElement data) { this.data = data; }

    @Override
    public String toString() {
        return "Response{" + requestId + ", " + status + (code != null ? ", " + code : "") + ", " + message + "}";
    }
}
