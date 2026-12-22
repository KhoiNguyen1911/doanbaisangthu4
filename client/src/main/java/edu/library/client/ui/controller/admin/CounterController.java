package edu.library.client.ui.controller.admin;

import edu.library.client.network.ApiException;
import edu.library.client.ui.AppContext;
import edu.library.client.ui.Async;
import edu.library.client.ui.Formats;
import edu.library.client.ui.component.Badges;
import edu.library.client.ui.component.IconView;
import edu.library.client.ui.controller.ShellAware;
import edu.library.client.ui.controller.ShellController;
import edu.library.common.dto.TransactionPreview;
import edu.library.common.dto.TransactionPreview.Mode;
import edu.library.common.model.User;
import edu.library.common.protocol.Response;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Quầy Mượn/Trả: Thủ thư nhập mã → PREVIEW_TRANSACTION (không ghi DB) → xác nhận BORROW/RETURN.
 * Server kiểm tra lại toàn bộ khi xác nhận; nếu bản sao vừa bị người khác mượn sẽ nhận CONFLICT
 * và màn hình tự làm mới bản xem trước.
 */
public class CounterController implements ShellAware {

    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private ShellController shell;
    private Mode mode = Mode.BORROW;
    private TransactionPreview current;

    @FXML private ToggleButton borrowTab;
    @FXML private ToggleButton returnTab;
    @FXML private Label formTitle;
    @FXML private VBox memberBox;
    @FXML private TextField memberField;
    @FXML private TextField copyField;
    @FXML private VBox recentList;
    @FXML private VBox previewBox;

    public CounterController(AppContext ctx) {
    }

    @FXML
    private void initialize() {
        ToggleGroup g = new ToggleGroup();
        borrowTab.setToggleGroup(g);
        returnTab.setToggleGroup(g);
        showEmpty();
        Label none = new Label("Chưa có giao dịch trong phiên này.");
        none.getStyleClass().addAll("text-muted", "text-small");
        recentList.getChildren().add(none);
    }

    @Override
    public void setShell(ShellController shell) {
        this.shell = shell;
        memberField.requestFocus();
    }

    @FXML
    private void selectBorrow() {
        switchMode(Mode.BORROW);
    }

    @FXML
    private void selectReturn() {
        switchMode(Mode.RETURN);
    }

    private void switchMode(Mode m) {
        mode = m;
        borrowTab.setSelected(m == Mode.BORROW);
        returnTab.setSelected(m == Mode.RETURN);
        memberBox.setVisible(m == Mode.BORROW);
        memberBox.setManaged(m == Mode.BORROW);
        formTitle.setText(m == Mode.BORROW ? "Cho mượn sách" : "Nhận trả sách");
        current = null;
        showEmpty();
        (m == Mode.BORROW ? memberField : copyField).requestFocus();
    }

    // ----------------------------------------------------------------------
    // Xem trước
    // ----------------------------------------------------------------------

    @FXML
    private void check() {
        String member = memberField.getText().trim();
        String copy = copyField.getText().trim();
        if (mode == Mode.BORROW && member.isEmpty()) {
            shell.toast().error("Vui lòng nhập mã thành viên.");
            memberField.requestFocus();
            return;
        }
        if (copy.isEmpty()) {
            shell.toast().error("Vui lòng nhập mã bản sao.");
            copyField.requestFocus();
            return;
        }
        Mode m = mode;
        shell.loading().show("Đang kiểm tra...");
        Async.run(() -> shell.client().previewTransaction(m, member, copy), p -> {
            shell.loading().hide();
            if (m == mode) {
                current = p;
                showPreview(p);
            }
        }, e -> {
            shell.loading().hide();
            current = null;
            showEmpty();
            shell.handleError(e);
        });
    }

    private void showEmpty() {
        Label l = new Label("Nhập mã và kiểm tra để xem trước giao dịch.");
        l.getStyleClass().add("text-muted");
        VBox box = new VBox(10, new IconView("search", 36), l);
        box.getStyleClass().add("empty-state");
        previewBox.getChildren().setAll(box);
    }

