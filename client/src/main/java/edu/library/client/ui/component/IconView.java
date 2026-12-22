package edu.library.client.ui.component;

import javafx.scene.layout.StackPane;

/**
 * Icon dùng được trong FXML: {@code <IconView name="search" size="18"/>}.
 */
public class IconView extends StackPane {

    private String name = "book";
    private double size = 18;

    public IconView() {
        setPickOnBounds(false);
        rebuild();
    }

    public IconView(String name, double size) {
        this.name = name;
        this.size = size;
        setPickOnBounds(false);
        rebuild();
    }

    private void rebuild() {
        getChildren().setAll(Icons.create(name, size));
        setMinSize(size, size);
        setPrefSize(size, size);
        setMaxSize(size, size);
    }

    public String getName() { return name; }

    public void setName(String name) {
        this.name = name;
        rebuild();
    }

    public double getSize() { return size; }

    public void setSize(double size) {
        this.size = size;
        rebuild();
    }
}
