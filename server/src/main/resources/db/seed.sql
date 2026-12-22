-- =====================================================================
-- Dữ liệu mẫu (lấy theo nội dung Figma). Chỉ nạp khi DB còn trống.
-- Mật khẩu của MỌI tài khoản mẫu: 123456 (đã băm BCrypt, cost 10).
-- Ngày tháng tính tương đối theo hôm nay để luôn có sách sắp đến hạn / quá hạn.
-- =====================================================================

-- ---------- Tài khoản ----------
SET IDENTITY_INSERT dbo.users ON;
INSERT INTO users (id, username, password_hash, full_name, role, member_type, class_name, email, phone, birth_date, status) VALUES
 (1,  N'thuthu.lan',    N'$2a$10$R58P2S8vm7zr90KAEMhgyuTTeJVG9DjlE/.cwhW8qxMbp9CFHV3yK', N'Nguyễn Thị Lan',    N'LIBRARIAN', NULL,      N'Thư viện',  N'lan.nt@school.edu.vn',      N'0901000001', N'1988-03-12', N'ACTIVE'),
 (2,  N'admin',         N'$2a$10$ufZ1X3w4cs8cMxqksUL3E.j1pUeg5c6YOyyL3PaL5H9rlKlhhpnNi', N'Quản trị hệ thống', N'LIBRARIAN', NULL,      N'Thư viện',  N'admin@school.edu.vn',       NULL,         NULL,         N'ACTIVE'),
 (3,  N'nguyenminhanh', N'$2a$10$YZuMw2BcvTd1242LY43Hg.K3DsKKWvjDY2Lcz9B69cgeRJ0GpIRua', N'Nguyễn Minh Anh',   N'MEMBER',    N'STUDENT', N'12A1',      N'minhanh@student.edu.vn',    N'0912000003', N'2008-09-05', N'ACTIVE'),
 (4,  N'lehoangnam',    N'$2a$10$638Xw1xGAbgFnkXNG71mx.dNyMLngeOpnNkJgtOMHCxvgR5iJ91FS', N'Lê Hoàng Nam',      N'MEMBER',    N'TEACHER', N'Toán',      N'nam.lh@school.edu.vn',      N'0912000004', N'1985-11-20', N'ACTIVE'),
 (5,  N'phamgiahan',    N'$2a$10$wpSJBMsA4UoqGBTYMIZxZurLaGk1WUlX3lF5HoLkLabsBv9OA5VgW', N'Phạm Gia Hân',      N'MEMBER',    N'STUDENT', N'11B2',      N'giahan@student.edu.vn',     N'0912000005', N'2009-02-14', N'ACTIVE'),
 (6,  N'tranquocbao',   N'$2a$10$p6ManhpCmsFCx9XZnCQGV.RpQpFj/zRuVIr2cf/4h0RyU9GNjze0e', N'Trần Quốc Bảo',     N'MEMBER',    N'STUDENT', N'12A3',      N'quocbao@student.edu.vn',    N'0912000006', N'2008-06-30', N'LOCKED'),
 (7,  N'nguyenthanhha', N'$2a$10$MJ2/7wiGToLPMyZkpiYS8u.Moit2kZP2kS/tjBgDVUa2eIePjH4w.', N'Nguyễn Thanh Hà',   N'MEMBER',    N'TEACHER', N'Ngữ văn',   N'ha.nt@school.edu.vn',       N'0912000007', N'1990-01-08', N'ACTIVE'),
 (8,  N'dogiahuy',      N'$2a$10$V/H2jOc0KOCfDG4Q/rzkQee6ZW95/TasiSKpXfbIp.5n3C4xPgX5K', N'Đỗ Gia Huy',        N'MEMBER',    N'STUDENT', N'10A2',      N'giahuy@student.edu.vn',     N'0912000008', N'2010-04-22', N'ACTIVE'),
 (9,  N'lethutrang',    N'$2a$10$9GqNF3fE.CEzjGNcKvCyguaxqXb6qb8ZseDeuteAgp/epAxUdsspW', N'Lê Thu Trang',      N'MEMBER',    N'STUDENT', N'11A1',      N'thutrang@student.edu.vn',   N'0912000009', N'2009-12-01', N'ACTIVE'),
 (10, N'hoangminhduc',  N'$2a$10$MCK5iGPG6wkoEk.b4pUB2eP8rLgEy57Swx3EF4Gn89zHo4Ja.lXtm', N'Hoàng Minh Đức',    N'MEMBER',    N'STUDENT', N'12A2',      N'minhduc@student.edu.vn',    N'0912000010', N'2008-07-17', N'ACTIVE'),
 (11, N'lehaiyen',      N'$2a$10$NxIc0vBJlrBvSF58syFLruWcXb9uYbVdOpvlPLZR1K2RPj3OF5AMK', N'Lê Hải Yến',        N'MEMBER',    N'STUDENT', N'10A5',      N'haiyen@student.edu.vn',     N'0912000011', N'2010-10-10', N'ACTIVE');
