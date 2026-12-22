package edu.library.client.ui.controller.admin;

import edu.library.client.network.ApiException;
import edu.library.client.ui.AppContext;
import edu.library.client.ui.Async;
import edu.library.client.ui.Tables;
import edu.library.client.ui.component.Badges;
import edu.library.client.ui.component.FormDialog;
import edu.library.client.ui.controller.ShellAware;
import edu.library.client.ui.controller.ShellController;
import edu.library.common.dto.UserPage;
import edu.library.common.model.MemberType;
import edu.library.common.model.Role;
import edu.library.common.model.User;
import edu.library.common.model.UserStatus;
import edu.library.common.protocol.Response;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.LinkedHashMap;
import java.util.Map;

/** Quản lý tài khoản: danh sách có lọc/phân trang, thêm, sửa, khóa/mở khóa, xóa. */
public class UsersController implements ShellAware {

    private static final int PAGE_SIZE = 8;
    private static final Map<String, String> TYPES = new LinkedHashMap<>();
    private static final Map<String, String> STATUSES = new LinkedHashMap<>();
    /** Lựa chọn vai trò trong form (gộp Role + MemberType). */
    private static final String[] ROLE_OPTIONS = {"Học sinh", "Giáo viên", "Thủ thư"};

    static {
        TYPES.put("Tất cả vai trò", null);
        TYPES.put("Học sinh", "STUDENT");
        TYPES.put("Giáo viên", "TEACHER");
        TYPES.put("Thủ thư", "LIBRARIAN");
        STATUSES.put("Tất cả trạng thái", null);
        STATUSES.put("Đang hoạt động", "ACTIVE");
        STATUSES.put("Đã khóa", "LOCKED");
    }

    private ShellController shell;
    private int page = 1;
    private int maxLoans = 5;

    @FXML private TextField keywordField;
    @FXML private ComboBox<String> typeBox;
    @FXML private ComboBox<String> statusBox;
    @FXML private TableView<User> table;
    @FXML private TableColumn<User, User> codeColumn;
    @FXML private TableColumn<User, User> nameColumn;
    @FXML private TableColumn<User, User> roleColumn;
    @FXML private TableColumn<User, User> statusColumn;
    @FXML private TableColumn<User, User> loansColumn;
    @FXML private TableColumn<User, User> actionColumn;
    @FXML private Label rangeLabel;
    @FXML private Label pageLabel;
    @FXML private Button prevButton;
    @FXML private Button nextButton;

    public UsersController(AppContext ctx) {
    }

    @FXML
    private void initialize() {
        typeBox.getItems().setAll(TYPES.keySet());
        typeBox.getSelectionModel().selectFirst();
        statusBox.getItems().setAll(STATUSES.keySet());
        statusBox.getSelectionModel().selectFirst();
        typeBox.valueProperty().addListener((o, a, b) -> search());
        statusBox.valueProperty().addListener((o, a, b) -> search());

        table.setFixedCellSize(60);
        table.setPlaceholder(new Label("Không có tài khoản phù hợp."));
        Tables.nodeColumn(codeColumn, u -> new Label(u.getMemberCode()));
        Tables.nodeColumn(nameColumn, u -> Tables.twoLine(u.getFullName(), "@" + u.getUsername()));
        Tables.nodeColumn(roleColumn, u -> new Label(u.getDisplayRole()));
        Tables.nodeColumn(statusColumn, u -> u.isActive() ? Badges.of("Đang hoạt động", "success") : Badges.of("Đã khóa", "danger"));
        Tables.nodeColumn(loansColumn, u -> u.isLibrarian() ? new Label("—") : new Label(u.getActiveLoanCount() + " / " + maxLoans + " sách"));
        Tables.nodeColumn(actionColumn, u -> new HBox(2,
                Tables.iconButton("user", "Sửa thông tin", false, () -> editUser(u)),
                Tables.iconButton("lock", u.isActive() ? "Khóa tài khoản" : "Mở khóa", false, () -> toggleLock(u)),
                Tables.iconButton("x", "Xóa tài khoản", true, () -> deleteUser(u))));
    }

