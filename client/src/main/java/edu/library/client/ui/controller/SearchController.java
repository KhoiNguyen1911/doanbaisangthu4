package edu.library.client.ui.controller;

import edu.library.client.ui.AppContext;
import edu.library.client.ui.Async;
import edu.library.client.ui.component.BookCard;
import edu.library.common.dto.BookSearchCriteria;
import edu.library.common.dto.BookSearchCriteria.Field;
import edu.library.common.dto.BookSearchCriteria.Sort;
import edu.library.common.dto.BookSearchResult;
import edu.library.common.model.Book;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Màn Tìm kiếm sách: tìm theo tên/tác giả/ISBN, lọc theo tác giả, thể loại, năm, "chỉ hiện sách còn",
 * sắp xếp và phân trang. Mọi truy vấn chạy trên server (SEARCH_BOOK).
 */
public class SearchController implements ShellAware {

    private static final String ALL_AUTHORS = "Tất cả tác giả";
    private static final String ALL_CATEGORIES = "Tất cả thể loại";
    private static final int PAGE_SIZE = 12;

    private static final Map<String, Field> FIELDS = new LinkedHashMap<>();
    private static final Map<String, Sort> SORTS = new LinkedHashMap<>();

    static {
        FIELDS.put("Tất cả tiêu chí", Field.ALL);
        FIELDS.put("Tên sách", Field.TITLE);
        FIELDS.put("Tác giả", Field.AUTHOR);
        FIELDS.put("ISBN", Field.ISBN);
        SORTS.put("Phù hợp nhất", Sort.RELEVANCE);
        SORTS.put("Tên A – Z", Sort.TITLE);
        SORTS.put("Mới xuất bản", Sort.NEWEST);
        SORTS.put("Còn nhiều nhất", Sort.MOST_AVAILABLE);
    }

    private ShellController shell;
    private int page = 1;
    private boolean updatingFilters;
    private long searchSeq;

    @FXML private Label subtitleLabel;
    @FXML private TextField keywordField;
    @FXML private ComboBox<String> fieldBox;
    @FXML private ComboBox<String> authorBox;
    @FXML private ComboBox<String> categoryBox;
    @FXML private TextField yearFromField;
    @FXML private TextField yearToField;
    @FXML private CheckBox onlyAvailableBox;
    @FXML private ComboBox<String> sortBox;
    @FXML private Label resultLabel;
    @FXML private FlowPane resultGrid;
    @FXML private VBox emptyState;
    @FXML private HBox pager;
    @FXML private Button prevButton;
    @FXML private Button nextButton;
    @FXML private Label pageLabel;

    public SearchController(AppContext ctx) {
        // Không cần dùng ctx trực tiếp: mọi thao tác đi qua shell.client()
    }

    @FXML
    private void initialize() {
        fieldBox.getItems().setAll(FIELDS.keySet());
        fieldBox.getSelectionModel().selectFirst();
        sortBox.getItems().setAll(SORTS.keySet());
        sortBox.getSelectionModel().selectFirst();
        authorBox.getItems().setAll(ALL_AUTHORS);
        authorBox.getSelectionModel().selectFirst();
        categoryBox.getItems().setAll(ALL_CATEGORIES);
        categoryBox.getSelectionModel().selectFirst();

        // Ô năm chỉ nhận tối đa 4 chữ số
        yearFromField.setTextFormatter(yearFormatter());
        yearToField.setTextFormatter(yearFormatter());
        yearFromField.setOnAction(e -> search());
        yearToField.setOnAction(e -> search());

        // Đổi bộ lọc → tìm lại từ trang 1
        fieldBox.valueProperty().addListener((o, a, b) -> onFilterChanged());
        authorBox.valueProperty().addListener((o, a, b) -> onFilterChanged());
        categoryBox.valueProperty().addListener((o, a, b) -> onFilterChanged());
        sortBox.valueProperty().addListener((o, a, b) -> onFilterChanged());
        onlyAvailableBox.selectedProperty().addListener((o, a, b) -> onFilterChanged());
    }

    @Override
    public void setShell(ShellController shell) {
        this.shell = shell;
        runSearch();
    }

    private void onFilterChanged() {
        if (!updatingFilters && shell != null) {
            search();
        }
    }

    @FXML
    private void search() {
        page = 1;
        runSearch();
    }

    @FXML
    private void prevPage() {
        if (page > 1) {
            page--;
            runSearch();
        }
    }

