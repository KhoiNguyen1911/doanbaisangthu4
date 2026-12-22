-- =====================================================================
-- Remote School Library Management – Database schema (Microsoft SQL Server / T-SQL)
-- Mỗi lệnh chỉ tạo bảng/chỉ mục khi CHƯA tồn tại → chạy lại nhiều lần an toàn.
-- CSDL tạo với collation Vietnamese_CI_AS (database/setup-sqlserver.sql).
-- Cột *_norm / search_norm: chuỗi đã bỏ dấu (ứng dụng Java tính) để tìm kiếm không dấu.
-- =====================================================================

-- ---------- Tài khoản ----------
IF OBJECT_ID(N'dbo.users', N'U') IS NULL
CREATE TABLE dbo.users (
    id            INT IDENTITY(1, 1) PRIMARY KEY,
    username      NVARCHAR(50)  NOT NULL CONSTRAINT uq_users_username UNIQUE,  -- không phân biệt hoa/thường (collation CI)
    password_hash VARCHAR(100)  NOT NULL,                                      -- BCrypt
    full_name     NVARCHAR(100) NOT NULL,
    role          VARCHAR(20)   NOT NULL CONSTRAINT ck_users_role CHECK (role IN ('MEMBER', 'LIBRARIAN')),
    member_type   VARCHAR(20)   NULL CONSTRAINT ck_users_member_type CHECK (member_type IN ('STUDENT', 'TEACHER')),
    class_name    NVARCHAR(50)  NULL,                                          -- lớp hoặc tổ/đơn vị
    email         NVARCHAR(100) NULL,
    phone         VARCHAR(20)   NULL,
    birth_date    DATE          NULL,
    status        VARCHAR(20)   NOT NULL CONSTRAINT df_users_status DEFAULT 'ACTIVE'
                  CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'LOCKED')),
    created_at    DATETIME2(0)  NOT NULL CONSTRAINT df_users_created DEFAULT SYSDATETIME(),
    search_norm   NVARCHAR(200) NULL,                                          -- họ tên + lớp, đã bỏ dấu
    -- Thành viên phải có loại (học sinh/giáo viên), thủ thư thì không
    CONSTRAINT ck_users_type_by_role CHECK ((role = 'MEMBER' AND member_type IS NOT NULL)
                                         OR (role = 'LIBRARIAN' AND member_type IS NULL))
);

-- ---------- Đầu sách ----------
IF OBJECT_ID(N'dbo.books', N'U') IS NULL
CREATE TABLE dbo.books (
    id            INT IDENTITY(1, 1) PRIMARY KEY,
    isbn          VARCHAR(30)    NULL,
    title         NVARCHAR(200)  NOT NULL,
    author        NVARCHAR(200)  NOT NULL,
    category      NVARCHAR(100)  NOT NULL,
    publisher     NVARCHAR(200)  NULL,
    publish_year  INT            NULL CONSTRAINT ck_books_year CHECK (publish_year BETWEEN 0 AND 9999),
    description   NVARCHAR(1000) NULL,
    created_at    DATETIME2(0)   NOT NULL CONSTRAINT df_books_created DEFAULT SYSDATETIME(),
    title_norm    NVARCHAR(200)  NULL,
    author_norm   NVARCHAR(200)  NULL,
    category_norm NVARCHAR(100)  NULL
);

-- ISBN duy nhất nhưng cho phép nhiều sách chưa có ISBN (UNIQUE thường chỉ cho một NULL)
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ux_books_isbn')
CREATE UNIQUE INDEX ux_books_isbn ON dbo.books (isbn) WHERE isbn IS NOT NULL;

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_books_title_norm')
CREATE INDEX ix_books_title_norm ON dbo.books (title_norm);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_books_category')
CREATE INDEX ix_books_category ON dbo.books (category);

-- ---------- Bản sao ----------
IF OBJECT_ID(N'dbo.book_copies', N'U') IS NULL
CREATE TABLE dbo.book_copies (
    id             INT IDENTITY(1, 1) PRIMARY KEY,
    book_id        INT           NOT NULL CONSTRAINT fk_copies_book REFERENCES dbo.books (id),
    code           VARCHAR(30)   NOT NULL CONSTRAINT uq_copies_code UNIQUE,     -- ví dụ TV-000012
    shelf_location NVARCHAR(50)  NULL,                                          -- ví dụ Kệ A2
    status         VARCHAR(20)   NOT NULL CONSTRAINT df_copies_status DEFAULT 'AVAILABLE'
                   CONSTRAINT ck_copies_status CHECK (status IN ('AVAILABLE', 'BORROWED', 'RESERVED', 'DAMAGED')),
    note           NVARCHAR(200) NULL
);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_copies_book_status')
CREATE INDEX ix_copies_book_status ON dbo.book_copies (book_id, status);