    @Override
    public void setShell(ShellController shell) {
        this.shell = shell;
        this.maxLoans = shell.client().getRules().getMaxActiveLoans();
        load();
    }

    @FXML
    private void search() {
        page = 1;
        load();
    }

    @FXML
    private void prevPage() {
        if (page > 1) {
            page--;
            load();
        }
    }

    @FXML
    private void nextPage() {
        page++;
        load();
    }

    private void load() {
        if (shell == null) {
            return;
        }
        String kw = keywordField.getText();
        String type = TYPES.get(typeBox.getValue());
        String status = STATUSES.get(statusBox.getValue());
        shell.loading().show("Đang tải tài khoản...");
        Async.run(() -> shell.client().listUsers(kw, type, status, page, PAGE_SIZE), this::show, e -> {
            shell.loading().hide();
            shell.handleError(e);
        });
    }

    private void show(UserPage p) {
        shell.loading().hide();
        table.getItems().setAll(p.getItems());
        table.setPrefHeight(42 + Math.max(3, p.getItems().size()) * table.getFixedCellSize() + 2);
        page = p.getPage();
        int from = p.getTotal() == 0 ? 0 : (p.getPage() - 1) * p.getPageSize() + 1;
        int to = (p.getPage() - 1) * p.getPageSize() + p.getItems().size();
        rangeLabel.setText("Hiển thị " + from + "–" + to + " trong " + p.getTotal() + " tài khoản");
        pageLabel.setText("Trang " + p.getPage() + " / " + p.getTotalPages());
        prevButton.setDisable(p.getPage() <= 1);
        nextButton.setDisable(p.getPage() >= p.getTotalPages());
    }

    // ----------------------------------------------------------------------
    // Thêm / sửa
    // ----------------------------------------------------------------------

    @FXML
    private void addUser() {
        openForm(null);
    }

    private void editUser(User u) {
        openForm(u);
    }

    /** Form dùng chung cho thêm (existing = null) và sửa. */
    private void openForm(User existing) {
        boolean creating = existing == null;
        TextField fullName = new TextField(creating ? "" : existing.getFullName());
        TextField username = new TextField(creating ? "" : existing.getUsername());
        username.setPromptText("vd: nguyenvana");
        username.setDisable(!creating);
        ComboBox<String> role = new ComboBox<>();
        role.getItems().setAll(ROLE_OPTIONS);
        role.setMaxWidth(Double.MAX_VALUE);
        role.setValue(creating ? ROLE_OPTIONS[0] : roleOption(existing));
        TextField className = new TextField(creating ? "" : nullToEmpty(existing.getClassName()));
        className.setPromptText("vd: 12A1 hoặc tổ Toán");
        TextField email = new TextField(creating ? "" : nullToEmpty(existing.getEmail()));
        TextField phone = new TextField(creating ? "" : nullToEmpty(existing.getPhone()));
        ComboBox<String> status = new ComboBox<>();
        status.getItems().setAll(UserStatus.ACTIVE.getLabel(), UserStatus.LOCKED.getLabel());
        status.setMaxWidth(Double.MAX_VALUE);
        status.setValue(creating || existing.isActive() ? UserStatus.ACTIVE.getLabel() : UserStatus.LOCKED.getLabel());
        PasswordField password = new PasswordField();
        password.setPromptText(creating ? "Ít nhất 6 ký tự" : "Để trống nếu không đổi");

        GridPane grid = new GridPane();
        grid.getStyleClass().add("form-grid");
        ColumnConstraints half = new ColumnConstraints();
        half.setPercentWidth(50);
        half.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(half, half);
        grid.add(field("Họ và tên", fullName), 0, 0);
        grid.add(field("Tên đăng nhập", username), 1, 0);
        grid.add(field("Vai trò", role), 0, 1);
        grid.add(field("Lớp / Đơn vị", className), 1, 1);
        grid.add(field("Email", email), 0, 2);
        grid.add(field("Số điện thoại", phone), 1, 2);
        grid.add(field(creating ? "Mật khẩu tạm thời" : "Đặt lại mật khẩu", password), 0, 3);
        if (!creating) {
            grid.add(field("Trạng thái", status), 1, 3);
        }

        FormDialog dialog = new FormDialog(creating ? "Thêm tài khoản mới" : "Chỉnh sửa tài khoản",
                creating ? "Tạo tài khoản cho học sinh, giáo viên hoặc thủ thư." : existing.getMemberCode() + " · @" + existing.getUsername(),
                grid, creating ? "Tạo tài khoản" : "Lưu thay đổi", d -> {
            User u = new User();
            if (!creating) {
                u.setId(existing.getId());
                u.setCreatedAt(existing.getCreatedAt());
                u.setBirthDate(existing.getBirthDate());
            }
            u.setUsername(username.getText());
            u.setFullName(fullName.getText());
            applyRole(u, role.getValue());
            u.setClassName(className.getText());
            u.setEmail(email.getText());
            u.setPhone(phone.getText());
            u.setStatus(UserStatus.LOCKED.getLabel().equals(status.getValue()) ? UserStatus.LOCKED : UserStatus.ACTIVE);
            String pw = password.getText();
            d.setBusy(true);
            Async.run(() -> creating ? shell.client().createUser(u, pw) : shell.client().updateUser(u, pw),
                    (Response res) -> {
                        d.close();
                        shell.toast().success(res.getMessage());
                        load();
                    }, e -> {
                        if (e instanceof ApiException api) {
                            d.showError(api.getMessage());
                        } else {
                            d.setBusy(false);
                            shell.handleError(e);
                        }
                    });
        });
        shell.showDialog(dialog);
        fullName.requestFocus();
    }

