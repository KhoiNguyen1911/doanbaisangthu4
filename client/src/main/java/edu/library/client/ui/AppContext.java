package edu.library.client.ui;

import edu.library.client.network.ClientService;

import java.util.prefs.Preferences;

/**
 * Các đối tượng dùng chung cho mọi controller (truyền qua constructor nhờ controllerFactory của FXMLLoader).
 */
public class AppContext {

    private final ClientService clientService;
    private final Navigator navigator;
    /** Lưu "Ghi nhớ đăng nhập": tên đăng nhập, vai trò, địa chỉ server (KHÔNG lưu mật khẩu). */
    private final Preferences prefs = Preferences.userNodeForPackage(AppContext.class);

    public AppContext(ClientService clientService, Navigator navigator) {
        this.clientService = clientService;
        this.navigator = navigator;
    }

    public ClientService client() {
        return clientService;
    }

    public Navigator navigator() {
        return navigator;
    }

    public Preferences prefs() {
        return prefs;
    }
}
