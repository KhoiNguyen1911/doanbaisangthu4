/* =====================================================================
   Xóa toàn bộ bảng của CSDL LibraryDB (dữ liệu thư viện) để lần chạy server sau
   tự tạo lại bảng + nạp dữ liệu mẫu (schema.sql, seed.sql).
   ⚠ Mất hết dữ liệu đã nhập (tài khoản mới, phiếu mượn...). Dừng server trước khi chạy.
   Chạy: sqlcmd -S .\SQLSERVER2022 -E -d LibraryDB -f 65001 -i database\reset-database.sql
   ===================================================================== */
IF DB_NAME() <> N'LibraryDB' AND DB_NAME() <> N'LibraryDB_Test'
    THROW 50000, N'Hãy chạy với -d LibraryDB (hoặc LibraryDB_Test).', 1;
GO
DROP TABLE IF EXISTS dbo.fines, dbo.reservations, dbo.loans, dbo.book_copies, dbo.books, dbo.users;
GO
PRINT N'Đã xóa các bảng. Khởi động lại server để nạp dữ liệu mẫu.';
GO
