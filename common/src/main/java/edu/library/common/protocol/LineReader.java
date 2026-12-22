package edu.library.common.protocol;

import java.io.IOException;
import java.io.Reader;

/**
 * Đọc từng dòng (kết thúc bằng '\n') với giới hạn độ dài.
 * BufferedReader.readLine() không giới hạn → một client gửi dòng rất dài có thể làm tràn bộ nhớ server.
 * Không thread-safe: mỗi kết nối dùng một LineReader riêng trên một thread đọc.
 */
public class LineReader {

    private final Reader in;
    private final int maxLength;
    private final char[] buffer = new char[8192];
    private int pos;
    private int limit;

    public LineReader(Reader in, int maxLength) {
        this.in = in;
        this.maxLength = maxLength;
    }

    /**
     * @return dòng tiếp theo (không gồm '\r\n'), hoặc null nếu kết nối đã đóng.
     * @throws ProtocolException nếu dòng dài hơn maxLength
     */
    public String readLine() throws IOException, ProtocolException {
        StringBuilder sb = new StringBuilder();
        while (true) {
            if (pos >= limit) {
                limit = in.read(buffer, 0, buffer.length);
                pos = 0;
                if (limit <= 0) {
                    limit = 0;
                    return sb.length() == 0 ? null : sb.toString();
                }
            }
            char c = buffer[pos++];
            if (c == '\n') {
                int len = sb.length();
                if (len > 0 && sb.charAt(len - 1) == '\r') {
                    sb.setLength(len - 1);
                }
                return sb.toString();
            }
            if (sb.length() >= maxLength) {
                throw new ProtocolException("Message vượt quá " + maxLength + " ký tự");
            }
            sb.append(c);
        }
    }
}
