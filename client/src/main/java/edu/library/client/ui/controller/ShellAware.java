package edu.library.client.ui.controller;

/** Controller của một trang con cần truy cập khung chính (toast, loading, điều hướng). */
public interface ShellAware {
    void setShell(ShellController shell);
}
