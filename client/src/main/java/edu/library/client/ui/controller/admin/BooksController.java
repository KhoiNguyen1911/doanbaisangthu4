package edu.library.client.ui.controller.admin;

import edu.library.client.network.ApiException;
import edu.library.client.ui.AppContext;
import edu.library.client.ui.Async;
import edu.library.client.ui.Formats;
import edu.library.client.ui.Tables;
import edu.library.client.ui.component.Badges;
import edu.library.client.ui.component.FormDialog;
import edu.library.client.ui.controller.ShellAware;
import edu.library.client.ui.controller.ShellController;
import edu.library.common.dto.BookSearchCriteria;
import edu.library.common.dto.BookSearchResult;
import edu.library.common.model.Book;
import edu.library.common.model.BookCopy;
import edu.library.common.model.CopyStatus;
import edu.library.common.protocol.Response;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

/** Quản lý đầu sách (CRUD_BOOK) và bản sao (CRUD_COPY). */
public class BooksController implements ShellAware {

    private static final String ALL_CATEGORIES = "Tất cả thể loại";
    private static final int PAGE_SIZE = 8;

    private ShellController shell;
    private int page = 1;
    private Book selected;
    private List<String> categories = new ArrayList<>();
    private boolean updatingFilters;

    @FXML private TextField keywordField;
    @FXML private ComboBox<String> categoryBox;
    @FXML private TableView<Book> table;
    @FXML private TableColumn<Book, Book> titleColumn;
    @FXML private TableColumn<Book, Book> categoryColumn;
    @FXML private TableColumn<Book, Book> availableColumn;
    @FXML private TableColumn<Book, Book> actionColumn;
    @FXML private Label rangeLabel;
    @FXML private Label pageLabel;
    @FXML private Button prevButton;
    @FXML private Button nextButton;
    @FXML private Label selectedTitle;
    @FXML private Label selectedSub;
    @FXML private Button addCopyButton;
    @FXML private VBox copyList;

    public BooksController(AppContext ctx) {
    }

