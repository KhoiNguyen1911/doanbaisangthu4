package edu.library.server.concurrency;

import edu.library.common.protocol.ErrorCode;
import edu.library.server.service.ServiceException;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Khóa theo TỪNG đối tượng (mỗi bản sao / mỗi đầu sách một ReentrantLock riêng).
 * Hai client mượn HAI bản sao khác nhau chạy song song; chỉ các thao tác trên CÙNG một bản sao mới phải chờ nhau.
 *
 * <p>Quy tắc chống deadlock: khi cần nhiều khóa luôn lấy theo thứ tự "copy:*" trước rồi "book:*".
 * Khóa được giữ cho tới khi transaction đã COMMIT, nên thread sau luôn đọc được trạng thái mới nhất.</p>
 */
public class LockRegistry {

    private static final long TIMEOUT_SECONDS = 10;

    private final ConcurrentHashMap<String, ReentrantLock> locks = new ConcurrentHashMap<>();

    public static String copy(long copyId) {
        return "copy:" + copyId;
    }

    public static String book(long bookId) {
        return "book:" + bookId;
    }

    /** Công việc chạy trong vùng khóa (được phép ném ngoại lệ). */
    @FunctionalInterface
    public interface Work<T> {
        T run() throws Exception;
    }

    /** Lấy lần lượt các khóa theo thứ tự truyền vào, chạy {@code work}, rồi nhả theo thứ tự ngược lại. */
    public <T> T withLocks(Work<T> work, String... keys) throws Exception {
        List<ReentrantLock> acquired = new ArrayList<>(keys.length);
        try {
            for (String key : keys) {
                ReentrantLock lock = locks.computeIfAbsent(key, k -> new ReentrantLock());
                if (!lock.tryLock(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    throw new ServiceException(ErrorCode.CONFLICT, "Hệ thống đang bận, vui lòng thử lại.");
                }
                acquired.add(lock);
            }
            return work.run();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceException(ErrorCode.CONFLICT, "Yêu cầu bị gián đoạn, vui lòng thử lại.");
        } finally {
            for (int i = acquired.size() - 1; i >= 0; i--) {
                acquired.get(i).unlock();
            }
        }
    }

    /** Số khóa đã tạo (thống kê). */
    public int size() {
        return locks.size();
    }
}
