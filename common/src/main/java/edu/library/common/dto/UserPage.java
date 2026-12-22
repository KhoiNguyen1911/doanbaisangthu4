package edu.library.common.dto;

import edu.library.common.model.User;

import java.util.ArrayList;
import java.util.List;

/** Một trang danh sách tài khoản (CRUD_USER LIST). */
public class UserPage {
    private List<User> items = new ArrayList<>();
    private int total;
    private int page;
    private int pageSize;

    public UserPage() {
    }

    public UserPage(List<User> items, int total, int page, int pageSize) {
        this.items = items;
        this.total = total;
        this.page = page;
        this.pageSize = pageSize;
    }

    public int getTotalPages() {
        return pageSize <= 0 ? 1 : Math.max(1, (total + pageSize - 1) / pageSize);
    }

    public List<User> getItems() { return items; }
    public int getTotal() { return total; }
    public int getPage() { return page; }
    public int getPageSize() { return pageSize; }
}