    @FXML
    private void initialize() {
        categoryBox.getItems().setAll(ALL_CATEGORIES);
        categoryBox.getSelectionModel().selectFirst();
        categoryBox.valueProperty().addListener((o, a, b) -> {
            if (!updatingFilters) {
                search();
            }
        });
        table.setFixedCellSize(60);
        table.setPlaceholder(new Label("Không có đầu sách phù hợp."));
        Tables.nodeColumn(titleColumn, b -> Tables.twoLine(b.getTitle(), b.getCode() + " · " + b.getAuthor()));
        Tables.nodeColumn(categoryColumn, b -> new Label(b.getCategory()));
        Tables.nodeColumn(availableColumn, b -> Badges.of(b.getAvailableCopies() + " / " + b.getTotalCopies(),
                b.getAvailableCopies() > 0 ? "success" : "danger"));
        Tables.nodeColumn(actionColumn, b -> new HBox(2,
                Tables.iconButton("book", "Sửa đầu sách", false, () -> openBookForm(b)),
                Tables.iconButton("x", "Xóa đầu sách", true, () -> deleteBook(b))));
        table.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> {
            if (b != null) {
                selectBook(b);
            }
        });
    }

    @Override
    public void setShell(ShellController shell) {
        this.shell = shell;
        load();
    }

    @FXML
    private void search() {
        page = 1;
        load();
    }

    @FXML
    private void prevPage() {
        if (page > 1) {
            page--;
            load();
        }
    }

    @FXML
    private void nextPage() {
        page++;
        load();
    }

    private void load() {
        String cat = categoryBox.getValue();
        BookSearchCriteria c = new BookSearchCriteria().setKeyword(keywordField.getText())
                .setCategory(cat == null || ALL_CATEGORIES.equals(cat) ? null : cat)
                .setSort(BookSearchCriteria.Sort.TITLE).setPage(page).setPageSize(PAGE_SIZE);
        shell.loading().show("Đang tải đầu sách...");
        Async.run(() -> shell.client().adminListBooks(c), this::show, e -> {
            shell.loading().hide();
            shell.handleError(e);
        });
    }

    private void show(BookSearchResult r) {
        shell.loading().hide();
        categories = r.getCategories();
        updatingFilters = true;
        String current = categoryBox.getValue();
        List<String> items = new ArrayList<>(List.of(ALL_CATEGORIES));
        items.addAll(categories);
        if (!items.equals(categoryBox.getItems())) {
            categoryBox.getItems().setAll(items);
            categoryBox.setValue(items.contains(current) ? current : ALL_CATEGORIES);
        }
        updatingFilters = false;

        table.getItems().setAll(r.getItems());
        table.setPrefHeight(42 + Math.max(3, r.getItems().size()) * table.getFixedCellSize() + 2);
        page = r.getPage();
        int from = r.getTotal() == 0 ? 0 : (r.getPage() - 1) * r.getPageSize() + 1;
        rangeLabel.setText(from + "–" + ((r.getPage() - 1) * r.getPageSize() + r.getItems().size())
                + " trong " + r.getTotal() + " đầu sách");
        pageLabel.setText("Trang " + r.getPage() + " / " + r.getTotalPages());
        prevButton.setDisable(r.getPage() <= 1);
        nextButton.setDisable(r.getPage() >= r.getTotalPages());

        // Giữ lựa chọn sau khi tải lại
        if (selected != null) {
            r.getItems().stream().filter(b -> b.getId() == selected.getId()).findFirst()
                    .ifPresentOrElse(b -> table.getSelectionModel().select(b), () -> selectBook(selected));
        } else if (!r.getItems().isEmpty()) {
            table.getSelectionModel().selectFirst();
        }
    }

    // ----------------------------------------------------------------------
    // Panel bản sao
    // ----------------------------------------------------------------------

    private void selectBook(Book b) {
        selected = b;
        selectedTitle.setText(b.getTitle());
        addCopyButton.setDisable(false);
        Async.run(() -> shell.client().adminGetBook(b.getId()), full -> {
            if (selected != null && selected.getId() == full.getId()) {
                showCopies(full);
            }
        }, shell::handleError);
    }

    private void showCopies(Book b) {
        long available = b.getCopies().stream().filter(BookCopy::isAvailable).count();
        selectedSub.setText(b.getCopies().size() + " bản sao · " + available + " có sẵn");
        copyList.getChildren().clear();
        if (b.getCopies().isEmpty()) {
            Label none = new Label("Chưa có bản sao. Bấm “Thêm bản sao”.");
            none.getStyleClass().add("text-muted");
            copyList.getChildren().add(none);
        }
        for (BookCopy c : b.getCopies()) {
            copyList.getChildren().add(copyRow(c));
        }
    }

    private Node copyRow(BookCopy c) {
        String sub = (c.getShelfLocation() == null ? "Chưa xếp kệ" : c.getShelfLocation())
                + (c.getStatus() == CopyStatus.BORROWED && c.getExpectedReturnDate() != null
                ? " · Dự kiến trả " + Formats.date(c.getExpectedReturnDate())
                : c.getNote() != null ? " · " + c.getNote() : "");
        Node text = Tables.twoLine(c.getCode(), sub);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox row = new HBox(10, text, spacer, Badges.copyStatus(c.getStatus()),
                Tables.iconButton("tool", "Sửa bản sao", false, () -> openCopyForm(c)),
                Tables.iconButton("x", "Xóa bản sao", true, () -> deleteCopy(c)));
        row.getStyleClass().add("copy-row");
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    // ----------------------------------------------------------------------
    // Form đầu sách
    // ----------------------------------------------------------------------

    @FXML
    private void addBook() {
        openBookForm(null);
    }

    private void openBookForm(Book existing) {
        boolean creating = existing == null;
        TextField title = new TextField(creating ? "" : existing.getTitle());
        TextField author = new TextField(creating ? "" : existing.getAuthor());
        ComboBox<String> category = new ComboBox<>();
        category.setEditable(true);
        category.getStyleClass().add("editable-combo");
        category.getItems().setAll(categories);
        category.setMaxWidth(Double.MAX_VALUE);
        category.setPromptText("Chọn hoặc nhập thể loại");
        category.setValue(creating ? null : existing.getCategory());
        TextField year = new TextField(creating || existing.getPublishYear() == 0 ? "" : String.valueOf(existing.getPublishYear()));
        year.setTextFormatter(new TextFormatter<>(ch -> ch.getControlNewText().matches("\\d{0,4}") ? ch : null));
        TextField isbn = new TextField(creating ? "" : nz(existing.getIsbn()));
        TextField publisher = new TextField(creating ? "" : nz(existing.getPublisher()));
        TextArea description = new TextArea(creating ? "" : nz(existing.getDescription()));
        description.setPrefRowCount(3);
        description.setWrapText(true);

        GridPane grid = twoColumnGrid();
        grid.add(field("Tên sách", title), 0, 0, 2, 1);
        grid.add(field("Tác giả", author), 0, 1);
        grid.add(field("Thể loại", category), 1, 1);
        grid.add(field("Năm xuất bản", year), 0, 2);
        grid.add(field("ISBN", isbn), 1, 2);
        grid.add(field("Nhà xuất bản", publisher), 0, 3, 2, 1);
        grid.add(field("Mô tả", description), 0, 4, 2, 1);

        FormDialog dialog = new FormDialog(creating ? "Thêm đầu sách mới" : "Chỉnh sửa đầu sách",
                creating ? "Sau khi tạo, thêm bản sao ở khung bên phải." : existing.getCode(),
                grid, creating ? "Thêm đầu sách" : "Lưu thay đổi", d -> {
            Book b = new Book();
            if (!creating) {
                b.setId(existing.getId());
            }
            b.setTitle(title.getText());
            b.setAuthor(author.getText());
            b.setCategory(category.getEditor().getText());
            b.setPublishYear(year.getText().isBlank() ? 0 : Integer.parseInt(year.getText()));
            b.setIsbn(isbn.getText());
            b.setPublisher(publisher.getText());
            b.setDescription(description.getText());
            submit(d, () -> shell.client().saveBook(b), res -> {
                Book saved = res.dataAs(Book.class);
                selected = saved;
                load();
            });
        });
        shell.showDialog(dialog);
        title.requestFocus();
    }

    private void deleteBook(Book b) {
        shell.confirm("x", "Xóa đầu sách?",
                "Xóa vĩnh viễn “" + b.getTitle() + "” và các bản sao của nó. Không thể xóa đầu sách đang có bản sao được mượn"
                        + " hoặc đã có lịch sử mượn.", "Xóa vĩnh viễn", true,
                () -> run(() -> shell.client().deleteBook(b.getId()), () -> {
                    if (selected != null && selected.getId() == b.getId()) {
                        selected = null;
                        clearSelection();
                    }
                }));
    }

    private void clearSelection() {
        selectedTitle.setText("Chọn một đầu sách");
        selectedSub.setText("");
        copyList.getChildren().clear();
        addCopyButton.setDisable(true);
    }

    // ----------------------------------------------------------------------
    // Form bản sao
    // ----------------------------------------------------------------------

    @FXML
    private void addCopy() {
        openCopyForm(null);
    }

    private void openCopyForm(BookCopy existing) {
        if (selected == null) {
            return;
        }
        boolean creating = existing == null;
        TextField code = new TextField(creating ? "" : existing.getCode());
        code.setPromptText("Để trống để tự sinh (TV-xxxxxx)");
        code.setDisable(!creating);
        TextField shelf = new TextField(creating ? "" : nz(existing.getShelfLocation()));
        shelf.setPromptText("vd: Kệ A2");
        TextField note = new TextField(creating ? "" : nz(existing.getNote()));
        note.setPromptText("vd: Tình trạng tốt");
        ComboBox<CopyStatus> status = new ComboBox<>();
        status.setMaxWidth(Double.MAX_VALUE);
        status.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(CopyStatus s) {
                return s == null ? "" : s.getLabel();
            }

            @Override
            public CopyStatus fromString(String s) {
                return null;
            }
        });

        GridPane grid = twoColumnGrid();
        grid.add(field("Mã bản sao", code), 0, 0);
        grid.add(field("Vị trí kệ", shelf), 1, 0);
        grid.add(field("Ghi chú", note), 0, 1, creating ? 2 : 1, 1);
        if (!creating) {
            boolean editable = existing.getStatus() == CopyStatus.AVAILABLE || existing.getStatus() == CopyStatus.DAMAGED;
            status.getItems().setAll(editable ? List.of(CopyStatus.AVAILABLE, CopyStatus.DAMAGED) : List.of(existing.getStatus()));
            status.setValue(existing.getStatus());
            status.setDisable(!editable);
            grid.add(field("Tình trạng", status), 1, 1);
        }

        FormDialog dialog = new FormDialog(creating ? "Thêm bản sao" : "Sửa bản sao " + existing.getCode(),
                selected.getTitle(), grid, creating ? "Thêm bản sao" : "Lưu thay đổi", d -> {
            Callable<Response> work = creating
                    ? () -> shell.client().createCopy(selected.getId(), code.getText(), shelf.getText(), note.getText())
                    : () -> shell.client().updateCopy(existing.getId(), shelf.getText(), note.getText(),
                    status.isDisabled() ? null : status.getValue());
            submit(d, work, res -> load());
        });
        shell.showDialog(dialog);
        shelf.requestFocus();
    }

    private void deleteCopy(BookCopy c) {
        shell.confirm("x", "Xóa bản sao?", "Xóa bản sao " + c.getCode()
                        + ". Bản sao đã từng được mượn thì không xóa được – hãy đánh dấu “Hỏng”.",
                "Xóa vĩnh viễn", true, () -> run(() -> shell.client().deleteCopy(c.getId()), () -> { }));
    }

    // ----------------------------------------------------------------------

    /** Gửi form: thành công → đóng hộp thoại + toast; lỗi nghiệp vụ → hiện trong hộp thoại. */
    private void submit(FormDialog d, Callable<Response> work, java.util.function.Consumer<Response> after) {
        d.setBusy(true);
        Async.run(work, res -> {
            d.close();
            shell.toast().success(res.getMessage());
            after.accept(res);
        }, e -> {
            if (e instanceof ApiException api) {
                d.showError(api.getMessage());
            } else {
                d.setBusy(false);
                shell.handleError(e);
            }
        });
    }

    private void run(Callable<Response> work, Runnable after) {
        shell.loading().show("Đang xử lý...");
        Async.run(work, res -> {
            shell.loading().hide();
            shell.toast().success(res.getMessage());
            after.run();
            load();
        }, e -> {
            shell.loading().hide();
            shell.handleError(e);
        });
    }

    private static GridPane twoColumnGrid() {
        GridPane grid = new GridPane();
        grid.getStyleClass().add("form-grid");
        ColumnConstraints half = new ColumnConstraints();
        half.setPercentWidth(50);
        half.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(half, half);
        return grid;
    }

    private static VBox field(String label, Node input) {
        Label l = new Label(label);
        l.getStyleClass().add("field-label");
        return new VBox(6, l, input);
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