SET IDENTITY_INSERT dbo.users OFF;

-- ---------- Đầu sách (ISBN là mã mẫu, không phải ISBN thật) ----------
SET IDENTITY_INSERT dbo.books ON;
INSERT INTO books (id, isbn, title, author, category, publisher, publish_year, description) VALUES
 (1,  N'978-604-0000-001', N'Nhà giả kim',                         N'Paulo Coelho',           N'Văn học nước ngoài', N'NXB Hội Nhà Văn',     2020, N'Hành trình theo đuổi giấc mơ của chàng chăn cừu Santiago.'),
 (2,  N'978-604-0000-002', N'Dế Mèn phiêu lưu ký',                 N'Tô Hoài',                N'Văn học Việt Nam',   N'NXB Kim Đồng',        2021, N'Những cuộc phiêu lưu của chú Dế Mèn qua thế giới loài vật.'),
 (3,  N'978-604-0000-003', N'Lược sử thời gian',                   N'Stephen Hawking',        N'Khoa học',           N'NXB Trẻ',             2019, N'Giới thiệu dễ hiểu về vũ trụ, lỗ đen và thời gian.'),
 (4,  N'978-604-0000-004', N'Tôi thấy hoa vàng trên cỏ xanh',      N'Nguyễn Nhật Ánh',        N'Văn học Việt Nam',   N'NXB Trẻ',             2018, N'Câu chuyện tuổi thơ ở một làng quê nghèo miền Trung.'),
 (5,  N'978-604-0000-005', N'Tuổi trẻ đáng giá bao nhiêu',         N'Rosie Nguyễn',           N'Kỹ năng sống',       N'NXB Hội Nhà Văn',     2021, N'Những trải nghiệm về học tập, đi và đọc của tuổi trẻ.'),
 (6,  N'978-604-0000-006', N'Đắc nhân tâm',                        N'Dale Carnegie',          N'Kỹ năng sống',       N'NXB Tổng hợp TP.HCM', 2020, N'Nghệ thuật giao tiếp và thu phục lòng người.'),
 (7,  N'978-604-0000-007', N'Sapiens: Lược sử loài người',         N'Yuval Noah Harari',      N'Lịch sử',            N'NXB Thế Giới',        2021, N'Lịch sử loài người từ thời đồ đá đến hiện đại.'),
 (8,  N'978-604-0000-008', N'Số đỏ',                               N'Vũ Trọng Phụng',         N'Văn học Việt Nam',   N'NXB Văn Học',         2017, N'Tiểu thuyết trào phúng về xã hội thành thị thời Pháp thuộc.'),
 (9,  N'978-604-0000-009', N'Truyện Kiều',                         N'Nguyễn Du',              N'Văn học Việt Nam',   N'NXB Giáo Dục',        2016, N'Kiệt tác thơ lục bát của văn học Việt Nam.'),
 (10, N'978-604-0000-010', N'Cho tôi xin một vé đi tuổi thơ',      N'Nguyễn Nhật Ánh',        N'Văn học Việt Nam',   N'NXB Trẻ',             2018, N'Góc nhìn hài hước và trong trẻo về tuổi thơ.'),
 (11, N'978-604-0000-011', N'Mạng máy tính: Cách tiếp cận top-down',N'James Kurose, Keith Ross',N'Tin học',           N'NXB Giáo Dục',        2022, N'Giáo trình mạng máy tính: ứng dụng, giao vận, mạng, liên kết.'),
 (12, N'978-604-0000-012', N'Clean Code',                          N'Robert C. Martin',       N'Tin học',            N'NXB Bách Khoa',       2019, N'Nguyên tắc viết mã nguồn sạch, dễ đọc và dễ bảo trì.'),
 (13, N'978-604-0000-013', N'Vũ trụ',                              N'Carl Sagan',             N'Khoa học',           N'NXB Thế Giới',        2020, N'Hành trình khám phá vũ trụ và vị trí của con người.'),
 (14, N'978-604-0000-014', N'Hoàng tử bé',                         N'Antoine de Saint-Exupéry',N'Văn học nước ngoài',N'NXB Kim Đồng',        2019, N'Câu chuyện triết lý nhẹ nhàng về tình bạn và tình yêu.'),
 (15, N'978-604-0000-015', N'Đại Việt sử ký toàn thư',             N'Ngô Sĩ Liên',            N'Lịch sử',            N'NXB Văn Học',         2015, N'Bộ quốc sử ghi chép lịch sử Việt Nam thời phong kiến.');
