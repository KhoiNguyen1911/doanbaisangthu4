package edu.library.common.dto;

import edu.library.common.model.Book;

import java.util.ArrayList;
import java.util.List;

/** Kết quả SEARCH_BOOK: một trang kết quả + danh sách giá trị cho các combobox lọc. */
public class BookSearchResult {
    private List<Book> items = new ArrayList<>();
    /** Tổng số đầu sách thỏa điều kiện (mọi trang). */
    private int total;
    private int page;
    private int pageSize;
    /** Tất cả thể loại / tác giả hiện có – để client đổ vào combobox lọc. */
    private List<String> categories = new ArrayList<>();
    private List<String> authors = new ArrayList<>();

    public BookSearchResult() {
    }

    public BookSearchResult(List<Book> items, int total, int page, int pageSize,
                            List<String> categories, List<String> authors) {
        this.items = items;
        this.total = total;
        this.page = page;
        this.pageSize = pageSize;
        this.categories = categories;
        this.authors = authors;
    }

    public int getTotalPages() {
        return pageSize <= 0 ? 1 : Math.max(1, (total + pageSize - 1) / pageSize);
    }

    public List<Book> getItems() { return items; }
    public int getTotal() { return total; }
    public int getPage() { return page; }
    public int getPageSize() { return pageSize; }
    public List<String> getCategories() { return categories; }
    public List<String> getAuthors() { return authors; }
}
