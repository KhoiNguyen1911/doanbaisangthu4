package edu.library.client.ui.controller.admin;

import edu.library.client.ui.AppContext;
import edu.library.client.ui.Async;
import edu.library.client.ui.Formats;
import edu.library.client.ui.component.StatCard;
import edu.library.client.ui.controller.ShellAware;
import edu.library.client.ui.controller.ShellController;
import edu.library.common.dto.DashboardStats;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.format.DateTimeFormatter;

/** Màn Tổng quan của Thủ thư (lệnh DASHBOARD). */
public class DashboardController implements ShellAware {

    private static final String[] DAYS = {"T2", "T3", "T4", "T5", "T6", "T7", "CN"};
    private static final DateTimeFormatter DM = DateTimeFormatter.ofPattern("dd/MM");

    private ShellController shell;

    @FXML private Label greetingLabel;
    @FXML private HBox statsRow;
    @FXML private Label weekTotalLabel;
    @FXML private BarChart<String, Number> weekChart;
    @FXML private VBox topBooksList;

    public DashboardController(AppContext ctx) {
    }

    @Override
    public void setShell(ShellController shell) {
        this.shell = shell;
        greetingLabel.setText("Xin chào Thủ thư " + lastName(shell.client().getCurrentUser().getFullName())
                + ", đây là tình hình hoạt động hôm nay.");
        refresh();
    }

    @FXML
    private void refresh() {
        shell.loading().show("Đang tải số liệu...");
        Async.run(() -> shell.client().dashboard(), s -> {
            shell.loading().hide();
            show(s);
        }, e -> {
            shell.loading().hide();
            shell.handleError(e);
        });
    }

    private void show(DashboardStats s) {
        statsRow.getChildren().setAll(
                new StatCard("book", "blue", "Tổng đầu sách", String.valueOf(s.totalBooks),
                        "+" + s.booksAddedThisMonth + " tháng này"),
                new StatCard("layers", "violet", "Tổng bản sao", String.valueOf(s.totalCopies),
                        s.availableCopies + " có sẵn · " + s.getUsablePercent() + "% dùng được"),
                new StatCard("refresh", "green", "Đang cho mượn", String.valueOf(s.borrowedCopies),
                        "+" + s.loansToday + " hôm nay"),
                new StatCard("alert", "red", "Sách quá hạn", String.valueOf(s.overdueLoans),
                        s.overdueLoans > 0 ? "Cần xử lý" : "Không có"),
                new StatCard("bookmark", "amber", "Lượt đặt trước", String.valueOf(s.waitingReservations + s.readyReservations),
                        s.readyReservations + " sẵn sàng nhận"));

        weekTotalLabel.setText("Tổng " + s.getLoansThisWeek() + " lượt trong 7 ngày qua");
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        for (DashboardStats.DailyCount d : s.loansLast7Days) {
            String label = DAYS[d.getDate().getDayOfWeek().getValue() - 1] + " " + d.getDate().format(DM);
            series.getData().add(new XYChart.Data<>(label, d.getCount()));
        }
        weekChart.getData().setAll(series);

        topBooksList.getChildren().clear();
        if (s.topBooksThisMonth.isEmpty()) {
            Label none = new Label("Chưa có lượt mượn nào.");
            none.getStyleClass().add("text-muted");
            topBooksList.getChildren().add(none);
        }
        int rank = 1;
        for (DashboardStats.TopBook b : s.topBooksThisMonth) {
            Label r = new Label(String.valueOf(rank));
            r.getStyleClass().add("rank-badge");
            Label t = new Label(b.getTitle());
            t.getStyleClass().add("row-title");
            Label a = new Label(b.getAuthor());
            a.getStyleClass().add("row-sub");
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            Label c = new Label(b.getCount() + " lượt mượn");
            c.getStyleClass().addAll("text-small", "text-bold");
            c.setMinWidth(Label.USE_PREF_SIZE);
            HBox row = new HBox(12, r, new VBox(2, t, a), spacer, c);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("list-row");
            if (rank == 1) {
                row.getStyleClass().add("list-row-first");
            }
            topBooksList.getChildren().add(row);
            rank++;
        }
    }

    private static String lastName(String fullName) {
        String[] p = fullName.trim().split("\s+");
        return p[p.length - 1];
    }

    @FXML
    private void goCounter() {
        shell.navigate(ShellController.Page.COUNTER);
    }
}
