package edu.library.client.ui.controller;

import edu.library.client.network.ApiException;
import edu.library.client.network.ClientService;
import edu.library.client.network.ConnectionException;
import edu.library.client.network.ConnectionState;
import edu.library.client.ui.AppContext;
import edu.library.client.ui.Async;
import edu.library.client.ui.Navigator.Loaded;
import edu.library.client.ui.component.ConnectionBanner;
import edu.library.client.ui.component.IconView;
import edu.library.client.ui.component.LoadingOverlay;
import edu.library.client.ui.component.ModalDialog;
import edu.library.client.ui.component.Toast;
import edu.library.common.model.User;
import edu.library.common.protocol.ErrorCode;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Khung chính: sidebar, banner kết nối, toast, loading, hộp thoại hết phiên và điều hướng giữa các trang.
 */
public class ShellController {

    private static final Logger LOG = Logger.getLogger(ShellController.class.getName());

    /** Các trang theo sidebar Figma: 6 trang Thành viên + 6 trang Thủ thư (admin = true). */
    public enum Page {
        HOME("Trang chủ", "home", "home.fxml", false),
        SEARCH("Tìm kiếm sách", "search", "search.fxml", false),
        LOANS("Sách đang mượn", "book", "loans.fxml", false),
        RESERVATIONS("Đặt trước", "bookmark", "reservations.fxml", false),
        HISTORY("Lịch sử & tiền phạt", "history", "history.fxml", false),
        PROFILE("Hồ sơ cá nhân", "user", "profile.fxml", false),

        DASHBOARD("Tổng quan", "home", "admin/dashboard.fxml", true),
        USERS("Quản lý tài khoản", "users", "admin/users.fxml", true),
        BOOKS("Sách & bản sao", "layers", "admin/books.fxml", true),
        COUNTER("Quầy Mượn / Trả", "refresh", "admin/counter.fxml", true),
        OVERDUE("Quá hạn & đặt trước", "alert", "admin/overdue.fxml", true),
        MONITOR("Giám sát Server", "server", "admin/monitor.fxml", true);

        final String title;
        final String icon;
        final String fxml; // null = chưa làm
        final boolean admin;

        Page(String title, String icon, String fxml, boolean admin) {
            this.title = title;
            this.icon = icon;
            this.fxml = fxml;
            this.admin = admin;
        }
    }

    /** true = đang ở giao diện Quản trị (chỉ Thủ thư). */
    private boolean adminMode;

    private final AppContext ctx;
    private final ClientService client;
    private final Toast toast = new Toast();
    private final LoadingOverlay loading = new LoadingOverlay();
    private final ToggleGroup navGroup = new ToggleGroup();
    private final Map<Page, ToggleButton> navButtons = new EnumMap<>(Page.class);
    /** Giữ trang đã nạp để quay lại không mất trạng thái (ví dụ kết quả tìm kiếm). */
    private final Map<Page, Loaded<?>> pageCache = new EnumMap<>(Page.class);
    private ConnectionBanner banner;
    private boolean sessionDialogShown;

    private final Consumer<ConnectionState> stateListener = s -> Platform.runLater(() -> onConnectionState(s));
    private final Runnable sessionExpiredListener = () -> Platform.runLater(this::showSessionExpired);

    @FXML private StackPane root;
    @FXML private VBox sidebar;
    @FXML private Label sidebarTitle;
    @FXML private Label sectionLabel;
    @FXML private VBox modeSwitchHolder;
    @FXML private VBox navBox;
    @FXML private Label spaceLabel;
    @FXML private Label avatarLabel;
    @FXML private Label userNameLabel;
    @FXML private Label userRoleLabel;
    @FXML private VBox bannerHolder;
    @FXML private Label pageTitleLabel;
    @FXML private Label dateLabel;
    @FXML private Region statusDot;
    @FXML private Label statusLabel;
    @FXML private StackPane contentHolder;
    @FXML private ScrollPane contentScroll;

    public ShellController(AppContext ctx) {
        this.ctx = ctx;
        this.client = ctx.client();
    }

