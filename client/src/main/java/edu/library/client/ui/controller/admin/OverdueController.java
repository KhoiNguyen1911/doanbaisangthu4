package edu.library.client.ui.controller.admin;

import edu.library.client.ui.AppContext;
import edu.library.client.ui.Async;
import edu.library.client.ui.Formats;
import edu.library.client.ui.Tables;
import edu.library.client.ui.component.Badges;
import edu.library.client.ui.component.IconView;
import edu.library.client.ui.controller.ShellAware;
import edu.library.client.ui.controller.ShellController;
import edu.library.common.dto.OverdueEntry;
import edu.library.common.dto.ReservationQueue;
import edu.library.common.model.Reservation;
import edu.library.common.model.ReservationStatus;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** Màn "Quá hạn & đặt trước": danh sách quá hạn (LIST_OVERDUE) và hàng chờ (LIST_RESERVATIONS). */
public class OverdueController implements ShellAware {

    private ShellController shell;
    private List<OverdueEntry> overdue = new ArrayList<>();

    @FXML private ToggleButton overdueTab;
    @FXML private ToggleButton queueTab;
    @FXML private VBox overduePane;
    @FXML private VBox queuePane;
    @FXML private TableView<OverdueEntry> overdueTable;
    @FXML private TableColumn<OverdueEntry, OverdueEntry> borrowerColumn;
    @FXML private TableColumn<OverdueEntry, OverdueEntry> bookColumn;
    @FXML private TableColumn<OverdueEntry, OverdueEntry> dueColumn;
    @FXML private TableColumn<OverdueEntry, OverdueEntry> lateColumn;
    @FXML private TableColumn<OverdueEntry, OverdueEntry> fineColumn;
    @FXML private TableColumn<OverdueEntry, OverdueEntry> contactColumn;
    @FXML private Label overdueFooter;

    public OverdueController(AppContext ctx) {
    }

    /** Dữ liệu 2 tab, tải trong một tác vụ nền. */
    private record Data(List<OverdueEntry> overdue, List<ReservationQueue> queues) {
    }

    @FXML
    private void initialize() {
        ToggleGroup g = new ToggleGroup();
        overdueTab.setToggleGroup(g);
        queueTab.setToggleGroup(g);
        overdueTab.setText("Sách quá hạn");
        queueTab.setText("Hàng chờ đặt trước");

        overdueTable.setFixedCellSize(62);
        overdueTable.setPlaceholder(new Label("Không có sách quá hạn. Tuyệt vời!"));
        Tables.nodeColumn(borrowerColumn, e -> Tables.twoLine(e.getLoan().getUserFullName(), e.getClassName()));
        Tables.nodeColumn(bookColumn, e -> Tables.twoLine(e.getLoan().getBookTitle(), e.getLoan().getCopyCode()));
        Tables.nodeColumn(dueColumn, e -> new Label(Formats.date(e.getLoan().getDueDate())));
        Tables.nodeColumn(lateColumn, e -> Badges.of(e.getOverdueDays() + " ngày", e.getOverdueDays() > 5 ? "danger" : "warning"));
        Tables.nodeColumn(fineColumn, e -> {
            Label l = new Label(Formats.money(e.getFineAmount()));
            l.getStyleClass().add("fine-text");
            return l;
        });
        Tables.nodeColumn(contactColumn, e -> Tables.twoLine(e.getPhone() == null ? "—" : e.getPhone(),
                e.getEmail() == null ? "" : e.getEmail()));
    }

    @Override
    public void setShell(ShellController shell) {
        this.shell = shell;
        refresh();
    }

    @FXML
    private void refresh() {
        shell.loading().show("Đang tải...");
        Async.run(() -> new Data(shell.client().listOverdue(), shell.client().listReservationQueues()), d -> {
            shell.loading().hide();
            show(d);
        }, e -> {
            shell.loading().hide();
            shell.handleError(e);
        });
    }

    private void show(Data d) {
        overdue = d.overdue();
        long waiting = d.queues().stream().mapToLong(ReservationQueue::getWaitingCount).sum();
        overdueTab.setText("Sách quá hạn (" + overdue.size() + ")");
        queueTab.setText("Hàng chờ đặt trước (" + waiting + ")");

        overdueTable.getItems().setAll(overdue);
        overdueTable.setPrefHeight(42 + Math.max(3, overdue.size()) * overdueTable.getFixedCellSize() + 2);
        long totalFine = overdue.stream().mapToLong(OverdueEntry::getFineAmount).sum();
        overdueFooter.setText(overdue.size() + " trường hợp · Tổng phạt tạm tính " + Formats.money(totalFine)
                + " (" + Formats.money(shell.client().getRules().getFinePerDay()) + "/ngày)");

        queuePane.getChildren().clear();
        if (d.queues().isEmpty()) {
            Label none = new Label("Không có lượt đặt trước nào đang chờ.");
            none.getStyleClass().add("text-muted");
            VBox empty = new VBox(10, new IconView("bookmark", 36), none);
            empty.getStyleClass().addAll("card", "empty-state");
            queuePane.getChildren().add(empty);
        }
        for (ReservationQueue q : d.queues()) {
            queuePane.getChildren().add(queueCard(q));
        }
    }