    private void showPreview(TransactionPreview p) {
        previewBox.getChildren().clear();
        User m = p.getMember();
        int max = shell.client().getRules().getMaxActiveLoans();

        // --- Thành viên
        Label avatar = new Label(ShellController.initials(m.getFullName()));
        StackPane av = new StackPane(avatar);
        av.getStyleClass().add("avatar");
        Label name = new Label(m.getFullName());
        name.getStyleClass().add("h3");
        Label role = new Label(m.getMemberCode() + " · " + m.getDisplayRole());
        role.getStyleClass().addAll("text-muted", "text-small");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox memberRow = new HBox(12, av, new VBox(2, name, role), sp,
                Badges.of("Đang mượn " + m.getActiveLoanCount() + "/" + max, m.getActiveLoanCount() >= max ? "danger" : "info"));
        memberRow.setAlignment(Pos.CENTER_LEFT);
        VBox memberSection = section("THÀNH VIÊN", memberRow);
        if (p.getUnpaidFine() > 0) {
            memberSection.getChildren().add(kv("Tiền phạt chưa thanh toán", Formats.money(p.getUnpaidFine())));
        }
        previewBox.getChildren().add(memberSection);

        // --- Bản sao
        Label title = new Label(p.getCopy().getBookTitle());
        title.getStyleClass().add("h3");
        title.setWrapText(true);
        Region sp2 = new Region();
        HBox.setHgrow(sp2, Priority.ALWAYS);
        HBox copyRow = new HBox(10, new VBox(2, title, sub(p.getCopy().getCode() + " · "
                + (p.getCopy().getShelfLocation() == null ? "Chưa xếp kệ" : p.getCopy().getShelfLocation()))),
                sp2, Badges.copyStatus(p.getCopy().getStatus()));
        copyRow.setAlignment(Pos.CENTER_LEFT);
        previewBox.getChildren().add(section("BẢN SAO", copyRow));

        // --- Chi tiết giao dịch
        CheckBox finePaid = new CheckBox("Xác nhận thu tiền phạt tại quầy");
        CheckBox damaged = new CheckBox("Sách bị hỏng khi trả (đánh dấu “Hỏng”)");
        if (p.getMode() == Mode.BORROW) {
            previewBox.getChildren().add(section("GIAO DỊCH",
                    kv("Ngày mượn", Formats.date(java.time.LocalDate.now())),
                    kv("Hạn trả dự kiến", Formats.date(p.getExpectedDueDate()))));
        } else {
            VBox details = section("GIAO DỊCH",
                    kv("Ngày mượn", Formats.date(p.getLoan().getBorrowDate())),
                    kv("Hạn trả", Formats.date(p.getLoan().getDueDate())),
                    kv("Quá hạn", p.getOverdueDays() > 0 ? p.getOverdueDays() + " ngày" : "Không"));
            if (p.getFineAmount() > 0) {
                Label total = new Label(Formats.money(p.getFineAmount()));
                total.getStyleClass().add("preview-total");
                Region s3 = new Region();
                HBox.setHgrow(s3, Priority.ALWAYS);
                HBox fineRow = new HBox(new Label("Tiền phạt"), s3, total);
                fineRow.setAlignment(Pos.CENTER_LEFT);
                details.getChildren().addAll(fineRow, finePaid);
            }
            details.getChildren().add(damaged);
            previewBox.getChildren().add(details);
            if (p.getNextReservationName() != null) {
                previewBox.getChildren().add(notice("notice-info", "bookmark",
                        "Sau khi trả, sách sẽ được giữ cho " + p.getNextReservationName() + " (đầu hàng chờ đặt trước)."));
            }
        }

        if (!p.isCanProceed()) {
            previewBox.getChildren().add(notice("notice-warning", "alert", "Không thể cho mượn: " + p.getBlockReason()));
        }

        Button confirm = new Button(p.getMode() == Mode.BORROW ? "Xác nhận cho mượn" : "Xác nhận nhận trả");
        confirm.getStyleClass().addAll("btn-primary", "btn-lg");
        confirm.setMaxWidth(Double.MAX_VALUE);
        confirm.setDisable(!p.isCanProceed());
        confirm.setOnAction(e -> execute(p, finePaid.isSelected(), damaged.isSelected()));
        previewBox.getChildren().add(confirm);
    }

    // ----------------------------------------------------------------------
    // Thực hiện
    // ----------------------------------------------------------------------

    private void execute(TransactionPreview p, boolean finePaid, boolean damaged) {
        shell.loading().show(p.getMode() == Mode.BORROW ? "Đang cho mượn..." : "Đang nhận trả...");
        String code = p.getCopy().getCode();
        Async.run(() -> p.getMode() == Mode.BORROW
                        ? shell.client().counterBorrow(p.getMember().getId(), code)
                        : shell.client().counterReturn(code, finePaid, damaged),
                (Response res) -> {
                    shell.loading().hide();
                    shell.toast().success(res.getMessage());
                    addRecent(p);
                    copyField.clear();
                    current = null;
                    showEmpty();
                    copyField.requestFocus();
                }, e -> {
                    shell.loading().hide();
                    if (e instanceof ApiException api && api.isConflict()) {
                        shell.toast().conflict(api.getMessage() + " Dữ liệu đã được làm mới.");
                        check(); // làm mới bản xem trước theo dữ liệu mới nhất
                    } else {
                        shell.handleError(e);
                    }
                });
    }

    private void addRecent(TransactionPreview p) {
        if (recentList.getChildren().size() == 1 && recentList.getChildren().get(0) instanceof Label l
                && l.getText().startsWith("Chưa có")) {
            recentList.getChildren().clear();
        }
        Label line = new Label(LocalTime.now().format(HM) + "  " + (p.getMode() == Mode.BORROW ? "Mượn" : "Trả")
                + " · " + p.getCopy().getCode() + " · " + p.getMember().getFullName());
        line.getStyleClass().add("text-small");
        recentList.getChildren().add(0, line);
        if (recentList.getChildren().size() > 6) {
            recentList.getChildren().remove(6);
        }
    }

    // ----------------------------------------------------------------------

    private static VBox section(String caption, Node... content) {
        Label c = new Label(caption);
        c.getStyleClass().add("eyebrow");
        VBox box = new VBox(8, c);
        box.getChildren().addAll(content);
        box.getStyleClass().add("preview-section");
        return box;
    }

    private static HBox kv(String key, String value) {
        Label k = new Label(key);
        k.getStyleClass().add("preview-key");
        Label v = new Label(value);
        v.getStyleClass().add("preview-value");
        Region s = new Region();
        HBox.setHgrow(s, Priority.ALWAYS);
        HBox row = new HBox(k, s, v);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static Label sub(String text) {
        Label l = new Label(text);
        l.getStyleClass().addAll("text-muted", "text-small");
        return l;
    }

    private static HBox notice(String style, String icon, String text) {
        Label l = new Label(text);
        l.setWrapText(true);
        HBox.setHgrow(l, Priority.ALWAYS);
        HBox box = new HBox(8, new IconView(icon, 16), l);
        box.getStyleClass().addAll("notice", style);
        return box;
    }
}
