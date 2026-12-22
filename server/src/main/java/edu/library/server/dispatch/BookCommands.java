package edu.library.server.dispatch;

import edu.library.common.dto.BookSearchCriteria;
import edu.library.common.protocol.Command;
import edu.library.common.protocol.Response;
import edu.library.server.service.BookService;

/** Ánh xạ lệnh SEARCH_BOOK, GET_BOOK_DETAIL → BookService. */
public final class BookCommands {

    private BookCommands() {
    }

    public static void register(RequestDispatcher d, BookService books) {
        // data: BookSearchCriteria {keyword, field, author, category, yearFrom, yearTo, onlyAvailable, sort, page, pageSize}
        d.register(Command.SEARCH_BOOK, ctx ->
                Response.ok(books.search(ctx.request().dataAs(BookSearchCriteria.class))));

        // data: {bookId}
        d.register(Command.GET_BOOK_DETAIL, ctx ->
                Response.ok(books.getDetail(ctx.request().getLong("bookId", -1), ctx.user())));
    }
}
