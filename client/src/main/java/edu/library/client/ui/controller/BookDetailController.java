package edu.library.client.ui.controller;

import edu.library.client.ui.AppContext;
import edu.library.client.ui.Async;
import edu.library.client.ui.component.Badges;
import edu.library.client.ui.component.BookCover;
import edu.library.client.ui.component.IconView;
import edu.library.common.AppConstants;
import edu.library.common.dto.BookDetailResult;
import edu.library.common.model.Book;
import edu.library.common.model.BookCopy;
import edu.library.common.model.CopyStatus;
import edu.library.common.model.Reservation;
import edu.library.common.model.ReservationStatus;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Màn Chi tiết sách: thông tin, tình trạng các bản sao và nút hành động phù hợp với người xem
 * (Mượn sách / Đặt trước / Đã mượn / đang trong hàng chờ).
 */
public class BookDetailController implements ShellAware {

    /** Hành động của nút chính, tùy trạng thái. */
    private enum Action { BORROW, RESERVE, VIEW_LOANS, VIEW_RESERVATIONS }

    private ShellController shell;
    private long bookId;
    private Action action;

    @FXML private VBox page;
    @FXML private StackPane coverHolder;
    @FXML private Label categoryChip;
    @FXML private HBox availabilityBadgeHolder;
    @FXML private Label titleLabel;
    @FXML private Label metaLabel;
    @FXML private Label descriptionLabel;
    @FXML private Label codeLabel;
    @FXML private Label isbnLabel;
    @FXML private Label publisherLabel;
    @FXML private Label yearLabel;
    @FXML private Label availableCountLabel;
    @FXML private Label totalCountLabel;
    @FXML private Label loanDaysLabel;
    @FXML private Label renewLabel;
    @FXML private Label waitingLabel;
    @FXML private HBox noticeBox;
    @FXML private IconView noticeIcon;
    @FXML private Label noticeLabel;
    @FXML private Button primaryButton;
    @FXML private HBox copiesBadgeHolder;
    @FXML private TableView<BookCopy> copiesTable;
    @FXML private TableColumn<BookCopy, String> codeColumn;
    @FXML private TableColumn<BookCopy, String> shelfColumn;
    @FXML private TableColumn<BookCopy, CopyStatus> statusColumn;
    @FXML private TableColumn<BookCopy, String> noteColumn;

    public BookDetailController(AppContext ctx) {
        // mọi thao tác qua shell
    }

