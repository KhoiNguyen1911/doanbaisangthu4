package edu.library.common.protocol;

/**
 * Hành động con cho các lệnh CRUD_USER / CRUD_BOOK / CRUD_COPY.
 * Truyền trong data: {"action":"CREATE", ...}.
 */
public enum CrudAction {
    LIST,
    GET,
    CREATE,
    UPDATE,
    DELETE
}
