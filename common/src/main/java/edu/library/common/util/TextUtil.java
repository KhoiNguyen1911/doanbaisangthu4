package edu.library.common.util;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Tiện ích xử lý chuỗi tiếng Việt. */
public final class TextUtil {

    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private TextUtil() {
    }

    /**
     * Chuẩn hóa để tìm kiếm không phân biệt hoa/thường và dấu:
     * "Nhà Giả Kim" → "nha gia kim", "Đắc nhân tâm" → "dac nhan tam".
     */
    public static String normalize(String s) {
        if (s == null) {
            return "";
        }
        String lower = s.toLowerCase(Locale.ROOT).replace('đ', 'd');
        String noMarks = COMBINING_MARKS.matcher(Normalizer.normalize(lower, Normalizer.Form.NFD)).replaceAll("");
        return SPACES.matcher(noMarks).replaceAll(" ").trim();
    }

    public static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    /** Trả về chuỗi đã trim, hoặc null nếu rỗng. */
    public static String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
