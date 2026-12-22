package edu.library.client.ui.component;

import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.shape.SVGPath;

import java.util.Map;

/**
 * Bộ icon dạng nét (outline) trên lưới 24×24, phong cách giống Lucide trong thiết kế Figma.
 * Màu/độ dày nét đặt bằng CSS class ".icon" (-fx-stroke).
 */
public final class Icons {

    private static final Map<String, String> PATHS = Map.ofEntries(
            Map.entry("book", "M2 4h6a4 4 0 0 1 4 4v13a3 3 0 0 0-3-3H2z M22 4h-6a4 4 0 0 0-4 4v13a3 3 0 0 1 3-3h7z"),
            Map.entry("search", "M11 19a8 8 0 1 0 0-16 8 8 0 0 0 0 16z M21 21l-4.35-4.35"),
            Map.entry("home", "M3 10.5L12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-7H9v7H4a1 1 0 0 1-1-1z"),
            Map.entry("bookmark", "M19 21l-7-5-7 5V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2z"),
            Map.entry("clock", "M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20z M12 6v6l4 2"),
            Map.entry("history", "M3 12a9 9 0 1 0 3-6.7L3 8 M3 3v5h5 M12 7v5l4 2"),
            Map.entry("user", "M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2 M12 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8z"),
            Map.entry("lock", "M5 11h14v10H5z M8 11V7a4 4 0 0 1 8 0v4"),
            Map.entry("eye", "M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6z"),
            Map.entry("eye-off", "M3 3l18 18 M10.6 10.6a3 3 0 0 0 4.2 4.2 M9.9 5.1A10.4 10.4 0 0 1 12 5c6.5 0 10 7 10 7a17.6 17.6 0 0 1-3 3.9 M6.6 6.6C3.9 8.4 2 12 2 12s3.5 7 10 7c1.8 0 3.4-.5 4.8-1.3"),
            Map.entry("server", "M3 4h18v6H3z M3 14h18v6H3z M7 7h.01 M7 17h.01"),
            Map.entry("shield", "M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"),
            Map.entry("arrow-left", "M19 12H5 M12 19l-7-7 7-7"),
            Map.entry("arrow-right", "M5 12h14 M12 5l7 7-7 7"),
            Map.entry("chevron-left", "M15 18l-6-6 6-6"),
            Map.entry("chevron-right", "M9 18l6-6-6-6"),
            Map.entry("logout", "M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4 M16 17l5-5-5-5 M21 12H9"),
            Map.entry("alert", "M10.3 3.9L1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z M12 9v4 M12 17h.01"),
            Map.entry("alert-circle", "M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20z M12 8v4 M12 16h.01"),
            Map.entry("check-circle", "M22 11.1V12a10 10 0 1 1-5.9-9.1 M22 4L12 14l-3-3"),
            Map.entry("info", "M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20z M12 16v-4 M12 8h.01"),
            Map.entry("x", "M18 6L6 18 M6 6l12 12"),
            Map.entry("wifi-off", "M2 2l20 20 M8.5 16.5a5 5 0 0 1 7 0 M5 12.9a10 10 0 0 1 5.2-2.8 M19 12.9a10 10 0 0 0-2-1.4 M2 8.8a15 15 0 0 1 4.2-2.6 M22 8.8A15 15 0 0 0 10.7 5 M12 20h.01"),
            Map.entry("refresh", "M21 12a9 9 0 0 1-15.5 6.2L3 16 M3 21v-5h5 M3 12a9 9 0 0 1 15.5-6.2L21 8 M21 3v5h-5"),
            Map.entry("calendar", "M3 5h18v16H3z M16 3v4 M8 3v4 M3 10h18"),
            Map.entry("layers", "M12 2l10 5-10 5L2 7z M2 17l10 5 10-5 M2 12l10 5 10-5"),
            Map.entry("map-pin", "M20 10c0 6-8 12-8 12s-8-6-8-12a8 8 0 0 1 16 0z M12 13a3 3 0 1 0 0-6 3 3 0 0 0 0 6z"),
            Map.entry("filter", "M22 3H2l8 9.5V19l4 2v-8.5z"),
            Map.entry("tool", "M14.7 6.3a4 4 0 0 0 5.4 5.4l-9.6 9.6a2.1 2.1 0 0 1-3-3z"),
            Map.entry("users", "M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2 M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8z M23 21v-2a4 4 0 0 0-3-3.9 M16 3.1a4 4 0 0 1 0 7.8")
    );

    private Icons() {
    }

    /** Icon kích thước {@code size} px (mặc định nét 2px như Lucide). */
    public static Node create(String name, double size) {
        String path = PATHS.get(name);
        if (path == null) {
            throw new IllegalArgumentException("Không có icon: " + name);
        }
        SVGPath svg = new SVGPath();
        svg.setContent(path);
        svg.getStyleClass().add("icon");
        double scale = size / 24.0;
        svg.setScaleX(scale);
        svg.setScaleY(scale);
        // Group tính kích thước theo bounds SAU khi scale → layout đúng kích thước icon
        Group g = new Group(svg);
        g.getStyleClass().add("icon-group");
        return g;
    }

    public static Node create(String name) {
        return create(name, 18);
    }
}
