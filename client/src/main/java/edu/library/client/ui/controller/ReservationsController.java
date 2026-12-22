package edu.library.client.ui.controller;

import edu.library.client.ui.AppContext;
import edu.library.client.ui.Async;
import edu.library.client.ui.Formats;
import edu.library.client.ui.component.Badges;
import edu.library.client.ui.component.BookCover;
import edu.library.client.ui.component.IconView;
import edu.library.common.model.Reservation;
import edu.library.common.model.ReservationStatus;
import edu.library.common.protocol.Response;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;

/** Màn "Đặt trước": READY → nhận sách (tạo phiếu mượn); WAITING → xem vị trí, hủy. */
public class ReservationsController implements ShellAware {

    private ShellController shell;

    @FXML private VBox list;
    @FXML private VBox emptyState;

    public ReservationsController(AppContext ctx) {
    }

    @Override
    public void setShell(ShellController shell) {
        this.shell = shell;
        load();
    }

    private void load() {
        shell.loading().show("Đang tải đặt trước...");
        Async.run(() -> shell.client().myReservations(), this::show, error -> {
            shell.loading().hide();
            shell.handleError(error);
        });
    }

    private void show(List<Reservation> reservations) {
        shell.loading().hide();
        list.getChildren().setAll(reservations.stream().map(this::card).toList());
        emptyState.setVisible(reservations.isEmpty());
        emptyState.setManaged(reservations.isEmpty());
    }

    private Node card(Reservation r) {
        boolean ready = r.getStatus() == ReservationStatus.READY;

        Label title = new Label(r.getBookTitle());
        title.getStyleClass().add("h3");
        Label author = new Label(r.getBookAuthor());
        author.getStyleClass().add("text-muted");
        Label reservedAt = new Label("Đặt lúc " + (r.getReservedAt() == null ? "—"
                : r.getReservedAt().format(edu.library.common.AppConstants.DISPLAY_DATE_TIME)));
        reservedAt.getStyleClass().addAll("text-muted", "text-small");
        HBox badges = new HBox(8, Badges.reservationStatus(r.getStatus()));
        VBox info = new VBox(6, badges, title, author, reservedAt);
        HBox.setHgrow(info, Priority.ALWAYS);

        VBox right = new VBox(8);
        right.setAlignment(Pos.CENTER_RIGHT);
        right.setMinWidth(260);
        if (ready) {
            Label until = new Label("Nhận trước " + Formats.date(r.getExpireDate()));
            until.getStyleClass().addAll("text-bold", "text-success");
            Label copy = new Label("Bản " + r.getCopyCode() + " đang được giữ tại quầy");
            copy.getStyleClass().addAll("text-muted", "text-small");
            Button collect = new Button("Xác nhận nhận sách");
            collect.getStyleClass().add("btn-success");
            collect.setGraphic(new IconView("check-circle", 16));
            collect.setOnAction(e -> collect(r));
            Button cancel = cancelButton(r);
            HBox buttons = new HBox(8, cancel, collect);
            buttons.setAlignment(Pos.CENTER_RIGHT);
            right.getChildren().addAll(until, copy, buttons);
        } else {
            Label pos = new Label("#" + r.getQueuePosition());
            pos.getStyleClass().add("queue-number");
            Label caption = new Label("Vị trí thứ " + r.getQueuePosition() + " · Hàng chờ " + r.getQueueSize() + " người");
            caption.getStyleClass().add("queue-caption");
            right.getChildren().addAll(pos, caption, cancelButton(r));
        }

        HBox card = new HBox(new BookCover(r.getBookTitle(), "", 64, 86), info, right);
        card.getStyleClass().addAll("card", "reservation-card");
        if (ready) {
            card.getStyleClass().add("ready");
        }
        return card;
    }

    private Button cancelButton(Reservation r) {
        Button b = new Button("Hủy đặt trước");
        b.getStyleClass().addAll("btn-ghost", "btn-sm");
        b.setOnAction(e -> shell.confirm("bookmark", "Hủy đặt trước?",
                "Bạn sẽ mất vị trí trong hàng chờ của “" + r.getBookTitle() + "”"
                        + (r.getStatus() == ReservationStatus.READY ? " và bản sao đang giữ sẽ được chuyển cho người kế tiếp." : "."),
                "Hủy đặt trước", true, () -> cancel(r)));
        return b;
    }

    /** Nhận sách đang được giữ → tạo phiếu mượn (BORROW với copyId). */
    private void collect(Reservation r) {
        shell.loading().show("Đang tạo phiếu mượn...");
        Async.run(() -> shell.client().borrowCopy(r.getCopyId()), (Response res) -> {
            shell.loading().hide();
            shell.toast().success(res.getMessage());
            load();
        }, error -> {
            shell.loading().hide();
            shell.handleError(error);
            load();
        });
    }

    private void cancel(Reservation r) {
        shell.loading().show("Đang hủy...");
        Async.run(() -> shell.client().cancelReservation(r.getId()), () -> {
            shell.loading().hide();
            shell.toast().success("Đã hủy đặt trước “" + r.getBookTitle() + "”.");
            load();
        }, error -> {
            shell.loading().hide();
            shell.handleError(error);
            load();
        });
    }

    @FXML
    private void goSearch() {
        shell.navigate(ShellController.Page.SEARCH);
    }
}
