package edu.library.client.ui.controller;

import edu.library.client.ui.AppContext;
import edu.library.client.ui.Async;
import edu.library.client.ui.Formats;
import edu.library.client.ui.component.Badges;
import edu.library.client.ui.component.StatCard;
import edu.library.common.dto.HistoryResult;
import edu.library.common.model.Loan;
import edu.library.common.model.LoanStatus;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/** Màn "Lịch sử mượn trả & tiền phạt" (HISTORY). */
public class HistoryController implements ShellAware {

    private static final Map<String, Integer> RANGES = new LinkedHashMap<>();

    static {
        RANGES.put("3 tháng gần đây", 3);
        RANGES.put("6 tháng gần đây", 6);
        RANGES.put("12 tháng gần đây", 12);
        RANGES.put("Toàn bộ lịch sử", 0);
    }

    private ShellController shell;

    @FXML private ComboBox<String> rangeBox;
    @FXML private HBox statsRow;
    @FXML private TableView<Loan> table;
    @FXML private TableColumn<Loan, Loan> bookColumn;
    @FXML private TableColumn<Loan, Loan> borrowColumn;
    @FXML private TableColumn<Loan, Loan> dueColumn;
    @FXML private TableColumn<Loan, Loan> returnColumn;
    @FXML private TableColumn<Loan, Loan> statusColumn;
    @FXML private TableColumn<Loan, Loan> fineColumn;

    public HistoryController(AppContext ctx) {
    }

    @FXML
    private void initialize() {
        rangeBox.getItems().setAll(RANGES.keySet());
        rangeBox.getSelectionModel().selectFirst();
        rangeBox.valueProperty().addListener((o, a, b) -> load());

        table.setFixedCellSize(64);
        table.setPlaceholder(new Label("Chưa có hoạt động mượn trả trong khoảng thời gian này."));
        LocalDate today = LocalDate.now();
        setCell(bookColumn, l -> {
            Label t = new Label(l.getBookTitle());
            t.getStyleClass().add("cell-title");
            Label s = new Label(l.getBookAuthor() + " · " + l.getCopyCode());
            s.getStyleClass().add("cell-sub");
            return new VBox(2, t, s);
        });
        setCell(borrowColumn, l -> new Label(Formats.date(l.getBorrowDate())));
        setCell(dueColumn, l -> new Label(Formats.date(l.getDueDate())));
        setCell(returnColumn, l -> new Label(Formats.date(l.getReturnDate())));
        setCell(statusColumn, l -> Formats.historyBadge(l, today));
        setCell(fineColumn, this::fineCell);
    }

    @Override
    public void setShell(ShellController shell) {
        this.shell = shell;
        load();
    }

    private void load() {
        if (shell == null) {
            return;
        }
        int months = RANGES.getOrDefault(rangeBox.getValue(), 3);
        shell.loading().show("Đang tải lịch sử...");
        Async.run(() -> shell.client().history(months), this::show, error -> {
            shell.loading().hide();
            shell.handleError(error);
        });
    }

    private void show(HistoryResult h) {
        shell.loading().hide();
        statsRow.getChildren().setAll(
                new StatCard("book", "blue", "Lượt mượn", String.valueOf(h.getTotalLoans()), rangeBox.getValue()),
                new StatCard("clock", "amber", "Trả trễ / quá hạn", String.valueOf(h.getLateReturns()), "Trong khoảng đã chọn"),
                new StatCard("history", "violet", "Tổng tiền phạt", Formats.money(h.getTotalFine()), "Các phiếu đã trả"),
                new StatCard("alert-circle", "red", "Chưa thanh toán", Formats.money(h.getUnpaidFine()),
                        h.getUnpaidFine() > 0 ? "Thanh toán tại quầy thủ thư" : "Không có khoản nợ"));
        table.getItems().setAll(h.getLoans());
        table.setPrefHeight(42 + Math.max(2, h.getLoans().size()) * table.getFixedCellSize() + 2);
    }

    private Node fineCell(Loan l) {
        if (l.getFineAmount() <= 0) {
            return new Label("0đ");
        }
        Label amount = new Label(Formats.money(l.getFineAmount()));
        amount.getStyleClass().add("text-bold");
        Label state = l.getStatus() == LoanStatus.BORROWED ? Badges.of("Tạm tính", "warning")
                : l.isFinePaid() ? Badges.of("Đã thanh toán", "success") : Badges.of("Chưa thanh toán", "danger");
        amount.setMinWidth(Label.USE_PREF_SIZE);
        VBox box = new VBox(4, amount, state);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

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
