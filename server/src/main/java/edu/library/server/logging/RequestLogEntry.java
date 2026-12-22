package edu.library.server.logging;

import edu.library.common.protocol.ErrorCode;
import edu.library.common.protocol.Status;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Một dòng log request (hiển thị realtime trên màn Giám sát). */
public record RequestLogEntry(
        LocalDateTime time,
        long clientId,
        String remoteAddress,
        String username,
        String command,
        Status status,
        ErrorCode errorCode,
        String message,
        long durationMs) {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    /** Dạng một dòng: "08:30:12 192.168.1.5 nguyenminhanh BORROW OK 12ms". */
    public String format() {
        return TIME.format(time) + "  " + remoteAddress + "  " + (username == null ? "-" : username)
                + "  " + command + "  " + (status == Status.OK ? "OK" : "ERROR " + errorCode + ": " + message)
                + "  " + durationMs + "ms";
    }
}
