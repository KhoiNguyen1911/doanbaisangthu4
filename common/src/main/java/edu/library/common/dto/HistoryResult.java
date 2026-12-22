package edu.library.common.dto;

import edu.library.common.model.Loan;

import java.util.ArrayList;
import java.util.List;

/** Kết quả HISTORY: các phiếu mượn trong khoảng thời gian + tổng hợp tiền phạt. */
public class HistoryResult {
    private List<Loan> loans = new ArrayList<>();
    private int totalLoans;
    private int lateReturns;
    /** Tổng tiền phạt đã phát sinh (của các phiếu trong danh sách). */
    private long totalFine;
    /** Tiền phạt chưa thanh toán (toàn bộ, không giới hạn thời gian). */
    private long unpaidFine;

    public HistoryResult() {
    }

    public HistoryResult(List<Loan> loans, int totalLoans, int lateReturns, long totalFine, long unpaidFine) {
        this.loans = loans;
        this.totalLoans = totalLoans;
        this.lateReturns = lateReturns;
        this.totalFine = totalFine;
        this.unpaidFine = unpaidFine;
    }

    public List<Loan> getLoans() { return loans; }
    public int getTotalLoans() { return totalLoans; }
    public int getLateReturns() { return lateReturns; }
    public long getTotalFine() { return totalFine; }
    public long getUnpaidFine() { return unpaidFine; }
}
