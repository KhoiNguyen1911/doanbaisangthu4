package edu.library.client.ui.controller;

import edu.library.client.ui.AppContext;
import edu.library.client.ui.Async;
import edu.library.client.ui.Formats;
import edu.library.client.ui.component.Badges;
import edu.library.common.LibraryRules;
import edu.library.common.dto.ReturnResult;
import edu.library.common.model.Loan;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;

/** Màn "Sách đang mượn": gia hạn và trả sách (mọi thao tác qua ClientService trên thread nền). */
public class MyLoansController implements ShellAware {

    private ShellController shell;
    private LibraryRules rules;

    @FXML private HBox countBadgeHolder;
    @FXML private Label rulesLabel;
    @FXML private TableView<Loan> table;
    @FXML private TableColumn<Loan, Loan> bookColumn;
    @FXML private TableColumn<Loan, Loan> borrowColumn;
    @FXML private TableColumn<Loan, Loan> dueColumn;
    @FXML private TableColumn<Loan, Loan> renewColumn;
    @FXML private TableColumn<Loan, Loan> actionColumn;

    public MyLoansController(AppContext ctx) {
    }

    @FXML
    private void initialize() {
        table.setFixedCellSize(68);
        table.setPlaceholder(new Label("Bạn chưa mượn cuốn sách nào. Hãy vào Tìm kiếm sách để mượn."));
        LocalDate today = LocalDate.now();

        setCell(bookColumn, l -> {
            Label t = new Label(l.getBookTitle());
            t.getStyleClass().add("cell-title");
            Label s = new Label(l.getBookAuthor() + " · " + l.getCopyCode());
            s.getStyleClass().add("cell-sub");
            return new VBox(2, t, s);
        });
        setCell(borrowColumn, l -> new Label(Formats.date(l.getBorrowDate())));
        setCell(dueColumn, l -> {
            VBox box = new VBox(4, new Label(Formats.date(l.getDueDate())), Formats.dueBadge(l, today));
            box.setAlignment(Pos.CENTER_LEFT);
            return box;
        });
        setCell(renewColumn, l -> l.getRenewCount() > 0
                ? Badges.of(l.getRenewCount() + "/" + rules.getMaxRenewals() + " lần", "violet")
                : new Label("0/" + rules.getMaxRenewals() + " lần"));
        setCell(actionColumn, this::actions);
    }

    @Override
    public void setShell(ShellController shell) {
        this.shell = shell;
        this.rules = shell.client().getRules();
        rulesLabel.setText("Lưu ý: mỗi lần mượn " + rules.getLoanDays() + " ngày, gia hạn tối đa " + rules.getMaxRenewals()
                + " lần (mỗi lần " + rules.getRenewDays() + " ngày) khi chưa quá hạn và không có người chờ. Trả trễ phạt "
                + Formats.money(rules.getFinePerDay()) + "/ngày.");
        load();
    }

    private void load() {
        shell.loading().show("Đang tải danh sách...");
        Async.run(() -> shell.client().myLoans(), this::show, error -> {
            shell.loading().hide();
            shell.handleError(error);
        });
    }

    private void show(List<Loan> loans) {
        shell.loading().hide();
        table.getItems().setAll(loans);
        table.setPrefHeight(42 + Math.max(2, loans.size()) * table.getFixedCellSize() + 2);
        int max = rules.getMaxActiveLoans();
        countBadgeHolder.getChildren().setAll(Badges.of(loans.size() + " / " + max + " sách",
                loans.size() >= max ? "danger" : "info"));
    }

    /** Ô thao tác: Gia hạn + Trả sách; sách quá hạn: phạt tạm tính + "Trả ngay". */
    private Node actions(Loan l) {
        LocalDate today = LocalDate.now();
        HBox box = new HBox();
        box.getStyleClass().add("table-actions");
        if (l.isOverdue(today)) {
            Label fine = new Label("Phạt tạm tính: " + Formats.money(l.getFineAmount()));
            fine.getStyleClass().add("fine-text");
            Button returnNow = button("Trả ngay", "btn-danger", () -> confirmReturn(l));
            box.getChildren().addAll(returnNow, fine);
            return box;
        }
        Button renew = button("Gia hạn", "btn-secondary", () -> renew(l));
        boolean canRenew = l.getRenewCount() < rules.getMaxRenewals() && !l.isHasWaitingReservations();
        renew.setDisable(!canRenew);
        if (!canRenew) {
            renew.setText(l.isHasWaitingReservations() ? "Có người chờ" : "Hết lượt");
        }
        Button ret = button("Trả sách", "btn-ghost", () -> confirmReturn(l));
        box.getChildren().addAll(renew, ret);
        return box;
    }

    private void renew(Loan l) {
        shell.loading().show("Đang gia hạn...");
        Async.run(() -> shell.client().renewLoan(l.getId()), updated -> {
            shell.loading().hide();
            shell.toast().success("Đã gia hạn “" + l.getBookTitle() + "”. Hạn trả mới: " + Formats.date(updated.getDueDate()) + ".");
            load();
        }, error -> {
            shell.loading().hide();
            shell.handleError(error);
            load();
        });
    }

    private void confirmReturn(Loan l) {
        boolean overdue = l.isOverdue(LocalDate.now());
        String msg = "Xác nhận trả “" + l.getBookTitle() + "” (" + l.getCopyCode() + ")."
                + (overdue ? " Sách trễ hạn, tiền phạt " + Formats.money(l.getFineAmount())
                + " sẽ được ghi nhận và thanh toán tại quầy." : "");
        shell.confirm("book", "Trả sách?", msg, "Trả sách", overdue, () -> doReturn(l));
    }

    private void doReturn(Loan l) {
        shell.loading().show("Đang trả sách...");
        Async.run(() -> shell.client().returnLoan(l.getId()), (ReturnResult r) -> {
            shell.loading().hide();
            shell.toast().success(r.getFineAmount() > 0
                    ? "Đã trả sách. Tiền phạt " + Formats.money(r.getFineAmount()) + " (trễ " + r.getOverdueDays() + " ngày)."
                    : "Đã trả “" + l.getBookTitle() + "” đúng hạn. Cảm ơn bạn!");
            load();
        }, error -> {
            shell.loading().hide();
            shell.handleError(error);
            load();
        });
    }

    private static Button button(String text, String style, Runnable action) {
        Button b = new Button(text);
        b.getStyleClass().addAll(style, "btn-sm");
        b.setOnAction(e -> action.run());
        return b;
    }

    /** Cột hiển thị node tùy biến cho mỗi phiếu mượn. */
    private static void setCell(TableColumn<Loan, Loan> col, Function<Loan, Node> render) {
        col.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue()));
        col.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(Loan loan, boolean empty) {
                super.updateItem(loan, empty);
                setText(null);
                setGraphic(empty || loan == null ? null : render.apply(loan));
            }
        });
    }
}