    @FXML
    private void nextPage() {
        page++;
        runSearch();
    }

    @FXML
    private void resetFilters() {
        updatingFilters = true;
        keywordField.clear();
        fieldBox.getSelectionModel().selectFirst();
        authorBox.getSelectionModel().selectFirst();
        categoryBox.getSelectionModel().selectFirst();
        yearFromField.clear();
        yearToField.clear();
        onlyAvailableBox.setSelected(false);
        sortBox.getSelectionModel().selectFirst();
        updatingFilters = false;
        search();
    }

    /** Gửi SEARCH_BOOK trên thread nền; chỉ hiển thị kết quả của lần tìm mới nhất. */
    private void runSearch() {
        BookSearchCriteria criteria = buildCriteria();
        long seq = ++searchSeq;
        shell.loading().show("Đang tìm kiếm...");
        Async.run(() -> shell.client().searchBooks(criteria), result -> {
            shell.loading().hide();
            if (seq == searchSeq) {
                showResult(result);
            }
        }, error -> {
            shell.loading().hide();
            shell.handleError(error);
        });
    }

    private BookSearchCriteria buildCriteria() {
        String author = authorBox.getValue();
        String category = categoryBox.getValue();
        return new BookSearchCriteria()
                .setKeyword(keywordField.getText())
                .setField(FIELDS.getOrDefault(fieldBox.getValue(), Field.ALL))
                .setAuthor(author == null || ALL_AUTHORS.equals(author) ? null : author)
                .setCategory(category == null || ALL_CATEGORIES.equals(category) ? null : category)
                .setYearFrom(parseYear(yearFromField.getText()))
                .setYearTo(parseYear(yearToField.getText()))
                .setOnlyAvailable(onlyAvailableBox.isSelected())
                .setSort(SORTS.getOrDefault(sortBox.getValue(), Sort.RELEVANCE))
                .setPage(page)
                .setPageSize(PAGE_SIZE);
    }

    private void showResult(BookSearchResult result) {
        updateFilterOptions(result);
        if (isUnfiltered()) {
            subtitleLabel.setText("Khám phá kho tài liệu với " + result.getTotal() + " đầu sách.");
        }
        resultLabel.setText("Tìm thấy " + result.getTotal() + " kết quả");

        List<BookCard> cards = new ArrayList<>();
        for (Book b : result.getItems()) {
            cards.add(new BookCard(b, book -> shell.openBookDetail(book.getId())));
        }
        resultGrid.getChildren().setAll(cards);

        boolean empty = result.getItems().isEmpty();
        emptyState.setVisible(empty);
        emptyState.setManaged(empty);

        page = result.getPage();
        int totalPages = result.getTotalPages();
        pager.setVisible(totalPages > 1);
        pager.setManaged(totalPages > 1);
        pageLabel.setText("Trang " + page + " / " + totalPages);
        prevButton.setDisable(page <= 1);
        nextButton.setDisable(page >= totalPages);
    }

    /** Cập nhật danh sách tác giả/thể loại mà không kích hoạt tìm kiếm lại. */
    private void updateFilterOptions(BookSearchResult result) {
        updatingFilters = true;
        try {
            replaceItems(authorBox, ALL_AUTHORS, result.getAuthors());
            replaceItems(categoryBox, ALL_CATEGORIES, result.getCategories());
        } finally {
            updatingFilters = false;
        }
    }

    private static void replaceItems(ComboBox<String> box, String allLabel, List<String> values) {
        List<String> items = new ArrayList<>();
        items.add(allLabel);
        items.addAll(values);
        if (!items.equals(box.getItems())) {
            String selected = box.getValue();
            box.getItems().setAll(items);
            box.setValue(items.contains(selected) ? selected : allLabel);
        }
    }

    private boolean isUnfiltered() {
        return keywordField.getText().isBlank() && ALL_AUTHORS.equals(authorBox.getValue())
                && ALL_CATEGORIES.equals(categoryBox.getValue()) && !onlyAvailableBox.isSelected()
                && yearFromField.getText().isBlank() && yearToField.getText().isBlank();
    }

    private static Integer parseYear(String text) {
        return text == null || text.isBlank() ? null : Integer.valueOf(text.trim());
    }

    private static TextFormatter<String> yearFormatter() {
        return new TextFormatter<>(change -> change.getControlNewText().matches("\\d{0,4}") ? change : null);
    }
}
