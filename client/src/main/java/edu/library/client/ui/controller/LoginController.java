package edu.library.client.ui.controller;

import edu.library.client.network.ApiException;
import edu.library.client.network.ClientService;
import edu.library.client.network.ConnectionException;
import edu.library.client.ui.AppContext;
import edu.library.client.ui.Async;
import edu.library.client.ui.component.IconView;
import edu.library.common.AppConstants;
import edu.library.common.model.Role;
import edu.library.common.protocol.ErrorCode;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.util.Duration;

import java.util.prefs.Preferences;

/**
 * Màn Đăng nhập. Không chứa logic mạng: chỉ gọi ClientService qua Async (thread nền).
 */
public class LoginController {

    private static final String ROLE_MEMBER = "Thành viên (Học sinh / Giáo viên)";
    private static final String ROLE_LIBRARIAN = "Thủ thư (Admin)";
    private static final String PREF_REMEMBER = "remember";
    private static final String PREF_USERNAME = "username";
    private static final String PREF_ROLE = "role";
    private static final String PREF_SERVER = "server";

    private final AppContext ctx;
    private final ClientService client;
    private final PauseTransition serverCheckDelay = new PauseTransition(Duration.millis(700));
    private long serverCheckSeq;

    @FXML private ComboBox<String> roleBox;
    @FXML private HBox usernameGroup;
    @FXML private TextField usernameField;
    @FXML private HBox passwordGroup;
    @FXML private PasswordField passwordField;
    @FXML private TextField passwordVisibleField;
    @FXML private IconView eyeIcon;
    @FXML private TextField serverField;
    @FXML private Label serverBadge;
    @FXML private CheckBox rememberBox;
    @FXML private HBox messageBox;
    @FXML private IconView messageIcon;
    @FXML private Label messageLabel;
    @FXML private Button loginButton;
    @FXML private Label footerLabel;

    public LoginController(AppContext ctx) {
        this.ctx = ctx;
        this.client = ctx.client();
    }

    @FXML
    private void initialize() {
        footerLabel.setText("© 2025 " + AppConstants.APP_NAME + " · Phiên bản " + AppConstants.APP_VERSION);
        roleBox.getItems().setAll(ROLE_MEMBER, ROLE_LIBRARIAN);

        // Ô mật khẩu hiện/ẩn dùng chung nội dung
        passwordVisibleField.textProperty().bindBidirectional(passwordField.textProperty());

        Preferences p = ctx.prefs();
        boolean remember = p.getBoolean(PREF_REMEMBER, false);
        rememberBox.setSelected(remember);
        roleBox.getSelectionModel().select(remember && Role.LIBRARIAN.name().equals(p.get(PREF_ROLE, ""))
                ? ROLE_LIBRARIAN : ROLE_MEMBER);
        usernameField.setText(remember ? p.get(PREF_USERNAME, "") : "");
        serverField.setText(p.get(PREF_SERVER, AppConstants.DEFAULT_HOST + ":" + AppConstants.DEFAULT_PORT));

        // Xóa trạng thái lỗi khi người dùng gõ lại
        usernameField.textProperty().addListener((o, a, b) -> clearInvalid(usernameGroup));
        passwordField.textProperty().addListener((o, a, b) -> clearInvalid(passwordGroup));

        // Kiểm tra server (badge "Khả dụng") khi sửa địa chỉ, có trễ để không ping mỗi phím gõ
        serverCheckDelay.setOnFinished(e -> checkServer());
        serverField.textProperty().addListener((o, a, b) -> {
            setServerBadge("Đang kiểm tra", "server-badge-checking");
            serverCheckDelay.playFromStart();
        });
        checkServer();

        Platform.runLater(() -> (usernameField.getText().isEmpty() ? usernameField : passwordField).requestFocus());
    }

    // ----------------------------------------------------------------------
    // Đăng nhập
    // ----------------------------------------------------------------------

    @FXML
    private void login() {
        hideMessage();
        String username = usernameField.getText().trim();
        String password = passwordField.getText();
        if (username.isEmpty()) {
            markInvalid(usernameGroup);
            showError("Vui lòng nhập tên đăng nhập.");
            usernameField.requestFocus();
            return;
        }
        if (password.isEmpty()) {
            markInvalid(passwordGroup);
            showError("Mật khẩu không được để trống.");
            passwordField.requestFocus();
            return;
        }
        ServerAddress address;
        try {
            address = ServerAddress.parse(serverField.getText());
        } catch (IllegalArgumentException e) {
            markInvalid(serverField.getParent() instanceof HBox h ? h : null);
            showError(e.getMessage());
            return;
        }
        Role role = ROLE_LIBRARIAN.equals(roleBox.getValue()) ? Role.LIBRARIAN : Role.MEMBER;

        serverCheckDelay.stop();
        serverCheckSeq++; // bỏ qua kết quả kiểm tra server còn đang chạy
        setBusy(true);
        Async.run(() -> {
            client.setServer(address.host(), address.port());
            return client.login(username, password, role);
        }, result -> {
            savePreferences(username, role, address);
            ctx.navigator().showMain();
        }, error -> {
            setBusy(false);
            if (error instanceof ApiException api) {
                if (api.getCode() == ErrorCode.UNAUTHORIZED) {
                    markInvalid(passwordGroup);
                    passwordField.selectAll();
                    passwordField.requestFocus();
                }
                showError(api.getMessage());
            } else if (error instanceof ConnectionException ce) {
                setServerBadge("Không kết nối", "server-badge-fail");
                showError(ce.getMessage() + " Kiểm tra địa chỉ server và chắc chắn server đang chạy.");
            } else {
                showError("Có lỗi xảy ra: " + error.getMessage());
            }
        });
    }

