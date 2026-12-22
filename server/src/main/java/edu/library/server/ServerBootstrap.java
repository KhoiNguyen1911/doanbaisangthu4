package edu.library.server;

import edu.library.common.AppConstants;
import edu.library.server.concurrency.LockRegistry;
import edu.library.server.config.ServerConfig;
import edu.library.server.core.LibraryServer;
import edu.library.server.core.SessionManager;
import edu.library.server.dao.BookDao;
import edu.library.server.dao.CopyDao;
import edu.library.server.dao.FineDao;
import edu.library.server.dao.LoanDao;
import edu.library.server.dao.ReservationDao;
import edu.library.server.dao.UserDao;
import edu.library.server.db.Database;
import edu.library.server.dao.StatsDao;
import edu.library.server.dispatch.AdminCommands;
import edu.library.server.dispatch.AuthCommands;
import edu.library.server.dispatch.BookCommands;
import edu.library.server.dispatch.LoanCommands;
import edu.library.server.dispatch.RequestDispatcher;
import edu.library.server.service.AuthService;
import edu.library.server.service.BookService;
import edu.library.server.service.CatalogService;
import edu.library.server.service.ReportService;
import edu.library.server.service.UserAdminService;
import edu.library.server.service.LoanService;
import edu.library.server.service.ReservationService;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Lắp ráp các thành phần server (DB → DAO → Service → Dispatcher → LibraryServer).
 * Dùng chung cho ServerMain, cửa sổ Giám sát và test.
 */
public final class ServerBootstrap {

    /** Chu kỳ quét các lượt giữ sách quá hạn nhận. */
    private static final long EXPIRE_JOB_SECONDS = 60;

    private final ServerConfig config;
    private final Database database;
    private final SessionManager sessions;
    private final LockRegistry locks = new LockRegistry();
    private final LibraryServer server;
    private final AuthService authService;
    private final BookService bookService;
    private final LoanService loanService;
    private final ReservationService reservationService;
    private final UserAdminService userAdminService;
    private final CatalogService catalogService;
    private final ReportService reportService;
    private final ScheduledExecutorService scheduler;

    private ServerBootstrap(ServerConfig config, Clock clock) throws Exception {
        this.config = config;
        this.database = new Database(config.getDbUrl(), config.getDbUser(), config.getDbPassword());
        database.initialize(config.isSeedIfEmpty());

        this.sessions = new SessionManager(Duration.ofMinutes(AppConstants.SESSION_IDLE_TIMEOUT_MINUTES));

        UserDao userDao = new UserDao();
        BookDao bookDao = new BookDao();
        CopyDao copyDao = new CopyDao();
        LoanDao loanDao = new LoanDao();
        ReservationDao reservationDao = new ReservationDao();
        FineDao fineDao = new FineDao();
        var rules = config.getRules();

        this.authService = new AuthService(database, userDao, sessions, rules);
        this.bookService = new BookService(database, bookDao, copyDao, loanDao, reservationDao, rules);
        this.reservationService = new ReservationService(database, reservationDao, copyDao, loanDao, bookDao,
                userDao, locks, rules, clock);
        this.loanService = new LoanService(database, loanDao, copyDao, reservationDao, fineDao, userDao,
                reservationService, locks, rules, clock);

        RequestDispatcher dispatcher = new RequestDispatcher(sessions);
        AuthCommands.register(dispatcher, authService);
        BookCommands.register(dispatcher, bookService);
        LoanCommands.register(dispatcher, loanService, reservationService);
        this.userAdminService = new UserAdminService(database, userDao, sessions);
        this.catalogService = new CatalogService(database, bookDao, copyDao, bookService, reservationService, locks);
        this.reportService = new ReportService(database, new StatsDao(), loanDao, reservationDao, userDao,
                copyDao, bookDao, fineDao, rules, clock);
        AdminCommands.register(dispatcher, userAdminService, catalogService, reportService);
        AuthCommands.registerSignup(dispatcher, userAdminService);

        this.server = new LibraryServer(dispatcher, sessions, config.getThreadPoolSize());
        // SERVER_STATS cần chính đối tượng server nên đăng ký sau cùng
        dispatcher.register(edu.library.common.protocol.Command.SERVER_STATS,
                ctx -> edu.library.common.protocol.Response.ok(server.snapshot()));

        // Job nền: lượt "Sẵn sàng nhận" quá hạn → Hết hạn, chuyển sách cho người kế tiếp
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "reservation-expiry");
            t.setDaemon(true);
            return t;
        });
        scheduler.scheduleWithFixedDelay(reservationService::expireOverdueReservations,
                0, EXPIRE_JOB_SECONDS, TimeUnit.SECONDS);
    }

    /** Khởi tạo DB và các service (chưa mở cổng – gọi {@link LibraryServer#start(int)}). */
    public static ServerBootstrap create(ServerConfig config) throws Exception {
        return new ServerBootstrap(config, Clock.systemDefaultZone());
    }

    /** Dùng cho test: điều khiển "hôm nay" bằng Clock. */
    public static ServerBootstrap create(ServerConfig config, Clock clock) throws Exception {
        return new ServerBootstrap(config, clock);
    }

    /** Dừng server và job nền (gọi khi thoát ứng dụng / kết thúc test). */
    public void shutdown() {
        server.stop();
        scheduler.shutdownNow();
        try {
            scheduler.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public ServerConfig getConfig() { return config; }
    public Database getDatabase() { return database; }
    public SessionManager getSessions() { return sessions; }
    public LockRegistry getLocks() { return locks; }
    public LibraryServer getServer() { return server; }
    public AuthService getAuthService() { return authService; }
    public BookService getBookService() { return bookService; }
    public LoanService getLoanService() { return loanService; }
    public ReservationService getReservationService() { return reservationService; }
    public UserAdminService getUserAdminService() { return userAdminService; }
    public CatalogService getCatalogService() { return catalogService; }
    public ReportService getReportService() { return reportService; }
}
