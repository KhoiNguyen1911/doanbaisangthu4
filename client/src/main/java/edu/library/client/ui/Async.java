package edu.library.client.ui;

import javafx.concurrent.Task;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Chạy thao tác mạng trên thread nền bằng javafx.concurrent.Task.
 * onSuccess/onError được JavaFX gọi trên JavaFX Application Thread nên cập nhật UI trực tiếp được
 * (tương đương Platform.runLater).
 */
public final class Async {

    private static final AtomicInteger COUNTER = new AtomicInteger();
    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "ui-worker-" + COUNTER.incrementAndGet());
        t.setDaemon(true);
        return t;
    });

    private Async() {
    }

    public static <T> Task<T> run(Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return work.call();
            }
        };
        task.setOnSucceeded(e -> onSuccess.accept(task.getValue()));
        task.setOnFailed(e -> onError.accept(task.getException()));
        EXECUTOR.execute(task);
        return task;
    }

    /** Thao tác không trả về giá trị. */
    public static Task<Void> run(ThrowingRunnable work, Runnable onSuccess, Consumer<Throwable> onError) {
        return run(() -> {
            work.run();
            return null;
        }, v -> onSuccess.run(), onError);
    }

    @FunctionalInterface
    public interface ThrowingRunnable {
        void run() throws Exception;
    }
}
