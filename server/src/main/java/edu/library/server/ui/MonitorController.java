package edu.library.server.ui;

import edu.library.common.protocol.ErrorCode;
import edu.library.common.protocol.Status;
import edu.library.server.ServerBootstrap;
import edu.library.server.core.ClientInfo;
import edu.library.server.core.LibraryServer;
import edu.library.server.core.ServerListener;
import edu.library.server.logging.RequestLogEntry;
import edu.library.server.logging.ServerMetrics;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.chart.AreaChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Màn Giám sát Server: Start/Stop, số client, danh sách client (IP, user), log request realtime,
 * request/giây, tỷ lệ thành công.
 *
 * <p>Sự kiện đến từ các thread mạng (ServerListener). Để UI không bị "ngập" khi có hàng nghìn request/giây:
 * log được đẩy vào hàng đợi thread-safe và một Timeline (chạy trên JavaFX thread) gom vào ListView mỗi 250ms;
 * số liệu & biểu đồ cập nhật mỗi giây.</p>
 */
public class MonitorController implements ServerListener {

    private static final int MAX_LOG_LINES = 1000;
    private static final DateTimeFormatter HMS = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter HM_DM = DateTimeFormatter.ofPattern("HH:mm dd/MM");

    /** Một dòng log trên giao diện. */
    record LogLine(String text, String kind) {
    }

    private final ServerBootstrap app;
    private final LibraryServer server;
    private final ConcurrentLinkedQueue<LogLine> pendingLog = new ConcurrentLinkedQueue<>();
    private final ObservableList<LogLine> logLines = FXCollections.observableArrayList();
    private final FilteredList<LogLine> visibleLog = new FilteredList<>(logLines);
    private final ObservableList<ClientInfo> clients = FXCollections.observableArrayList();
    private final XYChart.Series<Number, Number> rateSeries = new XYChart.Series<>();

    private StatCard clientsCard;
    private StatCard rateCard;
    private StatCard totalCard;
    private StatCard successCard;
    private StatCard uptimeCard;

    @FXML private Label subtitleLabel;
    @FXML private HBox statusBadge;
    @FXML private Region statusDot;
    @FXML private Label statusLabel;
    @FXML private TextField portField;
    @FXML private Button startButton;
    @FXML private Button stopButton;
    @FXML private HBox statsRow;
    @FXML private AreaChart<Number, Number> rateChart;
    @FXML private Label clientsSubLabel;
    @FXML private TableView<ClientInfo> clientsTable;
    @FXML private TableColumn<ClientInfo, Long> idColumn;
    @FXML private TableColumn<ClientInfo, String> addressColumn;
    @FXML private TableColumn<ClientInfo, String> userColumn;
    @FXML private TableColumn<ClientInfo, String> sinceColumn;
    @FXML private TableColumn<ClientInfo, Long> requestsColumn;
    @FXML private CheckBox errorsOnlyBox;
    @FXML private CheckBox autoScrollBox;
    @FXML private ListView<LogLine> logView;

    public MonitorController(ServerBootstrap app) {
        this.app = app;
        this.server = app.getServer();
    }