    @FXML
    private void initialize() {
        User user = client.getCurrentUser();
        userNameLabel.setText(user.getFullName());
        userRoleLabel.setText(user.getDisplayRole());
        avatarLabel.setText(initials(user.getFullName()));
        dateLabel.setText(formatToday());

        banner = new ConnectionBanner(this::retryConnection);
        bannerHolder.getChildren().add(banner);
        contentHolder.getChildren().add(loading);
        StackPane.setAlignment(toast, Pos.TOP_RIGHT);
        root.getChildren().add(toast);

        client.addStateListener(stateListener);
        client.addSessionExpiredListener(sessionExpiredListener);
        onConnectionState(client.getState());

        // Thủ thư vào thẳng giao diện Quản trị (sidebar tối), có nút chuyển sang Thành viên
        setAdminMode(user.isLibrarian());
    }

    /** Dựng lại sidebar theo chế độ và mở trang đầu tiên của chế độ đó. */
    private void setAdminMode(boolean admin) {
        adminMode = admin;
        User user = client.getCurrentUser();
        sidebar.getStyleClass().remove("sidebar-dark");
        if (admin) {
            sidebar.getStyleClass().add("sidebar-dark");
        }
        sidebarTitle.setText(admin ? "Quản trị thư viện" : "Thư viện trường");
        spaceLabel.setText(admin ? "Thủ thư · Quản trị viên"
                : user.isLibrarian() ? "Thủ thư · xem như Thành viên" : "Không gian của bạn");
        sectionLabel.setText(admin ? "QUẢN TRỊ" : "MENU");

        navBox.getChildren().clear();
        navButtons.clear();
        pageCache.clear();
        for (Page page : Page.values()) {
            if (page.admin != admin) {
                continue;
            }
            ToggleButton b = new ToggleButton(page.title, new IconView(page.icon, 18));
            b.getStyleClass().add("nav-item");
            b.setToggleGroup(navGroup);
            b.setMaxWidth(Double.MAX_VALUE);
            b.setOnAction(e -> {
                b.setSelected(true); // không cho bỏ chọn
                navigate(page);
            });
            navButtons.put(page, b);
            navBox.getChildren().add(b);
        }

        modeSwitchHolder.getChildren().clear();
        if (user.isLibrarian()) {
            Button sw = new Button(admin ? "Chuyển sang Thành viên" : "Chuyển sang Quản trị",
                    new IconView(admin ? "user" : "shield", 16));
            sw.getStyleClass().add("mode-switch");
            sw.setOnAction(e -> setAdminMode(!adminMode));
            modeSwitchHolder.getChildren().add(sw);
        }
        navigate(admin ? Page.DASHBOARD : Page.HOME);
    }

    /** Hiển thị hộp thoại (FormDialog, ModalDialog...) phủ lên toàn cửa sổ. */
    public void showDialog(javafx.scene.Node dialog) {
        root.getChildren().add(dialog);
    }

    // ----------------------------------------------------------------------
    // Điều hướng
    // ----------------------------------------------------------------------

    public void navigate(Page page) {
        ToggleButton nav = navButtons.get(page);
        if (nav != null) {
            nav.setSelected(true);
        }
        pageTitleLabel.setText(page.title);
        if (page.fxml == null) {
            showContent(buildPlaceholder(page));
            return;
        }
        // Trang Tìm kiếm được giữ lại (không mất kết quả); các trang khác nạp mới để luôn có dữ liệu mới nhất
        Loaded<?> loaded = page == Page.SEARCH
                ? pageCache.computeIfAbsent(page, p -> loadPage(p.fxml))
                : loadPage(page.fxml);
        showContent(loaded.root());
    }

    /** Hộp thoại xác nhận hai nút (Hủy / {@code confirmText}). */
    public void confirm(String icon, String title, String message, String confirmText, boolean danger, Runnable onConfirm) {
        root.getChildren().add(new ModalDialog(icon, title, message, confirmText, danger, "Hủy", onConfirm));
    }

    /** Mở màn Chi tiết sách (từ Tìm kiếm). */
    public void openBookDetail(long bookId) {
        Loaded<BookDetailController> loaded = loadPage("book-detail.fxml");
        pageTitleLabel.setText("Chi tiết sách");
        showContent(loaded.root());
        loaded.controller().load(bookId);
    }

    private <C> Loaded<C> loadPage(String fxml) {
        Loaded<C> loaded = ctx.navigator().load(fxml);
        if (loaded.controller() instanceof ShellAware aware) {
            aware.setShell(this);
        }
        return loaded;
    }

    private void showContent(Parent content) {
        contentScroll.setContent(content);
        contentScroll.setVvalue(0);
    }

