package edu.library.server.logging;

import edu.library.common.protocol.ErrorCode;
import edu.library.common.protocol.Status;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Thống kê request: tổng số, lỗi, xung đột và số request theo từng giây
 * (bộ đệm vòng 120 giây) để vẽ biểu đồ request/giây.
 */
public class ServerMetrics {

    private static final int WINDOW = 120;

    private final AtomicLong total = new AtomicLong();
    private final AtomicLong errors = new AtomicLong();
    private final AtomicLong conflicts = new AtomicLong();

    // Bucket theo giây: secondOf[i] là epoch-second mà counts[i] đang đếm
    private final long[] secondOf = new long[WINDOW];
    private final int[] counts = new int[WINDOW];
    private int peakPerSecond;

    public void record(Status status, ErrorCode code) {
        total.incrementAndGet();
        if (status != Status.OK) {
            errors.incrementAndGet();
            if (code == ErrorCode.CONFLICT) {
                conflicts.incrementAndGet();
            }
        }
        long now = System.currentTimeMillis() / 1000;
        int idx = (int) (now % WINDOW);
        synchronized (this) {
            if (secondOf[idx] != now) {
                secondOf[idx] = now;
                counts[idx] = 0;
            }
            counts[idx]++;
            peakPerSecond = Math.max(peakPerSecond, counts[idx]);
        }
    }

    /** Số request trong {@code seconds} giây ĐÃ KẾT THÚC gần nhất (cũ → mới). */
    public synchronized int[] history(int seconds) {
        int n = Math.min(seconds, WINDOW - 1);
        int[] out = new int[n];
        long now = System.currentTimeMillis() / 1000;
        for (int i = 0; i < n; i++) {
            long sec = now - n + i;
            int idx = (int) (sec % WINDOW);
            out[i] = secondOf[idx] == sec ? counts[idx] : 0;
        }
        return out;
    }

    /** Request/giây của giây vừa kết thúc. */
    public int currentRate() {
        int[] h = history(1);
        return h.length == 0 ? 0 : h[0];
    }

    /** Trung bình request/giây trong 60 giây gần nhất. */
    public double averageRate() {
        int[] h = history(60);
        long sum = 0;
        for (int v : h) {
            sum += v;
        }
        return h.length == 0 ? 0 : (double) sum / h.length;
    }

    public synchronized int getPeakPerSecond() { return peakPerSecond; }
    public long getTotal() { return total.get(); }
    public long getErrors() { return errors.get(); }
    public long getConflicts() { return conflicts.get(); }

    /** Tỷ lệ thành công (%), 100 nếu chưa có request. */
    public double successRate() {
        long t = total.get();
        return t == 0 ? 100.0 : 100.0 * (t - errors.get()) / t;
    }

    public synchronized void reset() {
        total.set(0);
        errors.set(0);
        conflicts.set(0);
        java.util.Arrays.fill(secondOf, 0);
        java.util.Arrays.fill(counts, 0);
        peakPerSecond = 0;
    }
}