SET IDENTITY_INSERT dbo.books OFF;

-- ---------- Bản sao ----------
-- Trạng thái BORROWED/RESERVED phải khớp với loans/reservations bên dưới.
SET IDENTITY_INSERT dbo.book_copies ON;
INSERT INTO book_copies (id, book_id, code, shelf_location, status, note) VALUES
 (1,  1,  N'TV-000001', N'Kệ A1', N'BORROWED',  NULL),
 (2,  1,  N'TV-000002', N'Kệ A1', N'BORROWED',  NULL),
 (3,  1,  N'TV-000003', N'Kệ A1', N'AVAILABLE', N'Tình trạng tốt'),
 (4,  1,  N'TV-000004', N'Kệ A1', N'AVAILABLE', N'Tình trạng tốt'),
 (5,  2,  N'TV-000005', N'Kệ A2', N'AVAILABLE', N'Tình trạng tốt'),
 (6,  2,  N'TV-000006', N'Kệ A2', N'RESERVED',  N'Đang chờ nhận'),
 (7,  2,  N'TV-000007', N'Kệ A2', N'AVAILABLE', N'Tình trạng tốt'),
 (8,  3,  N'TV-000008', N'Kệ C1', N'BORROWED',  NULL),
 (9,  3,  N'TV-000009', N'Kệ C1', N'AVAILABLE', N'Tình trạng tốt'),
 (10, 3,  N'TV-000010', N'Kệ C1', N'AVAILABLE', N'Tình trạng tốt'),
 (11, 4,  N'TV-000011', N'Kệ A3', N'BORROWED',  NULL),
 (12, 4,  N'TV-000012', N'Kệ A3', N'AVAILABLE', N'Tình trạng tốt'),
 (13, 4,  N'TV-000013', N'Kệ A3', N'AVAILABLE', N'Tình trạng tốt'),
 (14, 4,  N'TV-000014', N'Kệ A3', N'AVAILABLE', N'Tình trạng tốt'),
 (15, 4,  N'TV-000015', N'Kệ A3', N'AVAILABLE', N'Tình trạng tốt'),
 (16, 5,  N'TV-000016', N'Kệ B1', N'BORROWED',  NULL),
 (17, 5,  N'TV-000017', N'Kệ B1', N'AVAILABLE', N'Tình trạng tốt'),
 (18, 5,  N'TV-000018', N'Kệ B1', N'AVAILABLE', N'Tình trạng tốt'),
 (19, 5,  N'TV-000019', N'Kệ B1', N'AVAILABLE', N'Tình trạng tốt'),
 (20, 6,  N'TV-000020', N'Kệ B2', N'BORROWED',  NULL),
 (21, 6,  N'TV-000021', N'Kệ B2', N'BORROWED',  NULL),
 (22, 6,  N'TV-000022', N'Kệ B2', N'BORROWED',  NULL),
 (23, 7,  N'TV-000023', N'Kệ D1', N'BORROWED',  NULL),
 (24, 7,  N'TV-000024', N'Kệ D1', N'AVAILABLE', N'Tình trạng tốt'),
 (25, 7,  N'TV-000025', N'Kệ D1', N'AVAILABLE', N'Tình trạng tốt'),
 (26, 7,  N'TV-000026', N'Kệ D1', N'AVAILABLE', N'Tình trạng tốt'),
 (27, 8,  N'TV-000027', N'Kệ A4', N'AVAILABLE', N'Tình trạng tốt'),
 (28, 8,  N'TV-000028', N'Kệ A4', N'AVAILABLE', N'Tình trạng tốt'),
 (29, 9,  N'TV-000029', N'Kệ A4', N'AVAILABLE', N'Tình trạng tốt'),
 (30, 9,  N'TV-000030', N'Kệ A4', N'AVAILABLE', N'Tình trạng tốt'),
 (31, 9,  N'TV-000031', N'Kệ A4', N'AVAILABLE', N'Tình trạng tốt'),
 (32, 10, N'TV-000032', N'Kệ A3', N'AVAILABLE', N'Tình trạng tốt'),
 (33, 10, N'TV-000033', N'Kệ A3', N'AVAILABLE', N'Tình trạng tốt'),
 (34, 10, N'TV-000034', N'Kệ A3', N'AVAILABLE', N'Tình trạng tốt'),
 (35, 11, N'TV-000035', N'Kệ E1', N'BORROWED',  NULL),
 (36, 11, N'TV-000036', N'Kệ E1', N'AVAILABLE', N'Tình trạng tốt'),
 (37, 11, N'TV-000037', N'Kệ E1', N'AVAILABLE', N'Tình trạng tốt'),
 (38, 12, N'TV-000038', N'Kệ E1', N'AVAILABLE', N'Tình trạng tốt'),
 (39, 12, N'TV-000039', N'Kệ E1', N'AVAILABLE', N'Tình trạng tốt'),
 (40, 13, N'TV-000040', N'Kệ C1', N'AVAILABLE', N'Tình trạng tốt'),
 (41, 13, N'TV-000041', N'Kệ C1', N'DAMAGED',   N'Rách bìa, chờ sửa'),
 (42, 14, N'TV-000042', N'Kệ B3', N'AVAILABLE', N'Tình trạng tốt'),
 (43, 14, N'TV-000043', N'Kệ B3', N'AVAILABLE', N'Tình trạng tốt'),
 (44, 14, N'TV-000044', N'Kệ B3', N'AVAILABLE', N'Tình trạng tốt'),
 (45, 15, N'TV-000045', N'Kệ D2', N'BORROWED',  NULL);