    @FXML
    private void initialize() {
        page.setVisible(false); // hiện khi đã có dữ liệu
        copiesTable.setFixedCellSize(52);
        copiesTable.setPlaceholder(new Label("Đầu sách chưa có bản sao nào."));
        codeColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getCode()));
        shelfColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getShelfLocation()));
        statusColumn.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getStatus()));
        statusColumn.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(CopyStatus status, boolean empty) {
                super.updateItem(status, empty);
                setText(null);
                setGraphic(empty || status == null ? null : Badges.copyStatus(status));
            }
        });
        noteColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(noteFor(c.getValue())));
    }

    @Override
    public void setShell(ShellController shell) {
        this.shell = shell;
    }

    /** Tải chi tiết sách từ server (GET_BOOK_DETAIL). */
    public void load(long bookId) {
        this.bookId = bookId;
        shell.loading().show("Đang tải thông tin sách...");
        Async.run(() -> shell.client().getBookDetail(bookId), detail -> {
            shell.loading().hide();
            show(detail);
        }, error -> {
            shell.loading().hide();
            shell.handleError(error);
        });
    }

    private void show(BookDetailResult d) {
        Book b = d.getBook();
        coverHolder.getChildren().setAll(new BookCover(b.getTitle(), b.getCategory(), 180, 240));
        categoryChip.setText(b.getCategory());
        availabilityBadgeHolder.getChildren().setAll(Badges.availability(b.getAvailableCopies(), b.getTotalCopies()));
        titleLabel.setText(b.getTitle());
        metaLabel.setText("Tác giả: " + b.getAuthor()
                + (b.getPublisher() != null ? " · " + b.getPublisher() : "")
                + (b.getPublishYear() > 0 ? ", " + b.getPublishYear() : ""));
        descriptionLabel.setText(b.getDescription() == null ? "Chưa có mô tả." : b.getDescription());
        codeLabel.setText(b.getCode());
        isbnLabel.setText(orDash(b.getIsbn()));
        publisherLabel.setText(orDash(b.getPublisher()));
        yearLabel.setText(b.getPublishYear() > 0 ? String.valueOf(b.getPublishYear()) : "—");

        availableCountLabel.setText(String.valueOf(b.getAvailableCopies()));
        totalCountLabel.setText("/ " + b.getTotalCopies() + " bản có sẵn");
        loanDaysLabel.setText(d.getLoanDays() + " ngày");
        renewLabel.setText("Tối đa " + d.getMaxRenewals() + " lần");
        waitingLabel.setText(b.getWaitingCount() + " người");

        copiesTable.getItems().setAll(b.getCopies());
        copiesTable.setPrefHeight(42 + Math.max(1, b.getCopies().size()) * copiesTable.getFixedCellSize() + 2);
        long available = b.getCopies().stream().filter(BookCopy::isAvailable).count();
        copiesBadgeHolder.getChildren().setAll(Badges.of(available + " bản có sẵn", available > 0 ? "success" : "danger"));

        updateAction(d);
        page.setVisible(true);
    }

    /** Chọn thông báo + nút chính theo trạng thái của người xem. */
    private void updateAction(BookDetailResult d) {
        Reservation r = d.getMyReservation();
        hideNotice();
        primaryButton.getStyleClass().removeAll("btn-primary", "btn-secondary");
        if (d.isBorrowedByMe()) {
            showNotice("notice-info", "check-circle", "Bạn đang mượn một bản của sách này.");
            setButton(Action.VIEW_LOANS, "Đã mượn · Xem danh sách", "btn-secondary");
        } else if (r != null && r.getStatus() == ReservationStatus.READY) {
            showNotice("notice-success", "check-circle", "Sách đã sẵn sàng! Bản " + r.getCopyCode() + " đang được giữ cho bạn"
                    + (r.getExpireDate() != null ? " tới " + r.getExpireDate().format(AppConstants.DISPLAY_DATE) : "") + ".");
            setButton(Action.BORROW, "Nhận sách đang giữ", "btn-primary");
        } else if (r != null && r.getStatus() == ReservationStatus.WAITING) {
            showNotice("notice-warning", "clock", "Bạn đang ở vị trí thứ " + r.getQueuePosition() + " trong hàng chờ.");
            setButton(Action.VIEW_RESERVATIONS, "Xem đặt trước của tôi", "btn-secondary");
        } else if (d.getBook().getAvailableCopies() > 0) {
            setButton(Action.BORROW, "Mượn sách", "btn-primary");
        } else {
            showNotice("notice-warning", "info", "Hiện đã hết bản sao. Bạn có thể đặt trước để được giữ sách khi có người trả.");
            setButton(Action.RESERVE, "Đặt trước", "btn-primary");
        }
    }

    @FXML
    private void primaryAction() {
        switch (action) {
            case VIEW_LOANS -> shell.navigate(ShellController.Page.LOANS);
            case VIEW_RESERVATIONS -> shell.navigate(ShellController.Page.RESERVATIONS);
            case BORROW -> runAction("Đang mượn sách...", () -> shell.client().borrowBook(bookId).getMessage());
            case RESERVE -> runAction("Đang đặt trước...", () -> "Đặt trước thành công. Bạn đang ở vị trí thứ "
                    + shell.client().reserveBook(bookId).getQueuePosition() + " trong hàng chờ.");
        }
    }

    /** Chạy thao tác trên thread nền; {@code work} trả về thông báo thành công (từ server). */
    private void runAction(String loadingText, java.util.concurrent.Callable<String> work) {
        primaryButton.setDisable(true);
        shell.loading().show(loadingText);
        Async.run(work, successMessage -> {
            shell.loading().hide();
            primaryButton.setDisable(false);
            shell.toast().success(successMessage);
            load(bookId); // làm mới số bản còn
        }, error -> {
            shell.loading().hide();
            primaryButton.setDisable(false);
            shell.handleError(error);
            load(bookId); // dữ liệu có thể đã thay đổi (ví dụ bản sao vừa bị người khác mượn)
        });
    }

    @FXML
    private void back() {
        shell.navigate(ShellController.Page.SEARCH);
    }

    private void setButton(Action a, String text, String style) {
        action = a;
        primaryButton.setText(text);
        primaryButton.getStyleClass().add(style);
    }

    private void showNotice(String style, String icon, String text) {
        noticeBox.getStyleClass().removeAll("notice-info", "notice-success", "notice-warning");
        noticeBox.getStyleClass().add(style);
        noticeIcon.setName(icon);
        noticeLabel.setText(text);
        noticeBox.setVisible(true);
        noticeBox.setManaged(true);
    }

    private void hideNotice() {
        noticeBox.setVisible(false);
        noticeBox.setManaged(false);
    }

    private static String noteFor(BookCopy c) {
        if (c.getStatus() == CopyStatus.BORROWED && c.getExpectedReturnDate() != null) {
            return "Dự kiến trả " + c.getExpectedReturnDate().format(AppConstants.DISPLAY_DATE);
        }
        return orDash(c.getNote());
    }

    private static String orDash(String s) {
        return s == null || s.isBlank() ? "—" : s;
    }
}
