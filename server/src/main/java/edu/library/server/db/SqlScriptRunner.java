package edu.library.server.db;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Chạy file .sql trong classpath (schema.sql, seed.sql) trên một kết nối JDBC.
 * Tách câu lệnh theo dấu ';' nhưng bỏ qua ';' nằm trong chuỗi '...' và trong comment "--".
 */
public final class SqlScriptRunner {

    private SqlScriptRunner() {
    }

    /** Đọc script từ classpath, ví dụ "/db/schema.sql", và chạy toàn bộ trong một transaction. */
    public static void runResource(Connection conn, String resourcePath) throws SQLException, IOException {
        try (InputStream in = SqlScriptRunner.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IOException("Không tìm thấy script: " + resourcePath);
            }
            run(conn, new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    /** Chạy nhiều câu lệnh SQL; lỗi ở bất kỳ câu nào sẽ rollback toàn bộ. */
    public static void run(Connection conn, String script) throws SQLException {
        boolean oldAutoCommit = conn.getAutoCommit();
        conn.setAutoCommit(false);
        try (Statement st = conn.createStatement()) {
            for (String sql : split(script)) {
                st.execute(sql);
            }
            conn.commit();
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(oldAutoCommit);
        }
    }

    /** Tách script thành danh sách câu lệnh (đã bỏ comment và khoảng trắng thừa). */
    static List<String> split(String script) {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inString = false;
        int n = script.length();

        for (int i = 0; i < n; i++) {
            char c = script.charAt(i);
            if (!inString && c == '-' && i + 1 < n && script.charAt(i + 1) == '-') {
                // Bỏ qua comment tới hết dòng
                while (i < n && script.charAt(i) != '\n') {
                    i++;
                }
                current.append('\n');
                continue;
            }
            if (c == '\'') {
                inString = !inString; // '' (escape) sẽ bật/tắt hai lần → vẫn đúng
            }
            if (c == ';' && !inString) {
                addIfNotBlank(statements, current);
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        addIfNotBlank(statements, current);
        return statements;
    }

    private static void addIfNotBlank(List<String> list, StringBuilder sb) {
        String sql = sb.toString().trim();
        if (!sql.isEmpty()) {
            list.add(sql);
        }
    }
}
