package edu.library.server.logging;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Bộ đệm vòng giữ N dòng log gần nhất (thread-safe, synchronized phạm vi nhỏ). */
public class RequestLog {

    private final int capacity;
    private final Deque<RequestLogEntry> entries;

    public RequestLog(int capacity) {
        this.capacity = capacity;
        this.entries = new ArrayDeque<>(capacity);
    }

    public synchronized void add(RequestLogEntry entry) {
        if (entries.size() >= capacity) {
            entries.removeFirst();
        }
        entries.addLast(entry);
    }

    /** Bản sao các dòng log (cũ → mới). */
    public synchronized List<RequestLogEntry> snapshot() {
        return new ArrayList<>(entries);
    }

    public synchronized void clear() {
        entries.clear();
    }
}