    private void savePreferences(String username, Role role, ServerAddress address) {
        Preferences p = ctx.prefs();
        p.put(PREF_SERVER, address.toString());
        p.putBoolean(PREF_REMEMBER, rememberBox.isSelected());
        if (rememberBox.isSelected()) {
            p.put(PREF_USERNAME, username);
            p.put(PREF_ROLE, role.name());
        } else {
            p.remove(PREF_USERNAME);
            p.remove(PREF_ROLE);
        }
    }

    // ----------------------------------------------------------------------
    // Kiểm tra server
    // ----------------------------------------------------------------------

    private void checkServer() {
        ServerAddress address;
        try {
            address = ServerAddress.parse(serverField.getText());
        } catch (IllegalArgumentException e) {
            setServerBadge("Sai địa chỉ", "server-badge-fail");
            return;
        }
        long seq = ++serverCheckSeq;
        setServerBadge("Đang kiểm tra", "server-badge-checking");
        Async.run(() -> ClientService.probe(address.host(), address.port()), () -> {
            if (seq == serverCheckSeq) {
                setServerBadge("Khả dụng", "server-badge-ok");
            }
        }, error -> {
            if (seq == serverCheckSeq) {
                setServerBadge("Không kết nối", "server-badge-fail");
            }
        });
    }

    private void setServerBadge(String text, String styleClass) {
        serverBadge.setText(text);
        serverBadge.getStyleClass().removeAll("server-badge-ok", "server-badge-fail", "server-badge-checking");
        serverBadge.getStyleClass().add(styleClass);
    }

    // ----------------------------------------------------------------------
    // Tiện ích giao diện
    // ----------------------------------------------------------------------

    @FXML
    private void togglePassword() {
        boolean show = !passwordVisibleField.isVisible();
        passwordVisibleField.setVisible(show);
        passwordField.setVisible(!show);
        eyeIcon.setName(show ? "eye-off" : "eye");
        (show ? passwordVisibleField : passwordField).requestFocus();
        (show ? passwordVisibleField : passwordField).end();
    }

    @FXML
    private void openRegister() {
        // Lưu địa chỉ server đang nhập để màn Đăng ký dùng lại
        ctx.prefs().put(PREF_SERVER, serverField.getText().trim());
        ctx.navigator().showRegister();
    }

    /** Sau khi đăng ký: điền sẵn tên đăng nhập, chọn vai trò Thành viên và hiện thông báo thành công. */
    public void prefill(String username, String message) {
        roleBox.getSelectionModel().select(ROLE_MEMBER);
        usernameField.setText(username);
        showMessage(message, "notice-success", "check-circle");
        Platform.runLater(passwordField::requestFocus);
    }

    @FXML
    private void forgotPassword() {
        showInfo("Vui lòng liên hệ thủ thư để được cấp lại mật khẩu tạm thời.");
    }

    private void setBusy(boolean busy) {
        loginButton.setDisable(busy);
        loginButton.setText(busy ? "Đang đăng nhập..." : "Đăng nhập");
        usernameField.setDisable(busy);
        passwordField.setDisable(busy);
        passwordVisibleField.setDisable(busy);
        roleBox.setDisable(busy);
        serverField.setDisable(busy);
    }

    private void showError(String text) {
        showMessage(text, "form-error", "alert-circle");
    }

    private void showInfo(String text) {
        showMessage(text, "notice-info", "info");
    }

    private void showMessage(String text, String style, String icon) {
        messageBox.getStyleClass().removeAll("form-error", "notice", "notice-info", "notice-success");
        messageBox.getStyleClass().add(style);
        if (style.startsWith("notice")) {
            messageBox.getStyleClass().add("notice");
        }
        messageIcon.setName(icon);
        messageLabel.setText(text);
        messageBox.setVisible(true);
        messageBox.setManaged(true);
    }

    private void hideMessage() {
        messageBox.setVisible(false);
        messageBox.setManaged(false);
    }

    private static void markInvalid(HBox group) {
        if (group != null && !group.getStyleClass().contains("invalid")) {
            group.getStyleClass().add("invalid");
        }
    }

    private static void clearInvalid(HBox group) {
        group.getStyleClass().remove("invalid");
    }

    /** Địa chỉ server dạng "host:port" (thiếu port thì dùng 8080). */
    record ServerAddress(String host, int port) {
        static ServerAddress parse(String text) {
            String s = text == null ? "" : text.trim();
            if (s.isEmpty()) {
                throw new IllegalArgumentException("Vui lòng nhập địa chỉ server.");
            }
            int idx = s.lastIndexOf(':');
            if (idx < 0) {
                return new ServerAddress(s, AppConstants.DEFAULT_PORT);
            }
            String host = s.substring(0, idx).trim();
            try {
                int port = Integer.parseInt(s.substring(idx + 1).trim());
                if (host.isEmpty() || port < 1 || port > 65535) {
                    throw new NumberFormatException();
                }
                return new ServerAddress(host, port);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Địa chỉ server không hợp lệ (ví dụ 192.168.1.10:8080).");
            }
        }

        @Override
        public String toString() {
            return host + ":" + port;
        }
    }
}