SET IDENTITY_INSERT dbo.book_copies OFF;

-- ---------- Phiếu mượn đang mở (hạn 14 ngày, mỗi lần gia hạn +14 ngày) ----------
SET IDENTITY_INSERT dbo.loans ON;
INSERT INTO loans (id, user_id, copy_id, borrow_date, due_date, return_date, renew_count, status) VALUES
 -- Nguyễn Minh Anh: 1 quá hạn 3 ngày, 1 còn 2 ngày, 1 đã gia hạn còn 16 ngày
 (1,  3,  1,  CAST(DATEADD(DAY, -17, GETDATE()) AS DATE), CAST(DATEADD(DAY, -3, GETDATE()) AS DATE),  NULL, 0, N'BORROWED'),
 (2,  3,  23, CAST(DATEADD(DAY, -12, GETDATE()) AS DATE), CAST(DATEADD(DAY, 2, GETDATE()) AS DATE),  NULL, 0, N'BORROWED'),
 (3,  3,  11, CAST(DATEADD(DAY, -12, GETDATE()) AS DATE), CAST(DATEADD(DAY, 16, GETDATE()) AS DATE), NULL, 1, N'BORROWED'),
 -- Các thành viên khác (có 3 người quá hạn để màn "Quá hạn" có dữ liệu)
 (4,  9,  2,  CAST(DATEADD(DAY, -19, GETDATE()) AS DATE), CAST(DATEADD(DAY, -5, GETDATE()) AS DATE),  NULL, 0, N'BORROWED'),
 (5,  10, 20, CAST(DATEADD(DAY, -16, GETDATE()) AS DATE), CAST(DATEADD(DAY, -2, GETDATE()) AS DATE),  NULL, 0, N'BORROWED'),
 (6,  5,  8,  CAST(DATEADD(DAY, -22, GETDATE()) AS DATE), CAST(DATEADD(DAY, -8, GETDATE()) AS DATE),  NULL, 0, N'BORROWED'),
 (7,  8,  21, CAST(DATEADD(DAY, -5, GETDATE()) AS DATE),  CAST(DATEADD(DAY, 9, GETDATE()) AS DATE),  NULL, 0, N'BORROWED'),
 (8,  8,  16, CAST(DATEADD(DAY, -3, GETDATE()) AS DATE),  CAST(DATEADD(DAY, 11, GETDATE()) AS DATE), NULL, 0, N'BORROWED'),
 (9,  4,  22, CAST(DATEADD(DAY, -10, GETDATE()) AS DATE), CAST(DATEADD(DAY, 4, GETDATE()) AS DATE),  NULL, 0, N'BORROWED'),
 (10, 7,  45, CAST(DATEADD(DAY, -7, GETDATE()) AS DATE),  CAST(DATEADD(DAY, 7, GETDATE()) AS DATE),  NULL, 0, N'BORROWED'),
 (11, 4,  35, CAST(DATEADD(DAY, -2, GETDATE()) AS DATE),  CAST(DATEADD(DAY, 12, GETDATE()) AS DATE), NULL, 0, N'BORROWED');
