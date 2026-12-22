package edu.library.server.dispatch;

import edu.library.common.dto.BookSearchCriteria;
import edu.library.common.dto.TransactionPreview;
import edu.library.common.model.Book;
import edu.library.common.model.CopyStatus;
import edu.library.common.model.User;
import edu.library.common.protocol.Command;
import edu.library.common.protocol.CrudAction;
import edu.library.common.protocol.Request;
import edu.library.common.protocol.Response;
import edu.library.server.service.CatalogService;
import edu.library.server.service.ReportService;
import edu.library.server.service.ServiceException;
import edu.library.server.service.UserAdminService;

/**
 * Lệnh quản trị (chỉ Thủ thư – dispatcher đã kiểm tra quyền dựa trên Command.isLibrarianOnly()).
 * CRUD_* nhận data.action = LIST | GET | CREATE | UPDATE | DELETE.
 */
public final class AdminCommands {

    private AdminCommands() {
    }

    public static void register(RequestDispatcher d, UserAdminService userAdmin, CatalogService catalog, ReportService reports) {

        // CRUD_USER: LIST {keyword, type, status, page, pageSize} | GET {id}
        //            CREATE {user, password} | UPDATE {user, newPassword?} | DELETE {id}
        d.register(Command.CRUD_USER, ctx -> {
            Request r = ctx.request();
            return switch (action(r)) {
                case LIST -> Response.ok(userAdmin.list(r.getString("keyword"), r.getString("type"),
                        r.getString("status"), r.getInt("page", 1), r.getInt("pageSize", 10)));
                case GET -> Response.ok(userAdmin.get(r.getLong("id", -1)));
                case CREATE -> Response.ok("Đã tạo tài khoản thành viên mới.",
                        userAdmin.create(r.getObject("user", User.class), r.getString("password")));
                case UPDATE -> Response.ok("Thông tin tài khoản đã được cập nhật.",
                        userAdmin.update(ctx.user(), r.getObject("user", User.class), r.getString("newPassword")));
                case DELETE -> {
                    userAdmin.delete(ctx.user(), r.getLong("id", -1));
                    yield Response.ok("Đã xóa tài khoản.", null);
                }
            };
        });

        // CRUD_BOOK: LIST {...BookSearchCriteria} | GET {id} | CREATE {book} | UPDATE {book} | DELETE {id}
        d.register(Command.CRUD_BOOK, ctx -> {
            Request r = ctx.request();
            return switch (action(r)) {
                case LIST -> Response.ok(catalog.listBooks(r.dataAs(BookSearchCriteria.class)));
                case GET -> Response.ok(catalog.getBook(r.getLong("id", -1)));
                case CREATE -> Response.ok("Đầu sách mới đã được thêm vào thư viện.", catalog.createBook(r.getObject("book", Book.class)));
                case UPDATE -> Response.ok("Đã cập nhật đầu sách.", catalog.updateBook(r.getObject("book", Book.class)));
                case DELETE -> {
                    catalog.deleteBook(r.getLong("id", -1));
                    yield Response.ok("Đã xóa đầu sách.", null);
                }
            };
        });

        // CRUD_COPY: LIST {bookId} | CREATE {bookId, code?, shelfLocation, note}
        //            UPDATE {id, shelfLocation, note, status} | DELETE {id}
        d.register(Command.CRUD_COPY, ctx -> {
            Request r = ctx.request();
            return switch (action(r)) {
                case LIST, GET -> Response.ok(catalog.listCopies(r.getLong("bookId", -1)));
                case CREATE -> {
                    var c = catalog.createCopy(r.getLong("bookId", -1), r.getString("code"),
                            r.getString("shelfLocation"), r.getString("note"));
                    yield Response.ok("Đã thêm bản sao " + c.getCode() + "."
                            + (c.getStatus() == CopyStatus.RESERVED ? " Bản sao được giữ ngay cho người đầu hàng chờ." : ""), c);
                }
                case UPDATE -> {
                    String s = r.getString("status");
                    CopyStatus status;
                    try {
                        status = s == null ? null : CopyStatus.valueOf(s);
                    } catch (IllegalArgumentException e) {
                        throw ServiceException.badRequest("Trạng thái không hợp lệ.");
                    }
                    yield Response.ok("Đã cập nhật bản sao.", catalog.updateCopy(r.getLong("id", -1),
                            r.getString("shelfLocation"), r.getString("note"), status));
                }
                case DELETE -> {
                    catalog.deleteCopy(r.getLong("id", -1));
                    yield Response.ok("Đã xóa bản sao.", null);
                }
            };
        });

        d.register(Command.DASHBOARD, ctx -> Response.ok(reports.dashboard()));
        d.register(Command.LIST_OVERDUE, ctx -> Response.ok(reports.overdue()));
        d.register(Command.LIST_RESERVATIONS, ctx -> Response.ok(reports.reservationQueues()));

        // PREVIEW_TRANSACTION {mode: BORROW|RETURN, memberCode?, copyCode}
        d.register(Command.PREVIEW_TRANSACTION, ctx -> {
            Request r = ctx.request();
            TransactionPreview.Mode mode;
            try {
                mode = TransactionPreview.Mode.valueOf(String.valueOf(r.getString("mode")));
            } catch (IllegalArgumentException e) {
                throw ServiceException.badRequest("Loại giao dịch phải là BORROW hoặc RETURN.");
            }
            return Response.ok(reports.preview(mode, r.getString("memberCode"), r.getString("copyCode")));
        });
    }

    private static CrudAction action(Request r) throws ServiceException {
        String a = r.getString("action");
        try {
            return CrudAction.valueOf(a == null ? "LIST" : a.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw ServiceException.badRequest("Hành động không hợp lệ: " + a);
        }
    }
}
