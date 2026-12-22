package edu.library.client.ui;

import edu.library.client.network.ClientService;
import javafx.stage.Stage;

/** Khởi tạo Navigator + AppContext và hiển thị màn Đăng nhập. */
public final class AppBootstrap {

    private AppBootstrap() {
    }

    public static AppContext start(Stage stage, ClientService clientService) {
        Navigator navigator = new Navigator(stage);
        AppContext context = new AppContext(clientService, navigator);
        navigator.setContext(context);
        navigator.showLogin();
        return context;
    }
}
