package edu.library.client.ui.controller.admin;

import edu.library.client.ui.AppContext;
import edu.library.client.ui.Async;
import edu.library.client.ui.component.Badges;
import edu.library.client.ui.component.StatCard;
import edu.library.client.ui.controller.ShellAware;
import edu.library.client.ui.controller.ShellController;
import edu.library.common.dto.ServerStatsDto;
import edu.library.common.dto.ServerStatsDto.ClientDto;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.chart.AreaChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.time.format.DateTimeFormatter;

/**
 * Màn Giám sát Server phía Thủ thư: gọi SERVER_STATS mỗi 2 giây (trên thread nền) khi trang đang hiển thị.
 * Rời trang → dừng Timeline (không gửi request thừa).
 */
public class MonitorPageController implements ShellAware {

    private static final DateTimeFormatter HMS = DateTimeFormatter.ofPattern("HH:mm:ss");

    private ShellController shell;
    private final Timeline poller = new Timeline(new KeyFrame(Duration.seconds(2), e -> poll()));
    private final XYChart.Series<Number, Number> series = new XYChart.Series<>();
    private boolean inFlight;

    private final StatCard clientsCard = new StatCard("users", "blue", "Client đang kết nối", "–", "");
    private final StatCard rateCard = new StatCard("refresh", "violet", "Request / giây", "–", "");
    private final StatCard successCard = new StatCard("check-circle", "green", "Tỷ lệ thành công", "–", "");
    private final StatCard totalCard = new StatCard("layers", "amber", "Tổng request", "–", "");

    @FXML private VBox page;
    @FXML private HBox statusHolder;
    @FXML private HBox statsRow;
    @FXML private AreaChart<Number, Number> rateChart;
    @FXML private Label clientsSub;
    @FXML private TableView<ClientDto> clientsTable;
    @FXML private TableColumn<ClientDto, String> addressColumn;
    @FXML private TableColumn<ClientDto, String> userColumn;
    @FXML private TableColumn<ClientDto, String> sinceColumn;
    @FXML private TableColumn<ClientDto, String> requestsColumn;
    @FXML private ListView<String> logView;

    public MonitorPageController(AppContext ctx) {
    }

    @FXML
    private void initialize() {
        statsRow.getChildren().setAll(clientsCard, rateCard, successCard, totalCard);
        for (int i = -59; i <= 0; i++) {
            series.getData().add(new XYChart.Data<>(i, 0));
        }
        rateChart.getData().add(series);
        clientsTable.setFixedCellSize(40);
        clientsTable.setPlaceholder(new Label("Không có client nào."));
        addressColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getAddress()));
        userColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                c.getValue().getUsername() == null ? "(chưa đăng nhập)" : c.getValue().getUsername()));
        sinceColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                c.getValue().getConnectedAt() == null ? "" : c.getValue().getConnectedAt().format(HMS)));
        requestsColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(String.valueOf(c.getValue().getRequestCount())));
        logView.setCellFactory(v -> new ListCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item);
                getStyleClass().removeAll("log-error", "log-conflict");
                if (!empty && item != null && item.contains("ERROR")) {
                    getStyleClass().add(item.contains("CONFLICT") ? "log-conflict" : "log-error");
                }
            }
        });

        poller.setCycleCount(Timeline.INDEFINITE);
        // Chỉ thăm dò khi trang đang nằm trên màn hình
        page.sceneProperty().addListener((o, oldScene, newScene) -> {
            if (newScene == null) {
                poller.stop();
            }
        });
        page.parentProperty().addListener((o, a, parent) -> {
            if (parent == null) {
                poller.stop();
            }
        });
    }

    @Override
    public void setShell(ShellController shell) {
        this.shell = shell;
        poll();
        poller.play();
    }

    private void poll() {
        if (inFlight || shell == null) {
            return;
        }
        if (page.getScene() == null || page.getParent() == null) {
            poller.stop();
            return;
        }
        inFlight = true;
        Async.run(() -> shell.client().serverStats(), s -> {
            inFlight = false;
            show(s);
        }, e -> {
            inFlight = false;
            poller.stop();
            shell.handleError(e);
        });
    }

    private void show(ServerStatsDto s) {
        statusHolder.getChildren().setAll(s.running
                ? Badges.of("● Đang chạy · cổng " + s.port, "success")
                : Badges.of("● Đã dừng", "danger"));
        clientsCard.setValue(String.valueOf(s.clientCount), s.activeSessions + " phiên · pool " + s.threadPoolSize + " thread");
        rateCard.setValue(String.valueOf(s.currentRate),
                String.format("Đỉnh: %d · TB: %.1f req/s", s.peakPerSecond, s.averageRate));
        successCard.setValue(String.format("%.2f%%", s.successRate), s.conflicts + " xung đột · " + (s.errors - s.conflicts) + " lỗi khác");
        totalCard.setValue(String.valueOf(s.totalRequests),
                s.startedAt == null ? "" : "Từ " + s.startedAt.format(DateTimeFormatter.ofPattern("HH:mm dd/MM")));
        for (int i = 0; i < 60 && i < s.history.length; i++) {
            series.getData().get(i).setYValue(s.history[i]);
        }
        clientsSub.setText(s.clientCount + " kết nối TCP đang mở");
        clientsTable.getItems().setAll(s.clients);
        logView.getItems().setAll(s.recentLog);
        if (!s.recentLog.isEmpty()) {
            logView.scrollTo(s.recentLog.size() - 1);
        }
    }
}