    private Node queueCard(ReservationQueue q) {
        Label title = new Label(q.getTitle());
        title.getStyleClass().add("h3");
        Label sub = new Label(q.getAuthor() + " · " + q.getTotalCopies() + " bản sao · " + q.getBorrowedCopies() + " đang mượn");
        sub.getStyleClass().addAll("text-muted", "text-small");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox header = new HBox(10, new VBox(2, title, sub), sp, q.getWaitingCount() > 0
                ? Badges.of(q.getWaitingCount() + " người chờ", "warning")
                : Badges.of("Đang giữ sách", "success"));
        header.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(header);
        card.getStyleClass().addAll("card", "queue-card");
        for (Reservation r : q.getEntries()) {
            boolean ready = r.getStatus() == ReservationStatus.READY;
            Label pos = new Label(ready ? "✓" : String.valueOf(r.getQueuePosition()));
            pos.getStyleClass().add("queue-pos");
            if (ready) {
                pos.getStyleClass().add("queue-pos-ready");
            }
            Label name = new Label(r.getUserFullName());
            name.getStyleClass().add("text-bold");
            String info = ready
                    ? "Giữ bản " + r.getCopyCode() + " tới " + Formats.date(r.getExpireDate())
                    : "Đặt lúc " + (r.getReservedAt() == null ? "—" : r.getReservedAt().format(edu.library.common.AppConstants.DISPLAY_DATE_TIME));
            Label infoLabel = new Label(info);
            infoLabel.getStyleClass().addAll("text-muted", "text-small");
            Region s2 = new Region();
            HBox.setHgrow(s2, Priority.ALWAYS);
            HBox row = new HBox(12, pos, new VBox(2, name, infoLabel), s2, Badges.reservationStatus(r.getStatus()),
                    Tables.iconButton("x", "Hủy lượt đặt trước", true, () -> cancel(r)));
            row.getStyleClass().add("queue-row");
            card.getChildren().add(row);
        }
        return card;
    }

    private void cancel(Reservation r) {
        shell.confirm("bookmark", "Hủy lượt đặt trước?",
                "Hủy lượt đặt “" + r.getBookTitle() + "” của " + r.getUserFullName() + "."
                        + (r.getStatus() == ReservationStatus.READY ? " Bản sao đang giữ sẽ chuyển cho người kế tiếp." : ""),
                "Hủy lượt đặt", true, () -> {
                    shell.loading().show("Đang hủy...");
                    Async.run(() -> shell.client().cancelReservation(r.getId()), () -> {
                        shell.loading().hide();
                        shell.toast().success("Đã hủy lượt đặt trước của " + r.getUserFullName() + ".");
                        refresh();
                    }, e -> {
                        shell.loading().hide();
                        shell.handleError(e);
                        refresh();
                    });
                });
    }

    @FXML
    private void showOverdueTab() {
        switchTab(true);
    }

    @FXML
    private void showQueueTab() {
        switchTab(false);
    }

    private void switchTab(boolean overdueSelected) {
        overdueTab.setSelected(overdueSelected);
        queueTab.setSelected(!overdueSelected);
        overduePane.setVisible(overdueSelected);
        overduePane.setManaged(overdueSelected);
        queuePane.setVisible(!overdueSelected);
        queuePane.setManaged(!overdueSelected);
    }

    /** Xuất danh sách quá hạn ra CSV (UTF-8 có BOM để Excel đọc đúng tiếng Việt). */
    @FXML
    private void exportCsv() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Lưu danh sách quá hạn");
        chooser.setInitialFileName("sach-qua-han-" + java.time.LocalDate.now() + ".csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV", "*.csv"));
        File file = chooser.showSaveDialog(overdueTable.getScene().getWindow());
        if (file == null) {
            return;
        }
        StringBuilder sb = new StringBuilder("﻿Người mượn,Lớp/Đơn vị,Sách,Bản sao,Hạn trả,Số ngày trễ,Tiền phạt,Điện thoại,Email\n");
        for (OverdueEntry e : overdue) {
            sb.append(csv(e.getLoan().getUserFullName())).append(',').append(csv(e.getClassName())).append(',')
                    .append(csv(e.getLoan().getBookTitle())).append(',').append(csv(e.getLoan().getCopyCode())).append(',')
                    .append(Formats.date(e.getLoan().getDueDate())).append(',').append(e.getOverdueDays()).append(',')
                    .append(e.getFineAmount()).append(',').append(csv(e.getPhone())).append(',').append(csv(e.getEmail()))
                    .append('\n');
        }
        try {
            Files.writeString(file.toPath(), sb.toString(), StandardCharsets.UTF_8);
            shell.toast().success("Đã xuất " + overdue.size() + " dòng ra " + file.getName() + ".");
        } catch (java.io.IOException ex) {
            shell.toast().error("Không ghi được file: " + ex.getMessage());
        }
    }

    private static String csv(String s) {
        if (s == null) {
            return "";
        }
        return s.contains(",") || s.contains("\"") ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
    }
}
