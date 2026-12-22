package edu.library.client.ui.controller;

import edu.library.client.ui.AppContext;
import edu.library.client.ui.Async;
import edu.library.client.ui.Formats;
import edu.library.client.ui.component.BookCover;
import edu.library.client.ui.component.StatCard;
import edu.library.common.LibraryRules;
import edu.library.common.dto.HistoryResult;
import edu.library.common.model.Loan;
import edu.library.common.model.Reservation;
import edu.library.common.model.ReservationStatus;
import edu.library.common.model.User;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/** Trang chủ Thành viên: tổng hợp từ MY_LOANS, MY_RESERVATIONS, HISTORY. */
public class HomeController implements ShellAware {

    /** "Sắp đến hạn" = còn ≤ 3 ngày (hoặc đã quá hạn). */
    private static final int DUE_SOON_DAYS = 3;

    private ShellController shell;

    @FXML private Label greetingLabel;
    @FXML private HBox statsRow;
    @FXML private VBox dueList;
    @FXML private VBox notificationList;

    public HomeController(AppContext ctx) {
    }

    /** Dữ liệu cần cho trang chủ (lấy trong một tác vụ nền). */
    private record Data(List<Loan> loans, List<Reservation> reservations, HistoryResult history) {
    }

    @Override
    public void setShell(ShellController shell) {
        this.shell = shell;
        User u = shell.client().getCurrentUser();
        greetingLabel.setText(greeting() + ", " + Formats.shortName(u.getFullName()) + "!");
        shell.loading().show("Đang tải tổng quan...");
        Async.run(() -> new Data(shell.client().myLoans(), shell.client().myReservations(), shell.client().history(0)),
                data -> {
                    shell.loading().hide();
                    show(data);
                }, error -> {
                    shell.loading().hide();
                    shell.handleError(error);
                });
    }

    private void show(Data d) {
        LocalDate today = LocalDate.now();
        LibraryRules rules = shell.client().getRules();
        long dueSoon = d.loans().stream().filter(l -> l.getDaysUntilDue(today) <= DUE_SOON_DAYS).count();
        long overdue = d.loans().stream().filter(l -> l.isOverdue(today)).count();
        long ready = d.reservations().stream().filter(r -> r.getStatus() == ReservationStatus.READY).count();
        long pendingFine = d.history().getUnpaidFine()
                + d.loans().stream().mapToLong(Loan::getFineAmount).sum(); // + phạt tạm tính sách đang quá hạn

        statsRow.getChildren().setAll(
                new StatCard("book", "blue", "Đang mượn",
                        d.loans().size() + " / " + rules.getMaxActiveLoans(), "Tối đa " + rules.getMaxActiveLoans() + " cuốn"),
                new StatCard("clock", "amber", "Sắp đến hạn", String.valueOf(dueSoon),
                        overdue > 0 ? overdue + " cuốn đã quá hạn" : "Trong " + DUE_SOON_DAYS + " ngày tới"),
                new StatCard("bookmark", "violet", "Đã đặt trước", String.valueOf(d.reservations().size()),
                        ready > 0 ? ready + " sách sẵn sàng nhận" : "Chưa có sách sẵn sàng"),
                new StatCard("alert-circle", "red", "Tiền phạt", Formats.money(pendingFine),
                        pendingFine > 0 ? "Cần thanh toán tại quầy" : "Không có khoản nợ"));

        // Sắp đến hạn: tối đa 4 cuốn có hạn gần nhất
        dueList.getChildren().clear();
        List<Loan> soon = d.loans().stream().limit(4).toList();
        if (soon.isEmpty()) {
            dueList.getChildren().add(emptyLine("Bạn không mượn cuốn sách nào."));
        }
        for (int i = 0; i < soon.size(); i++) {
            dueList.getChildren().add(dueRow(soon.get(i), today, i == 0));
        }

        notificationList.getChildren().setAll(buildNotifications(d, today));
    }

