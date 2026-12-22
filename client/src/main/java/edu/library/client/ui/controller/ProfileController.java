package edu.library.client.ui.controller;

import edu.library.client.ui.AppContext;
import edu.library.client.ui.Async;
import edu.library.client.ui.Formats;
import edu.library.client.ui.component.Badges;
import edu.library.common.AppConstants;
import edu.library.common.model.User;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/** Màn "Hồ sơ cá nhân": sửa email/SĐT/ngày sinh (UPDATE_PROFILE) và đổi mật khẩu (CHANGE_PASSWORD). */
public class ProfileController implements ShellAware {

    private static final int MIN_PASSWORD = 6;

    private ShellController shell;

    @FXML private Label avatarLabel;
    @FXML private Label nameLabel;
    @FXML private Label roleLabel;
    @FXML private HBox statusBadgeHolder;
    @FXML private Label memberCodeLabel;
    @FXML private Label usernameInfoLabel;
    @FXML private Label createdLabel;
    @FXML private TextField fullNameField;
    @FXML private TextField classField;
    @FXML private TextField emailField;
    @FXML private TextField phoneField;
    @FXML private DatePicker birthDatePicker;
    @FXML private Button saveButton;
    @FXML private PasswordField oldPasswordField;
    @FXML private PasswordField newPasswordField;
    @FXML private PasswordField confirmPasswordField;
    @FXML private Label passwordError;
    @FXML private Button changePasswordButton;

    public ProfileController(AppContext ctx) {
    }

    @FXML
    private void initialize() {
        // DatePicker hiển thị dd/MM/yyyy
        birthDatePicker.setConverter(new StringConverter<>() {
            @Override
            public String toString(LocalDate d) {
                return d == null ? "" : d.format(AppConstants.DISPLAY_DATE);
            }

            @Override
            public LocalDate fromString(String s) {
                try {
                    return s == null || s.isBlank() ? null : LocalDate.parse(s.trim(), AppConstants.DISPLAY_DATE);
                } catch (DateTimeParseException e) {
                    return null;
                }
            }
        });
    }

    @Override
    public void setShell(ShellController shell) {
        this.shell = shell;
        fill(shell.client().getCurrentUser());
    }

    private void fill(User u) {
        avatarLabel.setText(ShellController.initials(u.getFullName()));
        nameLabel.setText(u.getFullName());
        roleLabel.setText(u.getDisplayRole());
        statusBadgeHolder.getChildren().setAll(u.isActive()
                ? Badges.of("Tài khoản đang hoạt động", "success") : Badges.of("Đã khóa", "danger"));
        memberCodeLabel.setText(u.getMemberCode());
        usernameInfoLabel.setText(u.getUsername());
        createdLabel.setText(u.getCreatedAt() == null ? "—" : Formats.date(u.getCreatedAt().toLocalDate()));
        fullNameField.setText(u.getFullName());
        classField.setText(u.getClassName() == null ? "" : u.getClassName());
        emailField.setText(u.getEmail() == null ? "" : u.getEmail());
        phoneField.setText(u.getPhone() == null ? "" : u.getPhone());
        birthDatePicker.setValue(u.getBirthDate());
    }

    @FXML
    private void saveProfile() {
        // Lấy giá trị đang gõ dở trong ô ngày
        birthDatePicker.setValue(birthDatePicker.getConverter().fromString(birthDatePicker.getEditor().getText()));
        String email = emailField.getText();
        String phone = phoneField.getText();
        LocalDate birth = birthDatePicker.getValue();
        saveButton.setDisable(true);
        shell.loading().show("Đang lưu...");
        Async.run(() -> shell.client().updateProfile(email, phone, birth), updated -> {
            shell.loading().hide();
            saveButton.setDisable(false);
            fill(updated);
            shell.refreshUserCard();
            shell.toast().success("Đã lưu thay đổi hồ sơ.");
        }, error -> {
            shell.loading().hide();
            saveButton.setDisable(false);
            shell.handleError(error);
        });
    }

    @FXML
    private void changePassword() {
        passwordError.setText("");
        String oldPw = oldPasswordField.getText();
        String newPw = newPasswordField.getText();
        if (oldPw.isEmpty() || newPw.isEmpty()) {
            passwordError.setText("Vui lòng nhập mật khẩu hiện tại và mật khẩu mới.");
            return;
        }
        if (newPw.length() < MIN_PASSWORD) {
            passwordError.setText("Mật khẩu mới phải có ít nhất " + MIN_PASSWORD + " ký tự.");
            return;
        }
        if (!newPw.equals(confirmPasswordField.getText())) {
            passwordError.setText("Xác nhận mật khẩu mới không khớp.");
            return;
        }
        changePasswordButton.setDisable(true);
        shell.loading().show("Đang đổi mật khẩu...");
        Async.run(() -> shell.client().changePassword(oldPw, newPw), () -> {
            shell.loading().hide();
            changePasswordButton.setDisable(false);
            oldPasswordField.clear();
            newPasswordField.clear();
            confirmPasswordField.clear();
            shell.toast().success("Đổi mật khẩu thành công. Các phiên đăng nhập khác đã bị đăng xuất.");
        }, error -> {
            shell.loading().hide();
            changePasswordButton.setDisable(false);
            if (error instanceof edu.library.client.network.ApiException api) {
                passwordError.setText(api.getMessage());
            } else {
                shell.handleError(error);
            }
        });
    }
}
