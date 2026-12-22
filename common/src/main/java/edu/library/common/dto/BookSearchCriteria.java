package edu.library.common.dto;

/**
 * Điều kiện tìm kiếm sách (data của SEARCH_BOOK). Mọi trường đều tùy chọn.
 * Tìm kiếm không phân biệt hoa/thường và dấu tiếng Việt.
 */
public class BookSearchCriteria {

    /** Từ khóa áp dụng cho trường nào. */
    public enum Field { ALL, TITLE, AUTHOR, ISBN }

    public enum Sort { RELEVANCE, TITLE, NEWEST, MOST_AVAILABLE }

    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    private String keyword;
    private Field field = Field.ALL;
    /** Lọc chính xác theo tác giả (từ combobox "Tất cả tác giả"). */
    private String author;
    /** Lọc chính xác theo thể loại. */
    private String category;
    private Integer yearFrom;
    private Integer yearTo;
    /** "Chỉ hiện sách còn" – chỉ lấy đầu sách có ít nhất 1 bản AVAILABLE. */
    private boolean onlyAvailable;
    private Sort sort = Sort.RELEVANCE;
    /** Trang, bắt đầu từ 1. */
    private int page = 1;
    private int pageSize = DEFAULT_PAGE_SIZE;

    public BookSearchCriteria() {
    }

    public static BookSearchCriteria keyword(String keyword) {
        BookSearchCriteria c = new BookSearchCriteria();
        c.keyword = keyword;
        return c;
    }

    /** Chuẩn hóa giá trị không hợp lệ về mặc định (server gọi trước khi truy vấn). */
    public void sanitize() {
        if (field == null) field = Field.ALL;
        if (sort == null) sort = Sort.RELEVANCE;
        if (page < 1) page = 1;
        if (pageSize < 1) pageSize = DEFAULT_PAGE_SIZE;
        if (pageSize > MAX_PAGE_SIZE) pageSize = MAX_PAGE_SIZE;
    }

    public String getKeyword() { return keyword; }
    public BookSearchCriteria setKeyword(String keyword) { this.keyword = keyword; return this; }
    public Field getField() { return field; }
    public BookSearchCriteria setField(Field field) { this.field = field; return this; }
    public String getAuthor() { return author; }
    public BookSearchCriteria setAuthor(String author) { this.author = author; return this; }
    public String getCategory() { return category; }
    public BookSearchCriteria setCategory(String category) { this.category = category; return this; }
    public Integer getYearFrom() { return yearFrom; }
    public BookSearchCriteria setYearFrom(Integer yearFrom) { this.yearFrom = yearFrom; return this; }
    public Integer getYearTo() { return yearTo; }
    public BookSearchCriteria setYearTo(Integer yearTo) { this.yearTo = yearTo; return this; }
    public boolean isOnlyAvailable() { return onlyAvailable; }
    public BookSearchCriteria setOnlyAvailable(boolean onlyAvailable) { this.onlyAvailable = onlyAvailable; return this; }
    public Sort getSort() { return sort; }
    public BookSearchCriteria setSort(Sort sort) { this.sort = sort; return this; }
    public int getPage() { return page; }
    public BookSearchCriteria setPage(int page) { this.page = page; return this; }
    public int getPageSize() { return pageSize; }
    public BookSearchCriteria setPageSize(int pageSize) { this.pageSize = pageSize; return this; }
}
