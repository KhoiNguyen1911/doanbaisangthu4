package edu.library.common.dto;

import edu.library.common.LibraryRules;
import edu.library.common.model.User;

/** Kết quả LOGIN: token phiên + thông tin người dùng + quy định thư viện (để client hiển thị). */
public class LoginResult {
    private String token;
    private User user;
    private LibraryRules rules;

    public LoginResult() {
    }

    public LoginResult(String token, User user, LibraryRules rules) {
        this.token = token;
        this.user = user;
        this.rules = rules;
    }

    public String getToken() { return token; }
    public User getUser() { return user; }
    public LibraryRules getRules() { return rules; }
}