SET IDENTITY_INSERT dbo.loans OFF;

-- ---------- Phiếu mượn đã trả (lịch sử) ----------
SET IDENTITY_INSERT dbo.loans ON;
INSERT INTO loans (id, user_id, copy_id, borrow_date, due_date, return_date, renew_count, status) VALUES
 (12, 3, 5,  CAST(DATEADD(DAY, -60, GETDATE()) AS DATE), CAST(DATEADD(DAY, -46, GETDATE()) AS DATE), CAST(DATEADD(DAY, -43, GETDATE()) AS DATE), 0, N'RETURNED'), -- trễ 3 ngày
 (13, 3, 27, CAST(DATEADD(DAY, -40, GETDATE()) AS DATE), CAST(DATEADD(DAY, -26, GETDATE()) AS DATE), CAST(DATEADD(DAY, -22, GETDATE()) AS DATE), 0, N'RETURNED'), -- trễ 4 ngày
 (14, 3, 29, CAST(DATEADD(DAY, -30, GETDATE()) AS DATE), CAST(DATEADD(DAY, -16, GETDATE()) AS DATE), CAST(DATEADD(DAY, -18, GETDATE()) AS DATE), 0, N'RETURNED'), -- đúng hạn
 (15, 9, 32, CAST(DATEADD(DAY, -25, GETDATE()) AS DATE), CAST(DATEADD(DAY, -11, GETDATE()) AS DATE), CAST(DATEADD(DAY, -12, GETDATE()) AS DATE), 0, N'RETURNED');
SET IDENTITY_INSERT dbo.loans OFF;

-- ---------- Tiền phạt (5.000đ/ngày) – tổng 35.000đ của Minh Anh như Figma ----------
SET IDENTITY_INSERT dbo.fines ON;
INSERT INTO fines (id, loan_id, user_id, amount, overdue_days, paid, created_at, paid_at) VALUES
 (1, 12, 3, 15000, 3, 1, DATEADD(DAY, -43, SYSDATETIME()), DATEADD(DAY, -43, SYSDATETIME())),
 (2, 13, 3, 20000, 4, 0, DATEADD(DAY, -22, SYSDATETIME()), NULL);
SET IDENTITY_INSERT dbo.fines OFF;

-- ---------- Đặt trước ----------
-- Đắc nhân tâm (book 6) hết bản → hàng chờ FIFO: Hải Yến (1), Minh Anh (2), Gia Hân (3)
SET IDENTITY_INSERT dbo.reservations ON;
INSERT INTO reservations (id, user_id, book_id, copy_id, reserved_at, ready_at, expire_date, status) VALUES
 (1, 3,  2,  6,    DATEADD(DAY, -3, SYSDATETIME()),  DATEADD(DAY, -1, SYSDATETIME()), CAST(DATEADD(DAY, 2, GETDATE()) AS DATE), N'READY'),
 (2, 11, 6,  NULL, DATEADD(DAY, -6, SYSDATETIME()),  NULL, NULL, N'WAITING'),
 (3, 3,  6,  NULL, DATEADD(DAY, -4, SYSDATETIME()),  NULL, NULL, N'WAITING'),
 (4, 5,  6,  NULL, DATEADD(DAY, -1, SYSDATETIME()),  NULL, NULL, N'WAITING'),
 (5, 9,  15, NULL, DATEADD(DAY, -2, SYSDATETIME()),  NULL, NULL, N'WAITING'),
 (6, 8,  2,  NULL, DATEADD(DAY, -10, SYSDATETIME()), NULL, NULL, N'CANCELLED');
SET IDENTITY_INSERT dbo.reservations OFF;