    private void toggleLock(User u) {
        boolean lock = u.isActive();
        shell.confirm("lock", lock ? "Khóa tài khoản?" : "Mở khóa tài khoản?",
                lock ? "“" + u.getFullName() + "” sẽ bị đăng xuất và không thể đăng nhập cho tới khi được mở khóa."
                        : "“" + u.getFullName() + "” sẽ có thể đăng nhập lại.",
                lock ? "Khóa tài khoản" : "Mở khóa", lock, () -> {
                    u.setStatus(lock ? UserStatus.LOCKED : UserStatus.ACTIVE);
                    run(() -> shell.client().updateUser(u, null),
                            lock ? "Tài khoản đã bị khóa và không thể đăng nhập." : "Đã mở khóa tài khoản.");
                });
    }

    private void deleteUser(User u) {
        shell.confirm("x", "Xóa tài khoản?",
                "Xóa vĩnh viễn “" + u.getFullName() + "” (" + u.getMemberCode() + "). Chỉ xóa được tài khoản chưa có lịch sử mượn sách.",
                "Xóa vĩnh viễn", true, () -> run(() -> shell.client().deleteUser(u.getId()), "Đã xóa tài khoản."));
    }

    private void run(java.util.concurrent.Callable<Response> work, String successMessage) {
        shell.loading().show("Đang xử lý...");
        Async.run(work, res -> {
            shell.loading().hide();
            shell.toast().success(successMessage);
            load();
        }, e -> {
            shell.loading().hide();
            shell.handleError(e);
            load();
        });
    }

    // ----------------------------------------------------------------------

    private static VBox field(String label, javafx.scene.Node input) {
        Label l = new Label(label);
        l.getStyleClass().add("field-label");
        return new VBox(6, l, input);
    }

    private static String roleOption(User u) {
        if (u.isLibrarian()) {
            return "Thủ thư";
        }
        return u.getMemberType() == MemberType.TEACHER ? "Giáo viên" : "Học sinh";
    }

    private static void applyRole(User u, String option) {
        switch (option == null ? "Học sinh" : option) {
            case "Thủ thư" -> {
                u.setRole(Role.LIBRARIAN);
                u.setMemberType(null);
            }
            case "Giáo viên" -> {
                u.setRole(Role.MEMBER);
                u.setMemberType(MemberType.TEACHER);
            }
            default -> {
                u.setRole(Role.MEMBER);
                u.setMemberType(MemberType.STUDENT);
            }
        }
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
