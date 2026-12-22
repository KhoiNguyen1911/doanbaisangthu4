package edu.library.client.ui.component;

import edu.library.common.model.Book;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.function.Consumer;

/** Thẻ sách trong lưới kết quả tìm kiếm. Bấm vào để xem chi tiết. */
public class BookCard extends VBox {

    public BookCard(Book book, Consumer<Book> onOpen) {
        getStyleClass().add("book-card");

        BookCover cover = new BookCover(book.getTitle(), book.getCategory(), 186, 150);

        Label title = new Label(book.getTitle());
        title.getStyleClass().add("book-title");
        // Tối đa 2 dòng, cố định chiều cao để các thẻ thẳng hàng
        title.setWrapText(true);
        title.setPrefWidth(186);
        title.setMinHeight(42);
        title.setPrefHeight(42);
        title.setMaxHeight(42);
        title.setAlignment(Pos.TOP_LEFT);

        Label author = new Label(book.getAuthor());
        author.getStyleClass().add("book-author");

        Label category = new Label(book.getCategory());
        category.getStyleClass().add("chip");
        Label year = new Label(book.getPublishYear() > 0 ? String.valueOf(book.getPublishYear()) : "");
        year.getStyleClass().addAll("text-muted", "text-small");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox meta = new HBox(6, category, spacer, year);
        meta.setAlignment(Pos.CENTER_LEFT);

        Label availability = Badges.availability(book.getAvailableCopies(), book.getTotalCopies());

        getChildren().addAll(cover, title, author, meta, availability);
        setOnMouseClicked(e -> onOpen.accept(book));
        setAccessibleText(book.getTitle() + ", " + book.getAuthor() + ", " + book.getAvailabilityText());
    }
}
