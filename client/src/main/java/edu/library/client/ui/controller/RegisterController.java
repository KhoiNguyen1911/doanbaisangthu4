package edu.library.client.ui.controller;

import edu.library.client.network.ApiException;
import edu.library.client.network.ClientService;
import edu.library.client.network.ConnectionException;
import edu.library.client.ui.AppContext;
import edu.library.client.ui.Async;
import edu.library.common.AppConstants;
import edu.library.common.model.MemberType;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;

import java.util.regex.Pattern;

/**
 * Màn Đăng ký thành viên. Kiểm tra dữ liệu ngay trên form, rồi gửi REGISTER qua ClientService (thread nền).
 * Server kiểm tra lại toàn bộ và luôn tạo tài khoản Thành viên.
 */
public class RegisterController {

    private static final String STUDENT = "Học sinh";
    private static final String TEACHER = "Giáo viên";
    private static final Pattern USERNAME = Pattern.compile("^[a-z0-9._]{3,30}$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final int MIN_PASSWORD = 6;

    private final AppContext ctx;
    private final ClientService client;

    @FXML private HBox fullNameGroup;
    @FXML private TextField fullNameField;
    @FXML private ComboBox<String> typeBox;
    @FXML private Label classLabel;
    @FXML private HBox classGroup;
    @FXML private TextField classField;
    @FXML private TextField emailField;
    @FXML private TextField phoneField;
    @FXML private HBox usernameGroup;
    @FXML private TextField usernameField;
    @FXML private HBox passwordGroup;
    @FXML private PasswordField passwordField;
    @FXML private HBox confirmGroup;
    @FXML private PasswordField confirmField;
    @FXML private TextField serverField;
    @FXML private HBox messageBox;
    @FXML private Label messageLabel;
    @FXML private Button registerButton;

    public RegisterController(AppContext ctx) {
        this.ctx = ctx;
        this.client = ctx.client();
    }

    @FXML
    private void initialize() {
        typeBox.getItems().setAll(STUDENT, TEACHER);
        typeBox.getSelectionModel().selectFirst();
        typeBox.valueProperty().addListener((o, a, b) -> {
            boolean teacher = TEACHER.equals(b);
            classLabel.setText(teacher ? "Tổ / đơn vị *" : "Lớp *");
            classField.setPromptText(teacher ? "vd: Tổ Toán" : "vd: 10A1");
        });
        serverField.setText(ctx.prefs().get("server", AppConstants.DEFAULT_HOST + ":" + AppConstants.DEFAULT_PORT));

        // Gợi ý tên đăng nhập không dấu từ họ tên ("Nguyễn Văn An" → "nguyenvanan")
        fullNameField.textProperty().addListener((o, a, b) -> {
            String suggestion = edu.library.common.util.TextUtil.normalize(a).replace(" ", "");
            if (usernameField.getText().isEmpty() || usernameField.getText().equals(suggestion)) {
                usernameField.setText(edu.library.common.util.TextUtil.normalize(b).replace(" ", ""));
            }
        });
        for (HBox g : new HBox[]{fullNameGroup, classGroup, usernameGroup, passwordGroup, confirmGroup}) {
            g.getChildren().stream().filter(n -> n instanceof TextField).map(n -> (TextField) n)
                    .forEach(f -> f.textProperty().addListener((o, a, b) -> g.getStyleClass().remove("invalid")));
        }
        Platform.runLater(fullNameField::requestFocus);
    }

    @FXML
    private void register() {
        hideMessage();
        String fullName = fullNameField.getText().trim();
        String className = classField.getText().trim();
        String username = usernameField.getText().trim().toLowerCase();
        String email = emailField.getText().trim();
        String phone = phoneField.getText().trim();
        String password = passwordField.getText();

        if (fullName.isEmpty()) {
            fail(fullNameGroup, "Vui lòng nhập họ và tên.");
            return;
        }
        if (className.isEmpty()) {
            fail(classGroup, TEACHER.equals(typeBox.getValue()) ? "Vui lòng nhập tổ / đơn vị." : "Vui lòng nhập lớp.");
            return;
        }
        if (!email.isEmpty() && !EMAIL.matcher(email).matches()) {
            showError("Email không hợp lệ.");
            emailField.requestFocus();
            return;
        }
        if (!USERNAME.matcher(username).matches()) {
            fail(usernameGroup, "Tên đăng nhập 3–30 ký tự, chỉ gồm chữ thường không dấu, số, dấu chấm hoặc gạch dưới.");
            return;
        }
        if (password.length() < MIN_PASSWORD) {
            fail(passwordGroup, "Mật khẩu phải có ít nhất " + MIN_PASSWORD + " ký tự.");
            return;
        }
        if (!password.equals(confirmField.getText())) {
            fail(confirmGroup, "Mật khẩu nhập lại không khớp.");
            return;
        }
        LoginController.ServerAddress address;
        try {
            address = LoginController.ServerAddress.parse(serverField.getText());
        } catch (IllegalArgumentException e) {
            showError(e.getMessage());
            return;
        }
        MemberType type = TEACHER.equals(typeBox.getValue()) ? MemberType.TEACHER : MemberType.STUDENT;

        setBusy(true);
        Async.run(() -> {
            client.setServer(address.host(), address.port());
            return client.register(fullName, username, password, type, className, email, phone);
        }, message -> {
            ctx.prefs().put("server", address.toString());
            ctx.navigator().showLogin(username, message);
        }, error -> {
            setBusy(false);
            if (error instanceof ApiException api) {
                if (api.getMessage().contains("Tên đăng nhập")) {
                    usernameGroup.getStyleClass().add("invalid");
                    usernameField.requestFocus();
                }
                showError(api.getMessage());
            } else if (error instanceof ConnectionException ce) {
                showError(ce.getMessage() + " Kiểm tra địa chỉ server và chắc chắn server đang chạy.");
            } else {
                showError("Có lỗi xảy ra: " + error.getMessage());
            }
        });
    }

    @FXML
    private void backToLogin() {
        ctx.navigator().showLogin();
    }

    private void fail(HBox group, String message) {
        if (!group.getStyleClass().contains("invalid")) {
            group.getStyleClass().add("invalid");
        }
        group.getChildren().stream().filter(n -> n instanceof TextField).findFirst().ifPresent(n -> n.requestFocus());
        showError(message);
    }

    private void showError(String text) {
        messageLabel.setText(text);
        messageBox.setVisible(true);
        messageBox.setManaged(true);
    }

    private void hideMessage() {
        messageBox.setVisible(false);
        messageBox.setManaged(false);
    }

    private void setBusy(boolean busy) {
        registerButton.setDisable(busy);
        registerButton.setText(busy ? "Đang tạo tài khoản..." : "Tạo tài khoản");
    }
}