-- ---------- Phiếu mượn ----------
IF OBJECT_ID(N'dbo.loans', N'U') IS NULL
CREATE TABLE dbo.loans (
    id          INT IDENTITY(1, 1) PRIMARY KEY,
    user_id     INT         NOT NULL CONSTRAINT fk_loans_user REFERENCES dbo.users (id),
    copy_id     INT         NOT NULL CONSTRAINT fk_loans_copy REFERENCES dbo.book_copies (id),
    borrow_date DATE        NOT NULL,
    due_date    DATE        NOT NULL,
    return_date DATE        NULL,
    renew_count INT         NOT NULL CONSTRAINT df_loans_renew DEFAULT 0 CONSTRAINT ck_loans_renew CHECK (renew_count >= 0),
    status      VARCHAR(20) NOT NULL CONSTRAINT df_loans_status DEFAULT 'BORROWED'
                CONSTRAINT ck_loans_status CHECK (status IN ('BORROWED', 'RETURNED')),
    CONSTRAINT ck_loans_dates CHECK (due_date >= borrow_date),
    CONSTRAINT ck_loans_return CHECK ((status = 'BORROWED' AND return_date IS NULL)
                                   OR (status = 'RETURNED' AND return_date IS NOT NULL))
);

-- Chốt chặn cuối cùng ở tầng CSDL: một bản sao chỉ có tối đa MỘT phiếu mượn đang mở.
-- Kể cả khi khóa trong ứng dụng bị bỏ sót, INSERT thứ hai sẽ bị từ chối (lỗi 2601).
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ux_loans_active_copy')
CREATE UNIQUE INDEX ux_loans_active_copy ON dbo.loans (copy_id) WHERE status = 'BORROWED';

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_loans_user_status')
CREATE INDEX ix_loans_user_status ON dbo.loans (user_id, status);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_loans_due')
CREATE INDEX ix_loans_due ON dbo.loans (status, due_date);

-- ---------- Đặt trước (hàng chờ FIFO theo reserved_at, id) ----------
IF OBJECT_ID(N'dbo.reservations', N'U') IS NULL
CREATE TABLE dbo.reservations (
    id          INT IDENTITY(1, 1) PRIMARY KEY,
    user_id     INT          NOT NULL CONSTRAINT fk_res_user REFERENCES dbo.users (id),
    book_id     INT          NOT NULL CONSTRAINT fk_res_book REFERENCES dbo.books (id),
    copy_id     INT          NULL CONSTRAINT fk_res_copy REFERENCES dbo.book_copies (id),  -- bản sao được giữ khi READY
    reserved_at DATETIME2(0) NOT NULL CONSTRAINT df_res_reserved DEFAULT SYSDATETIME(),
    ready_at    DATETIME2(0) NULL,
    expire_date DATE         NULL,                                                       -- hạn nhận sách khi READY
    status      VARCHAR(20)  NOT NULL CONSTRAINT df_res_status DEFAULT 'WAITING'
                CONSTRAINT ck_res_status CHECK (status IN ('WAITING', 'READY', 'FULFILLED', 'CANCELLED', 'EXPIRED')),
    CONSTRAINT ck_res_ready CHECK (status <> 'READY' OR (copy_id IS NOT NULL AND expire_date IS NOT NULL))
);

-- Mỗi thành viên chỉ có một lượt đặt trước còn hiệu lực cho mỗi đầu sách
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ux_reservations_active')
CREATE UNIQUE INDEX ux_reservations_active ON dbo.reservations (user_id, book_id) WHERE status IN ('WAITING', 'READY');

-- Một bản sao chỉ được giữ cho một người
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ux_reservations_ready_copy')
CREATE UNIQUE INDEX ux_reservations_ready_copy ON dbo.reservations (copy_id) WHERE status = 'READY';

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_reservations_queue')
CREATE INDEX ix_reservations_queue ON dbo.reservations (book_id, status, reserved_at, id);

-- ---------- Tiền phạt ----------
IF OBJECT_ID(N'dbo.fines', N'U') IS NULL
CREATE TABLE dbo.fines (
    id           INT IDENTITY(1, 1) PRIMARY KEY,
    loan_id      INT          NOT NULL CONSTRAINT uq_fines_loan UNIQUE CONSTRAINT fk_fines_loan REFERENCES dbo.loans (id),
    user_id      INT          NOT NULL CONSTRAINT fk_fines_user REFERENCES dbo.users (id),
    amount       BIGINT       NOT NULL CONSTRAINT ck_fines_amount CHECK (amount >= 0),   -- VNĐ
    overdue_days INT          NOT NULL CONSTRAINT ck_fines_days CHECK (overdue_days > 0),
    paid         BIT          NOT NULL CONSTRAINT df_fines_paid DEFAULT 0,
    created_at   DATETIME2(0) NOT NULL CONSTRAINT df_fines_created DEFAULT SYSDATETIME(),
    paid_at      DATETIME2(0) NULL
);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_fines_user')
CREATE INDEX ix_fines_user ON dbo.fines (user_id, paid);
