package edu.library.common.protocol;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.function.Function;

/**
 * Cấu hình Gson dùng chung cho server và client.
 * <ul>
 *   <li>LocalDate/LocalDateTime ↔ chuỗi ISO ("2025-06-24", "2025-06-24T08:30:00")
 *       – Gson mặc định không serialize được java.time trên Java 17+.</li>
 *   <li>Output luôn nằm trên một dòng (Gson escape ký tự xuống dòng trong chuỗi),
 *       phù hợp giao thức "mỗi message là một dòng".</li>
 * </ul>
 */
public final class JsonUtil {

    private static final Gson GSON = new GsonBuilder()
            .registerTypeAdapter(LocalDate.class, isoAdapter(LocalDate::parse).nullSafe())
            .registerTypeAdapter(LocalDateTime.class, isoAdapter(LocalDateTime::parse).nullSafe())
            .disableHtmlEscaping()
            .create();

    private JsonUtil() {
    }

    public static Gson gson() {
        return GSON;
    }

    /** Object → một dòng JSON (không chứa '\n'). */
    public static String toLine(Object value) {
        return GSON.toJson(value);
    }

    /** Một dòng JSON → Request. Ném {@link ProtocolException} nếu sai định dạng. */
    public static Request parseRequest(String line) throws ProtocolException {
        Request req = parse(line, Request.class);
        if (req.getCommand() == null) {
            throw new ProtocolException("Thiếu hoặc sai trường 'command'");
        }
        return req;
    }

    /** Một dòng JSON → Response. Ném {@link ProtocolException} nếu sai định dạng. */
    public static Response parseResponse(String line) throws ProtocolException {
        Response res = parse(line, Response.class);
        if (res.getStatus() == null) {
            throw new ProtocolException("Thiếu trường 'status'");
        }
        return res;
    }

    private static <T> T parse(String line, Class<T> type) throws ProtocolException {
        if (line == null || line.isBlank()) {
            throw new ProtocolException("Message rỗng");
        }
        try {
            T value = GSON.fromJson(line, type);
            if (value == null) {
                throw new ProtocolException("Message rỗng");
            }
            return value;
        } catch (JsonParseException | IllegalStateException e) {
            throw new ProtocolException("JSON không hợp lệ: " + e.getMessage(), e);
        }
    }

    /** TypeAdapter chuyển kiểu thời gian ↔ chuỗi ISO bằng toString()/parse. */
    private static <T> TypeAdapter<T> isoAdapter(Function<String, T> parser) {
        return new TypeAdapter<>() {
            @Override
            public void write(JsonWriter out, T value) throws IOException {
                out.value(value.toString());
            }

            @Override
            public T read(JsonReader in) throws IOException {
                if (in.peek() == JsonToken.NULL) {
                    in.nextNull();
                    return null;
                }
                String text = in.nextString();
                try {
                    return parser.apply(text);
                } catch (DateTimeParseException e) {
                    throw new JsonParseException("Ngày giờ không hợp lệ: " + text, e);
                }
            }
        };
    }
}
