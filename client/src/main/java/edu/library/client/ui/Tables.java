package edu.library.client.ui;

import edu.library.client.ui.component.IconView;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;

import java.util.function.Function;

/** Tiện ích dựng ô bảng tùy biến (badge, nút thao tác, 2 dòng chữ). */
public final class Tables {

    private Tables() {
    }

    /** Cột hiển thị một Node dựng từ cả dòng dữ liệu. */
    public static <T> void nodeColumn(TableColumn<T, T> col, Function<T, Node> render) {
        col.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue()));
        col.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                setText(null);
                setGraphic(empty || item == null ? null : render.apply(item));
            }
        });
    }

    /** Hai dòng: tiêu đề đậm + dòng phụ xám. */
    public static Node twoLine(String title, String sub) {
        Label t = new Label(title);
        t.getStyleClass().add("cell-title");
        Label s = new Label(sub == null ? "" : sub);
        s.getStyleClass().add("cell-sub");
        return new VBox(2, t, s);
    }

    /** Nút icon nhỏ trong bảng, có tooltip. */
    public static Button iconButton(String icon, String tooltip, boolean danger, Runnable action) {
        Button b = new Button();
        b.setGraphic(new IconView(icon, 16));
        b.getStyleClass().add("row-icon-button");
        if (danger) {
            b.getStyleClass().add("danger");
        }
        b.setTooltip(new Tooltip(tooltip));
        b.setAccessibleText(tooltip);
        b.setOnAction(e -> action.run());
        return b;
    }
}
