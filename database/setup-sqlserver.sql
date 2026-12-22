/* =====================================================================
   Tạo CSDL cho Remote School Library trên SQL Server.
   Chạy bằng tài khoản Windows có quyền sysadmin:
     sqlcmd -S .\SQLSERVER2022 -E -i database\setup-sqlserver.sql -v APP_PASSWORD="<mật khẩu>"
   Mật khẩu phải trùng với db.password trong server/src/main/resources/server.properties.
   Bảng và dữ liệu mẫu do server tự tạo ở lần chạy đầu (schema.sql, seed.sql).
   ===================================================================== */
USE master;
GO
-- Vietnamese_CI_AS: sắp xếp tiếng Việt đúng, không phân biệt hoa/thường
IF DB_ID(N'LibraryDB') IS NULL CREATE DATABASE LibraryDB COLLATE Vietnamese_CI_AS;
GO
IF DB_ID(N'LibraryDB_Test') IS NULL CREATE DATABASE LibraryDB_Test COLLATE Vietnamese_CI_AS;
GO
-- Đọc không chặn ghi (row versioning) → giảm khóa chờ / deadlock khi nhiều client
ALTER DATABASE LibraryDB SET READ_COMMITTED_SNAPSHOT ON WITH ROLLBACK IMMEDIATE;
ALTER DATABASE LibraryDB_Test SET READ_COMMITTED_SNAPSHOT ON WITH ROLLBACK IMMEDIATE;
GO
-- Tài khoản riêng cho ứng dụng (chỉ có quyền trên 2 CSDL này)
IF SUSER_ID(N'library_app') IS NULL
    CREATE LOGIN library_app WITH PASSWORD = N'$(APP_PASSWORD)', DEFAULT_DATABASE = LibraryDB, CHECK_POLICY = ON;
ELSE
    ALTER LOGIN library_app WITH PASSWORD = N'$(APP_PASSWORD)';
GO
USE LibraryDB;
IF USER_ID(N'library_app') IS NULL CREATE USER library_app FOR LOGIN library_app;
ALTER ROLE db_owner ADD MEMBER library_app;
GO
USE LibraryDB_Test;
IF USER_ID(N'library_app') IS NULL CREATE USER library_app FOR LOGIN library_app;
ALTER ROLE db_owner ADD MEMBER library_app;
GO
SELECT name, collation_name, is_read_committed_snapshot_on FROM sys.databases WHERE name LIKE N'LibraryDB%';
GO