    private Node dueRow(Loan l, LocalDate today, boolean first) {
        Label title = new Label(l.getBookTitle());
        title.getStyleClass().add("row-title");
        Label sub = new Label(l.getBookAuthor() + " · Hạn " + Formats.date(l.getDueDate()));
        sub.getStyleClass().add("row-sub");
        VBox text = new VBox(2, title, sub);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox row = new HBox(new BookCover(l.getBookTitle(), "", 36, 48), text, spacer, Formats.dueBadge(l, today));
        row.getStyleClass().add("list-row");
        if (first) {
            row.getStyleClass().add("list-row-first");
        }
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    /** Thông báo sinh từ dữ liệu thật: sách sẵn sàng nhận, sách quá hạn, sắp đến hạn, tiền phạt. */
    private List<Node> buildNotifications(Data d, LocalDate today) {
        List<Node> out = new ArrayList<>();
        for (Reservation r : d.reservations()) {
            if (r.getStatus() == ReservationStatus.READY) {
                out.add(notification("dot-success", "Sách đã sẵn sàng nhận",
                        "“" + r.getBookTitle() + "” đang chờ bạn tại quầy (bản " + r.getCopyCode() + ").",
                        "Nhận trước " + Formats.date(r.getExpireDate())));
            }
        }
        for (Loan l : d.loans()) {
            if (l.isOverdue(today)) {
                out.add(notification("dot-danger", "Sách quá hạn",
                        "“" + l.getBookTitle() + "” đã quá hạn " + l.getOverdueDays(today) + " ngày.",
                        "Phạt tạm tính " + Formats.money(l.getFineAmount())));
            } else if (l.getDaysUntilDue(today) <= DUE_SOON_DAYS) {
                out.add(notification("dot-warning", "Sắp đến hạn trả",
                        "“" + l.getBookTitle() + "” " + Formats.dueText(l, today).toLowerCase() + ".",
                        "Hạn " + Formats.date(l.getDueDate())));
            }
        }
        if (d.history().getUnpaidFine() > 0) {
            out.add(notification("dot-info", "Khoản phạt chưa thanh toán",
                    "Bạn còn " + Formats.money(d.history().getUnpaidFine()) + " tiền phạt trả trễ.",
                    "Thanh toán tại quầy thủ thư"));
        }
        if (out.isEmpty()) {
            out.add(emptyLine("Không có thông báo mới."));
        }
        if (!out.isEmpty() && out.get(0).getStyleClass().contains("list-row")) {
            out.get(0).getStyleClass().add("list-row-first");
        }
        return out;
    }

    private Node notification(String dot, String title, String message, String time) {
        Region dotNode = new Region();
        dotNode.getStyleClass().addAll("notification-dot", dot);
        VBox.setMargin(dotNode, new javafx.geometry.Insets(6, 0, 0, 0));
        Label t = new Label(title);
        t.getStyleClass().add("row-title");
        Label m = new Label(message);
        m.getStyleClass().add("text-small");
        m.setWrapText(true);
        Label time2 = new Label(time);
        time2.getStyleClass().add("row-sub");
        VBox text = new VBox(2, t, m, time2);
        HBox.setHgrow(text, Priority.ALWAYS);
        HBox row = new HBox(12, new VBox(dotNode), text);
        row.getStyleClass().add("list-row");
        return row;
    }

    private Node emptyLine(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("text-muted");
        l.setPadding(new javafx.geometry.Insets(12, 0, 4, 0));
        return l;
    }

    private static String greeting() {
        int h = LocalTime.now().getHour();
        return h < 11 ? "Chào buổi sáng" : h < 13 ? "Chào buổi trưa" : h < 18 ? "Chào buổi chiều" : "Chào buổi tối";
    }

    @FXML
    private void goSearch() {
        shell.navigate(ShellController.Page.SEARCH);
    }

    @FXML
    private void goLoans() {
        shell.navigate(ShellController.Page.LOANS);
    }
}