    private Parent buildPlaceholder(Page page) {
        Label title = new Label(page.title);
        title.getStyleClass().add("h2");
        Label text = new Label("Màn hình này đang được phát triển.");
        text.getStyleClass().add("text-muted");
        text.setWrapText(true);
        StackPane icon = new StackPane(new IconView(page.icon, 28));
        icon.getStyleClass().add("placeholder-icon");
        VBox box = new VBox(icon, title, text);
        box.getStyleClass().add("placeholder-page");
        return box;
    }

    // ----------------------------------------------------------------------
    // Dịch vụ cho trang con
    // ----------------------------------------------------------------------

    public Toast toast() {
        return toast;
    }

    public LoadingOverlay loading() {
        return loading;
    }

    public ClientService client() {
        return client;
    }

    /** Cập nhật tên/vai trò trên sidebar (sau khi sửa hồ sơ). */
    public void refreshUserCard() {
        User user = client.getCurrentUser();
        if (user != null) {
            userNameLabel.setText(user.getFullName());
            userRoleLabel.setText(user.getDisplayRole());
        }
    }

    /**
     * Xử lý lỗi chung từ thao tác mạng:
     * CONFLICT → toast vàng "Xung đột dữ liệu"; UNAUTHORIZED → hộp thoại hết phiên (listener đã xử lý);
     * mất kết nối → toast đỏ + banner; lỗi khác → toast đỏ.
     */
    public void handleError(Throwable error) {
        if (error instanceof ApiException api) {
            if (api.getCode() == ErrorCode.UNAUTHORIZED) {
                return;
            }
            if (api.isConflict()) {
                toast.conflict(api.getMessage());
            } else {
                toast.error(api.getMessage());
            }
        } else if (error instanceof ConnectionException ce) {
            toast.error(ce.getMessage());
        } else {
            LOG.log(Level.SEVERE, "Lỗi không mong muốn", error);
            toast.error("Lỗi không mong muốn: " + error.getMessage());
        }
    }

    // ----------------------------------------------------------------------
    // Kết nối & phiên
    // ----------------------------------------------------------------------

    private void onConnectionState(ConnectionState state) {
        banner.update(state);
        statusDot.getStyleClass().removeAll("status-dot-ok", "status-dot-warn", "status-dot-fail");
        switch (state) {
            case CONNECTED -> {
                statusDot.getStyleClass().add("status-dot-ok");
                statusLabel.setText("Đã kết nối · " + client.getServerAddress());
            }
            case CONNECTING -> {
                statusDot.getStyleClass().add("status-dot-warn");
                statusLabel.setText("Đang kết nối...");
            }
            case DISCONNECTED -> {
                statusDot.getStyleClass().add("status-dot-fail");
                statusLabel.setText("Mất kết nối");
            }
        }
    }

    private void retryConnection() {
        Async.run(client::reconnectNow,
                () -> toast.success("Đã kết nối lại tới server."),
                this::handleError);
    }

    private void showSessionExpired() {
        if (sessionDialogShown) {
            return;
        }
        sessionDialogShown = true;
        root.getChildren().add(new ModalDialog("lock", "Phiên đăng nhập đã hết hạn",
                "Vì lý do bảo mật, vui lòng đăng nhập lại để tiếp tục sử dụng thư viện.",
                "Đăng nhập lại", this::backToLogin));
    }

    @FXML
    private void logout() {
        loading.show("Đang đăng xuất...");
        Async.run(client::logout, this::backToLogin, e -> backToLogin());
    }

    private void backToLogin() {
        client.removeStateListener(stateListener);
        client.removeSessionExpiredListener(sessionExpiredListener);
        ctx.navigator().showLogin();
    }

    // ----------------------------------------------------------------------

    /** Tên Việt: lấy chữ đầu của tên đệm cuối + tên ("Nguyễn Minh Anh" → "MA"). */
    public static String initials(String fullName) {
        String[] parts = fullName.trim().split("\\s+");
        int n = parts.length;
        String s = n >= 2 ? parts[n - 2].substring(0, 1) + parts[n - 1].substring(0, 1) : parts[0].substring(0, 1);
        return s.toUpperCase();
    }

    private static String formatToday() {
        LocalDate d = LocalDate.now();
        String[] days = {"Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy", "Chủ Nhật"};
        return days[d.getDayOfWeek().getValue() - 1] + ", " + d.format(edu.library.common.AppConstants.DISPLAY_DATE);
    }
}
