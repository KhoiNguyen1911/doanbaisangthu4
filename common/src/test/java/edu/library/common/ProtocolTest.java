package edu.library.common;

import com.google.gson.JsonObject;
import edu.library.common.model.Book;
import edu.library.common.model.CopyStatus;
import edu.library.common.model.Loan;
import edu.library.common.protocol.Command;
import edu.library.common.protocol.ErrorCode;
import edu.library.common.protocol.JsonUtil;
import edu.library.common.protocol.ProtocolException;
import edu.library.common.protocol.Request;
import edu.library.common.protocol.Response;
import edu.library.common.protocol.Status;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class ProtocolTest {

    @Test
    void requestRoundTripStaysOnOneLine() throws ProtocolException {
        JsonObject data = new JsonObject();
        data.addProperty("copyId", 12);
        data.addProperty("note", "dòng 1\ndòng 2");
        Request req = new Request(Command.BORROW, "tok-123", data);
        req.setRequestId("7");

        String line = JsonUtil.toLine(req);
        assertFalse(line.contains("\n"), "Message phải nằm trên một dòng");
        assertTrue(line.contains("\"command\":\"BORROW\""));

        Request parsed = JsonUtil.parseRequest(line);
        assertEquals(Command.BORROW, parsed.getCommand());
        assertEquals("tok-123", parsed.getToken());
        assertEquals("7", parsed.getRequestId());
        assertEquals(12L, parsed.getLong("copyId", -1));
        assertEquals("dòng 1\ndòng 2", parsed.getString("note"));
        assertEquals(-1L, parsed.getLong("missing", -1));
    }

    @Test
    void responseCarriesListsAndDates() throws ProtocolException {
        Loan loan = new Loan();
        loan.setId(1);
        loan.setDueDate(LocalDate.of(2025, 7, 7));
        Response res = Response.ok("OK", List.of(loan)).withRequestId("9");

        Response parsed = JsonUtil.parseResponse(JsonUtil.toLine(res));
        assertTrue(parsed.isOk());
        List<Loan> loans = parsed.dataAsList(Loan.class);
        assertEquals(1, loans.size());
        assertEquals(LocalDate.of(2025, 7, 7), loans.get(0).getDueDate());
    }

    @Test
    void errorResponseHasCode() throws ProtocolException {
        Response res = Response.error(ErrorCode.CONFLICT, "Bản sao vừa được người khác mượn");
        Response parsed = JsonUtil.parseResponse(JsonUtil.toLine(res));
        assertEquals(Status.ERROR, parsed.getStatus());
        assertEquals(ErrorCode.CONFLICT, parsed.getCode());
        assertEquals("Bản sao vừa được người khác mượn", parsed.getMessage());
    }

    @Test
    void invalidMessagesAreRejected() {
        assertThrows(ProtocolException.class, () -> JsonUtil.parseRequest("not json"));
        assertThrows(ProtocolException.class, () -> JsonUtil.parseRequest("{\"command\":\"HACK\"}"));
        assertThrows(ProtocolException.class, () -> JsonUtil.parseRequest(""));
    }

    @Test
    void requestOfPojoPayload() {
        Book book = new Book(0, "Truyện Kiều", "Nguyễn Du", "Văn học Việt Nam", 2016);
        Request req = Request.of(Command.CRUD_BOOK, "t", book);
        assertEquals("Truyện Kiều", req.dataAs(Book.class).getTitle());
    }

    @Test
    void overdueAndFineCalculation() {
        LocalDate today = LocalDate.of(2025, 6, 24);
        Loan loan = new Loan();
        loan.setDueDate(today.minusDays(3));
        assertEquals(3, loan.getOverdueDays(today));
        assertTrue(loan.isOverdue(today));

        LibraryRules rules = LibraryRules.defaults();
        assertEquals(15_000, rules.calculateFine(3));
        assertEquals(0, rules.calculateFine(0));
        assertEquals("15.000đ", LibraryRules.formatMoney(15_000));

        loan.setDueDate(today.plusDays(2));
        assertEquals(0, loan.getOverdueDays(today));
        assertEquals(2, loan.getDaysUntilDue(today));
    }

    @Test
    void rulesFromProperties() {
        Properties p = new Properties();
        p.setProperty("rules.finePerDay", "2000");
        p.setProperty("rules.maxActiveLoans", "3");
        LibraryRules rules = LibraryRules.fromProperties(p);
        assertEquals(2000, rules.getFinePerDay());
        assertEquals(3, rules.getMaxActiveLoans());
        assertEquals(LibraryRules.DEFAULT_LOAN_DAYS, rules.getLoanDays());

        p.setProperty("rules.loanDays", "abc");
        assertThrows(IllegalArgumentException.class, () -> LibraryRules.fromProperties(p));
    }

    @Test
    void bookAvailabilityText() {
        Book b = new Book();
        b.setTotalCopies(5);
        b.setAvailableCopies(3);
        assertEquals("Còn 3/5 bản", b.getAvailabilityText());
        b.setAvailableCopies(0);
        assertEquals("Hết sách", b.getAvailabilityText());
        assertEquals("Có sẵn", CopyStatus.AVAILABLE.getLabel());
    }
}
