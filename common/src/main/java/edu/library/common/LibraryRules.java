package edu.library.common;

import java.text.NumberFormat;
import java.util.Locale;
import java.util.Properties;

/**
 * Quy định nghiệp vụ của thư viện (cấu hình được).
 * Server đọc từ server.properties qua {@link #fromProperties(Properties)}; thiếu khóa nào thì dùng mặc định.
 * Bất biến (immutable) nên dùng chung giữa nhiều thread an toàn.
 */
public final class LibraryRules {

    public static final int DEFAULT_LOAN_DAYS = 14;
    public static final int DEFAULT_MAX_ACTIVE_LOANS = 5;
    public static final int DEFAULT_MAX_RENEWALS = 2;
    public static final int DEFAULT_RENEW_DAYS = 14;
    public static final long DEFAULT_FINE_PER_DAY = 5_000;
    public static final int DEFAULT_RESERVATION_HOLD_DAYS = 3;

    private final int loanDays;
    private final int maxActiveLoans;
    private final int maxRenewals;
    private final int renewDays;
    private final long finePerDay;
    private final int reservationHoldDays;

    public LibraryRules(int loanDays, int maxActiveLoans, int maxRenewals,
                        int renewDays, long finePerDay, int reservationHoldDays) {
        if (loanDays <= 0 || maxActiveLoans <= 0 || maxRenewals < 0
                || renewDays <= 0 || finePerDay < 0 || reservationHoldDays <= 0) {
            throw new IllegalArgumentException("Cấu hình quy định thư viện không hợp lệ");
        }
        this.loanDays = loanDays;
        this.maxActiveLoans = maxActiveLoans;
        this.maxRenewals = maxRenewals;
        this.renewDays = renewDays;
        this.finePerDay = finePerDay;
        this.reservationHoldDays = reservationHoldDays;
    }

    public static LibraryRules defaults() {
        return new LibraryRules(DEFAULT_LOAN_DAYS, DEFAULT_MAX_ACTIVE_LOANS, DEFAULT_MAX_RENEWALS,
                DEFAULT_RENEW_DAYS, DEFAULT_FINE_PER_DAY, DEFAULT_RESERVATION_HOLD_DAYS);
    }

    /**
     * Đọc các khóa rules.loanDays, rules.maxActiveLoans, rules.maxRenewals,
     * rules.renewDays, rules.finePerDay, rules.reservationHoldDays.
     */
    public static LibraryRules fromProperties(Properties p) {
        return new LibraryRules(
                intProp(p, "rules.loanDays", DEFAULT_LOAN_DAYS),
                intProp(p, "rules.maxActiveLoans", DEFAULT_MAX_ACTIVE_LOANS),
                intProp(p, "rules.maxRenewals", DEFAULT_MAX_RENEWALS),
                intProp(p, "rules.renewDays", DEFAULT_RENEW_DAYS),
                intProp(p, "rules.finePerDay", (int) DEFAULT_FINE_PER_DAY),
                intProp(p, "rules.reservationHoldDays", DEFAULT_RESERVATION_HOLD_DAYS));
    }

    private static int intProp(Properties p, String key, int def) {
        String v = p.getProperty(key);
        if (v == null || v.isBlank()) {
            return def;
        }
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Giá trị không hợp lệ cho " + key + ": " + v, e);
        }
    }

    /** Tiền phạt = số ngày trễ × mức phạt/ngày (0 nếu không trễ). */
    public long calculateFine(long overdueDays) {
        return overdueDays <= 0 ? 0 : overdueDays * finePerDay;
    }

    /** Định dạng tiền kiểu Figma: 15000 → "15.000đ". */
    public static String formatMoney(long amount) {
        NumberFormat nf = NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN"));
        return nf.format(amount) + "đ";
    }

    public int getLoanDays() { return loanDays; }
    public int getMaxActiveLoans() { return maxActiveLoans; }
    public int getMaxRenewals() { return maxRenewals; }
    public int getRenewDays() { return renewDays; }
    public long getFinePerDay() { return finePerDay; }
    public int getReservationHoldDays() { return reservationHoldDays; }

    @Override
    public String toString() {
        return "LibraryRules{loanDays=" + loanDays + ", maxActiveLoans=" + maxActiveLoans
                + ", maxRenewals=" + maxRenewals + ", renewDays=" + renewDays
                + ", finePerDay=" + finePerDay + ", reservationHoldDays=" + reservationHoldDays + "}";
    }
}