    @FXML
    private void initialize() {
        subtitleLabel.setText("Remote School Library · TCP · CSDL: SQL Server " + app.getConfig().describeDb()
                + " · Pool " + app.getConfig().getThreadPoolSize() + " thread");
        portField.setText(String.valueOf(app.getConfig().getPort()));

        clientsCard = new StatCard("Client đang kết nối");
        rateCard = new StatCard("Request / giây");
        totalCard = new StatCard("Tổng request");
        successCard = new StatCard("Tỷ lệ thành công");
        uptimeCard = new StatCard("Thời gian chạy");
        statsRow.getChildren().setAll(clientsCard, rateCard, totalCard, successCard, uptimeCard);

        // Biểu đồ: 60 điểm cố định (-59..0 giây), chỉ cập nhật giá trị Y
        for (int i = -59; i <= 0; i++) {
            rateSeries.getData().add(new XYChart.Data<>(i, 0));
        }
        rateChart.getData().add(rateSeries);

        clientsTable.setItems(clients);
        clientsTable.setPlaceholder(new Label("Chưa có client nào kết nối."));
        idColumn.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getId()));
        addressColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getRemoteAddress()));
        userColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                c.getValue().getUsername() == null ? "(chưa đăng nhập)" : c.getValue().getUsername()));
        sinceColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getConnectedAt().format(HMS)));
        requestsColumn.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getRequestCount()));

        logView.setItems(visibleLog);
        logView.setPlaceholder(new Label("Chưa có request nào."));
        logView.setCellFactory(v -> new ListCell<>() {
            @Override
            protected void updateItem(LogLine item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("log-error", "log-conflict", "log-system");
                setText(empty || item == null ? null : item.text());
                if (!empty && item != null && item.kind() != null) {
                    getStyleClass().add(item.kind());
                }
            }
        });
        errorsOnlyBox.selectedProperty().addListener((o, a, only) ->
                visibleLog.setPredicate(only ? l -> "log-error".equals(l.kind()) || "log-conflict".equals(l.kind()) : null));

        server.addListener(this);

        Timeline logPump = new Timeline(new KeyFrame(Duration.millis(250), e -> drainLog()));
        logPump.setCycleCount(Timeline.INDEFINITE);
        logPump.play();
        Timeline stats = new Timeline(new KeyFrame(Duration.seconds(1), e -> refreshStats()));
        stats.setCycleCount(Timeline.INDEFINITE);
        stats.play();

        updateStatus();
        refreshStats();
    }

    // ----------------------------------------------------------------------
    // Start / Stop (chạy trên thread nền để không đơ giao diện)
    // ----------------------------------------------------------------------

    @FXML
    private void start() {
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
            if (port < 1 || port > 65535) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            system("Cổng không hợp lệ: " + portField.getText(), "log-error");
            return;
        }
        startButton.setDisable(true);
        runInBackground(() -> server.start(port), null,
                ex -> system("Không khởi động được: " + ex.getMessage(), "log-error"));
    }

    @FXML
    private void stop() {
        stopButton.setDisable(true);
        runInBackground(server::stop, null, ex -> system("Lỗi khi dừng: " + ex.getMessage(), "log-error"));
    }

    /** Khởi động ngay khi mở cửa sổ. */
    public void autoStart() {
        start();
    }

    private void runInBackground(ThrowingRunnable work, Runnable onDone, java.util.function.Consumer<Throwable> onError) {
        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                work.run();
                return null;
            }
        };
        task.setOnSucceeded(e -> {
            updateStatus();
            if (onDone != null) {
                onDone.run();
            }
        });
        task.setOnFailed(e -> {
            updateStatus();
            onError.accept(task.getException());
        });
        Thread t = new Thread(task, "monitor-action");
        t.setDaemon(true);
        t.start();
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private void updateStatus() {
        boolean running = server.isRunning();
        statusLabel.setText(running ? "Đang chạy · cổng " + server.getPort() : "Đã dừng");
        statusBadge.getStyleClass().removeAll("badge-running", "badge-stopped");
        statusBadge.getStyleClass().add(running ? "badge-running" : "badge-stopped");
        statusDot.getStyleClass().removeAll("dot-running", "dot-stopped");
        statusDot.getStyleClass().add(running ? "dot-running" : "dot-stopped");
        startButton.setDisable(running);
        stopButton.setDisable(!running);
        portField.setDisable(running);
    }

    // ----------------------------------------------------------------------
    // Cập nhật định kỳ
    // ----------------------------------------------------------------------

    private void refreshStats() {
        ServerMetrics m = server.getMetrics();
        clientsCard.set(String.valueOf(server.getClientCount()),
                server.getActiveSessionCount() + " phiên · pool " + server.getThreadPoolSize() + " thread");
        rateCard.set(String.valueOf(m.currentRate()),
                String.format("Đỉnh: %d · TB 60s: %.1f req/s", m.getPeakPerSecond(), m.averageRate()));
        totalCard.set(String.valueOf(m.getTotal()), "Từ lần đặt lại gần nhất");
        successCard.set(String.format("%.2f%%", m.successRate()),
                m.getConflicts() + " xung đột · " + (m.getErrors() - m.getConflicts()) + " lỗi khác");
        LocalDateTime started = server.getStartedAt();
        if (server.isRunning() && started != null) {
            long s = java.time.Duration.between(started, LocalDateTime.now()).getSeconds();
            uptimeCard.set(String.format("%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60), "Từ " + started.format(HM_DM));
        } else {
            uptimeCard.set("—", "Server đang dừng");
        }

        int[] h = m.history(60); // 60 giá trị, cũ → mới
        for (int i = 0; i < 60; i++) {
            rateSeries.getData().get(i).setYValue(i < h.length ? h[i] : 0);
        }
        clientsSubLabel.setText(server.getClientCount() + " kết nối · mỗi kết nối được phục vụ bởi 1 thread trong pool");
        clientsTable.refresh(); // cập nhật số request / username
    }

    private void drainLog() {
        LogLine line;
        int added = 0;
        while ((line = pendingLog.poll()) != null) {
            logLines.add(line);
            added++;
        }
        if (added == 0) {
            return;
        }
        if (logLines.size() > MAX_LOG_LINES) {
            logLines.remove(0, logLines.size() - MAX_LOG_LINES);
        }
        if (autoScrollBox.isSelected() && !visibleLog.isEmpty()) {
            logView.scrollTo(visibleLog.size() - 1);
        }
    }

    private void system(String message, String kind) {
        pendingLog.add(new LogLine(LocalDateTime.now().format(HMS) + "  ● " + message, kind));
    }

    @FXML
    private void clearLog() {
        logLines.clear();
        server.getRequestLog().clear();
    }

    @FXML
    private void resetStats() {
        server.getMetrics().reset();
        refreshStats();
        system("Đã đặt lại thống kê.", "log-system");
    }

    // ----------------------------------------------------------------------
    // ServerListener – gọi từ thread mạng → chuyển sang JavaFX thread
    // ----------------------------------------------------------------------

    @Override
    public void onServerStarted(int port) {
        system("Server đã khởi động trên cổng " + port + ".", "log-system");
        Platform.runLater(this::updateStatus);
    }

    @Override
    public void onServerStopped() {
        system("Server đã dừng an toàn. Mọi kết nối và phiên đăng nhập đã được đóng.", "log-system");
        Platform.runLater(() -> {
            clients.clear();
            updateStatus();
        });
    }

    @Override
    public void onClientConnected(ClientInfo client) {
        system("Kết nối mới #" + client.getId() + " từ " + client.getRemoteAddress(), "log-system");
        Platform.runLater(() -> clients.add(client));
    }

    @Override
    public void onClientDisconnected(ClientInfo client) {
        system("Ngắt kết nối #" + client.getId() + " " + client.getRemoteAddress()
                + (client.getUsername() != null ? " (" + client.getUsername() + ")" : ""), "log-system");
        Platform.runLater(() -> clients.remove(client));
    }

    @Override
    public void onClientUpdated(ClientInfo client) {
        Platform.runLater(clientsTable::refresh);
    }

    @Override
    public void onRequest(RequestLogEntry e) {
        String kind = e.status() == Status.OK ? null : e.errorCode() == ErrorCode.CONFLICT ? "log-conflict" : "log-error";
        pendingLog.add(new LogLine(e.format(), kind));
    }

    @Override
    public void onMessage(String message) {
        system(message, "log-error");
    }

    // ----------------------------------------------------------------------

    /** Thẻ số liệu đơn giản. */
    private static final class StatCard extends VBox {
        private final Label value = new Label("0");
        private final Label sub = new Label();

        StatCard(String label) {
            Label l = new Label(label);
            l.getStyleClass().add("stat-label");
            value.getStyleClass().add("stat-value");
            sub.getStyleClass().add("stat-sub");
            sub.setWrapText(true);
            getChildren().addAll(l, value, sub);
            getStyleClass().addAll("card", "stat-card");
            HBox.setHgrow(this, Priority.ALWAYS);
            setPrefWidth(0);
            setMaxWidth(Double.MAX_VALUE);
        }

        void set(String v, String s) {
            value.setText(v);
            sub.setText(s);
        }
    }
}
