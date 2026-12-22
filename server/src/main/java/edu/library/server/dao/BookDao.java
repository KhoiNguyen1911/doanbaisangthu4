package edu.library.server.dao;

import edu.library.common.dto.BookSearchCriteria;
import edu.library.common.model.Book;
import edu.library.common.util.TextUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Truy cập bảng books (kèm số bản sao tính sẵn). */
public class BookDao {

    /** SELECT đầu sách + 3 cột đếm: tổng bản (trừ hỏng), bản có sẵn, số người đang chờ. */
    private static final String SELECT_WITH_COUNTS = """
            SELECT b.id, b.isbn, b.title, b.author, b.category, b.publisher, b.publish_year, b.description,
                   (SELECT COUNT(*) FROM book_copies c WHERE c.book_id = b.id AND c.status <> 'DAMAGED')   AS total_copies,
                   (SELECT COUNT(*) FROM book_copies c WHERE c.book_id = b.id AND c.status = 'AVAILABLE')  AS available_copies,
                   (SELECT COUNT(*) FROM reservations r WHERE r.book_id = b.id AND r.status = 'WAITING')   AS waiting_count
            FROM books b
            """;

    /** Kết quả một trang tìm kiếm. */
    public record Page(List<Book> items, int total) {
    }

    public Optional<Book> findById(Connection conn, long id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(SELECT_WITH_COUNTS + " WHERE b.id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    /**
     * Tìm kiếm có lọc, sắp xếp, phân trang. Câu SQL được ghép từ các mảnh CỐ ĐỊNH;
     * giá trị người dùng luôn đi qua tham số '?' nên không thể chèn SQL.
     */
    public Page search(Connection conn, BookSearchCriteria c) throws SQLException {
        c.sanitize();
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();

        String kw = TextUtil.normalize(c.getKeyword());
        if (!kw.isEmpty()) {
            String like = "%" + JdbcUtil.escapeLike(kw) + "%";
            switch (c.getField()) {
                case TITLE -> where.append(" AND b.title_norm LIKE ? ESCAPE '\\'");
                case AUTHOR -> where.append(" AND b.author_norm LIKE ? ESCAPE '\\'");
                case ISBN -> where.append(" AND LOWER(ISNULL(b.isbn, '')) LIKE ? ESCAPE '\\'");
                case ALL -> where.append(" AND (b.title_norm LIKE ? ESCAPE '\\' OR b.author_norm LIKE ? ESCAPE '\\'"
                        + " OR LOWER(ISNULL(b.isbn, '')) LIKE ? ESCAPE '\\' OR b.category_norm LIKE ? ESCAPE '\\')");
            }
            int n = c.getField() == BookSearchCriteria.Field.ALL ? 4 : 1;
            for (int i = 0; i < n; i++) {
                params.add(like);
            }
        }
        if (!TextUtil.isBlank(c.getAuthor())) {
            where.append(" AND b.author = ?");
            params.add(c.getAuthor().trim());
        }
        if (!TextUtil.isBlank(c.getCategory())) {
            where.append(" AND b.category = ?");
            params.add(c.getCategory().trim());
        }
        if (c.getYearFrom() != null) {
            where.append(" AND b.publish_year >= ?");
            params.add(c.getYearFrom());
        }
        if (c.getYearTo() != null) {
            where.append(" AND b.publish_year <= ?");
            params.add(c.getYearTo());
        }
        if (c.isOnlyAvailable()) {
            where.append(" AND EXISTS (SELECT 1 FROM book_copies c WHERE c.book_id = b.id AND c.status = 'AVAILABLE')");
        }

        int total;
        try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM books b" + where)) {
            JdbcUtil.bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                total = rs.next() ? rs.getInt(1) : 0;
            }
        }

        // ORDER BY chỉ chọn từ danh sách cố định
        List<Object> pageParams = new ArrayList<>(params);
        String orderBy = switch (c.getSort()) {
            case TITLE -> " ORDER BY b.title_norm, b.id";
            case NEWEST -> " ORDER BY b.publish_year DESC, b.id DESC";
            case MOST_AVAILABLE -> " ORDER BY available_copies DESC, b.title_norm";
            case RELEVANCE -> {
                if (kw.isEmpty()) {
                    yield " ORDER BY b.title_norm, b.id";
                }
                // Ưu tiên: tên bắt đầu bằng từ khóa → tên chứa từ khóa → khớp trường khác
                pageParams.add(JdbcUtil.escapeLike(kw) + "%");
                pageParams.add("%" + JdbcUtil.escapeLike(kw) + "%");
                yield " ORDER BY CASE WHEN b.title_norm LIKE ? ESCAPE '\\' THEN 0"
                        + " WHEN b.title_norm LIKE ? ESCAPE '\\' THEN 1 ELSE 2 END, b.title_norm, b.id";
            }
        };
        // SQL Server: OFFSET <bỏ qua> ROWS FETCH NEXT <lấy> ROWS ONLY (bắt buộc có ORDER BY)
        pageParams.add((c.getPage() - 1) * c.getPageSize());
        pageParams.add(c.getPageSize());

        List<Book> items = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(SELECT_WITH_COUNTS + where + orderBy + " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY")) {
            JdbcUtil.bind(ps, pageParams);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    items.add(map(rs));
                }
            }
        }
        return new Page(items, total);
    }

    // ---------------- Quản trị đầu sách ----------------

    public long insert(Connection conn, Book b) throws SQLException {
        String sql = "INSERT INTO books (isbn, title, author, category, publisher, publish_year, description, title_norm, author_norm, category_norm)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS)) {
            bindBook(ps, b);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    public int update(Connection conn, Book b) throws SQLException {
        String sql = "UPDATE books SET isbn = ?, title = ?, author = ?, category = ?, publisher = ?, publish_year = ?, description = ?,"
                + " title_norm = ?, author_norm = ?, category_norm = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bindBook(ps, b);
            ps.setLong(11, b.getId());
            return ps.executeUpdate();
        }
    }

    private static void bindBook(PreparedStatement ps, Book b) throws SQLException {
        ps.setString(1, b.getIsbn());
        ps.setString(2, b.getTitle());
        ps.setString(3, b.getAuthor());
        ps.setString(4, b.getCategory());
        ps.setString(5, b.getPublisher());
        if (b.getPublishYear() > 0) {
            ps.setInt(6, b.getPublishYear());
        } else {
            ps.setNull(6, java.sql.Types.INTEGER);
        }
        ps.setString(7, b.getDescription());
        // Cột tìm kiếm không dấu
        ps.setString(8, TextUtil.normalize(b.getTitle()));
        ps.setString(9, TextUtil.normalize(b.getAuthor()));
        ps.setString(10, TextUtil.normalize(b.getCategory()));
    }

    /** Xóa đầu sách cùng các bản sao (chỉ gọi khi đã kiểm tra không có lịch sử mượn/đặt). */
    public void deleteWithCopies(Connection conn, long bookId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM book_copies WHERE book_id = ?")) {
            ps.setLong(1, bookId);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM books WHERE id = ?")) {
            ps.setLong(1, bookId);
            ps.executeUpdate();
        }
    }

    /** Số phiếu mượn + đặt trước từng có của đầu sách. */
    public int countHistory(Connection conn, long bookId) throws SQLException {
        String sql = """
                SELECT (SELECT COUNT(*) FROM loans l JOIN book_copies c ON c.id = l.copy_id WHERE c.book_id = ?)
                     + (SELECT COUNT(*) FROM reservations WHERE book_id = ?)""";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, bookId);
            ps.setLong(2, bookId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public List<String> listCategories(Connection conn) throws SQLException {
        return listDistinct(conn, "SELECT DISTINCT category FROM books ORDER BY category");
    }

    public List<String> listAuthors(Connection conn) throws SQLException {
        return listDistinct(conn, "SELECT DISTINCT author FROM books ORDER BY author");
    }

    private List<String> listDistinct(Connection conn, String sql) throws SQLException {
        List<String> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.add(rs.getString(1));
            }
        }
        return out;
    }

    static Book map(ResultSet rs) throws SQLException {
        Book b = new Book();
        b.setId(rs.getLong("id"));
        b.setIsbn(rs.getString("isbn"));
        b.setTitle(rs.getString("title"));
        b.setAuthor(rs.getString("author"));
        b.setCategory(rs.getString("category"));
        b.setPublisher(rs.getString("publisher"));
        b.setPublishYear(rs.getInt("publish_year"));
        b.setDescription(rs.getString("description"));
        b.setTotalCopies(rs.getInt("total_copies"));
        b.setAvailableCopies(rs.getInt("available_copies"));
        b.setWaitingCount(rs.getInt("waiting_count"));
        return b;
    }
}
