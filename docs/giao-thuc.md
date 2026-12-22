# Giao thức Client – Server

Tài liệu đặc tả giao thức ứng dụng của **Remote School Library Management**.
Mã nguồn tương ứng: [`Command`](../common/src/main/java/edu/library/common/protocol/Command.java),
[`Request`](../common/src/main/java/edu/library/common/protocol/Request.java),
[`Response`](../common/src/main/java/edu/library/common/protocol/Response.java),
[`RequestDispatcher`](../server/src/main/java/edu/library/server/dispatch/RequestDispatcher.java).

## 1. Tầng vận chuyển

| Mục | Quy ước |
|---|---|
| Giao thức | TCP, cổng mặc định **8080** |
| Mã hóa | UTF-8 |
| Đóng khung (framing) | **Mỗi message là một dòng JSON**, kết thúc bằng `\n`. Chuỗi JSON không bao giờ chứa ký tự xuống dòng thật (Gson tự escape `\n`). |
| Độ dài tối đa | 1.000.000 ký tự/dòng – vượt quá: server trả lỗi `BAD_REQUEST` rồi đóng kết nối |
| Kết nối | Client giữ **một kết nối lâu dài**; có thể gửi nhiều request liên tiếp. Server xử lý các request của *cùng một kết nối* theo thứ tự, các kết nối khác nhau chạy song song (mỗi kết nối một thread trong pool). |
| Quá tải | Khi pool hết thread, server gửi một response lỗi (không có `requestId`): `"Server đang quá tải, vui lòng thử lại sau."` rồi đóng kết nối |
| Ngày giờ | Chuỗi ISO-8601: `"2026-12-29"` (ngày), `"2026-12-15T22:03:48"` (ngày giờ) |
| Tiền | Số nguyên VNĐ, ví dụ `15000` |

## 2. Cấu trúc message

### Request (client → server)
```json
{"requestId":"7","command":"BORROW","token":"1zxhEl82g8HIclzX…","data":{"copyId":38}}
```
| Trường | Kiểu | Bắt buộc | Ý nghĩa |
|---|---|---|---|
| `requestId` | string | nên có | Client tự sinh (tăng dần). Server chép lại vào response để client ghép đúng cặp. |
| `command` | string | ✔ | Một giá trị trong bảng lệnh bên dưới |
| `token` | string | lệnh cần đăng nhập | Token nhận được từ `LOGIN` |
| `data` | object | tùy lệnh | Tham số của lệnh |

### Response (server → client)
```json
{"requestId":"7","status":"ERROR","code":"CONFLICT","message":"Bản sao vừa được người khác mượn."}
```
| Trường | Kiểu | Ý nghĩa |
|---|---|---|
| `requestId` | string | Bằng `requestId` của request |
| `status` | `OK` \| `ERROR` | Kết quả |
| `code` | string | Chỉ có khi `ERROR` – xem mục 3 |
| `message` | string | Thông báo tiếng Việt hiển thị cho người dùng |
| `data` | object \| array \| null | Dữ liệu trả về |

## 3. Mã lỗi

| `code` | Khi nào | Client xử lý |
|---|---|---|
| `BAD_REQUEST` | JSON hỏng, thiếu/sai trường, lệnh chưa hỗ trợ, dữ liệu không hợp lệ | Toast đỏ / lỗi trên form |
| `UNAUTHORIZED` | Sai tài khoản/mật khẩu; token thiếu, sai hoặc hết hạn (không hoạt động 60 phút, server khởi động lại) | Hộp thoại "Phiên đăng nhập đã hết hạn" → về màn đăng nhập |
| `FORBIDDEN` | Tài khoản bị khóa; chọn sai vai trò khi đăng nhập; Thành viên gọi lệnh của Thủ thư; thao tác trên dữ liệu của người khác | Toast đỏ |
| `NOT_FOUND` | Không tìm thấy sách / bản sao / phiếu / tài khoản | Toast đỏ |
| `CONFLICT` | **Xung đột đồng thời**: bản sao vừa bị người khác mượn, phiếu đã được trả, trùng tên đăng nhập/mã bản sao | Toast vàng "Xung đột dữ liệu" + làm mới dữ liệu |
| `RULE_VIOLATION` | Vi phạm quy định: quá 5 sách, quá số lần gia hạn, sách quá hạn không gia hạn được, đặt trước khi sách còn, xóa dữ liệu có lịch sử… | Toast đỏ với lý do cụ thể |
| `INTERNAL` | Lỗi không mong muốn ở server (đã ghi log) | Toast đỏ |

Thứ tự kiểm tra ở server: **phân tích JSON → kiểm tra token (nếu lệnh yêu cầu) → kiểm tra quyền Thủ thư → tìm handler → xử lý**.

## 4. Danh sách lệnh (24 lệnh)

Ký hiệu cột **Quyền**: 🌐 không cần đăng nhập · 👤 đã đăng nhập (Thành viên hoặc Thủ thư) · 🛡 chỉ Thủ thư.

| # | Lệnh | Quyền | Mô tả ngắn |
|---|---|---|---|
| 1 | `PING` | 🌐 | Kiểm tra server sống |
| 2 | `LOGIN` | 🌐 | Đăng nhập, nhận token |
| 3 | `LOGOUT` | 👤 | Hủy phiên |
| 4 | `CHANGE_PASSWORD` | 👤 | Đổi mật khẩu |
| 5 | `UPDATE_PROFILE` | 👤 | Sửa email, SĐT, ngày sinh |
| 6 | `SEARCH_BOOK` | 👤 | Tìm kiếm sách |
| 7 | `GET_BOOK_DETAIL` | 👤 | Chi tiết sách + bản sao |
| 8 | `BORROW` | 👤 | Mượn sách (Thủ thư: mượn hộ) |
| 9 | `RETURN` | 👤 | Trả sách |
| 10 | `RENEW` | 👤 | Gia hạn |
| 11 | `RESERVE` | 👤 | Đặt trước |
| 12 | `CANCEL_RESERVATION` | 👤 | Hủy đặt trước |
| 13 | `MY_LOANS` | 👤 | Sách đang mượn |
| 14 | `MY_RESERVATIONS` | 👤 | Đặt trước còn hiệu lực |
| 15 | `HISTORY` | 👤 | Lịch sử mượn trả & tiền phạt |
| 16 | `CRUD_USER` | 🛡 | Quản lý tài khoản |
| 17 | `CRUD_BOOK` | 🛡 | Quản lý đầu sách |
| 18 | `CRUD_COPY` | 🛡 | Quản lý bản sao |
| 19 | `LIST_OVERDUE` | 🛡 | Danh sách quá hạn |
| 20 | `LIST_RESERVATIONS` | 🛡 | Hàng chờ đặt trước theo đầu sách |
| 21 | `PREVIEW_TRANSACTION` | 🛡 | Xem trước giao dịch tại quầy |
| 22 | `DASHBOARD` | 🛡 | Số liệu màn Tổng quan |
| 23 | `SERVER_STATS` | 🛡 | Trạng thái server (màn Giám sát) |
| 24 | `REGISTER` | 🌐 | Tự đăng ký tài khoản Thành viên |

---

### 4.1 Tài khoản & phiên

#### `PING` 🌐
- **data:** không có
- **OK data:** `{"serverTime":"2026-12-15T22:05:31","version":"1.0.0"}`
- Dùng cho badge "Khả dụng" ở màn đăng nhập và heartbeat mỗi 5 giây.

#### `LOGIN` 🌐
- **data:** `{"username":"nguyenminhanh","password":"123456","role":"MEMBER"}` – `role` (`MEMBER`/`LIBRARIAN`) tùy chọn; nếu có, server kiểm tra khớp vai trò.
- **OK data:** `LoginResult`
  ```json
  {"token":"…","user":{"id":3,"username":"nguyenminhanh","fullName":"Nguyễn Minh Anh","role":"MEMBER",
   "memberType":"STUDENT","className":"12A1","status":"ACTIVE", …},
   "rules":{"loanDays":14,"maxActiveLoans":5,"maxRenewals":2,"renewDays":14,"finePerDay":5000,"reservationHoldDays":3}}
  ```
  Không bao giờ chứa hash mật khẩu.
- **Lỗi:** `BAD_REQUEST` (thiếu trường) · `UNAUTHORIZED` "Tên đăng nhập hoặc mật khẩu không đúng." · `FORBIDDEN` (tài khoản bị khóa / sai vai trò)

#### `REGISTER` 🌐
- **data:** `{"fullName":"Võ Thị Bích Ngọc","username":"vothibichngoc","password":"matkhau1","memberType":"STUDENT","className":"11A3","email":"…"?,"phone":"…"?}`
  - `memberType`: `STUDENT` (Học sinh) hoặc `TEACHER` (Giáo viên); `className`: lớp hoặc tổ/đơn vị – bắt buộc.
  - `username`: 3–30 ký tự `a-z 0-9 . _`; `password` ≥ 6 ký tự.
- **OK data:** `User` vừa tạo · message `"Đăng ký thành công! Mã thành viên của bạn là TV0012. Hãy đăng nhập để bắt đầu mượn sách."`
- **Bảo mật:** server **luôn** tạo tài khoản `role = MEMBER`, `status = ACTIVE`; mọi trường `role`/`status` client gửi kèm đều bị bỏ qua → không thể tự đăng ký quyền Thủ thư. Mật khẩu được băm BCrypt.
- **Lỗi:** `CONFLICT` "Tên đăng nhập “…” đã tồn tại." (không phân biệt hoa thường) · `BAD_REQUEST` (thiếu họ tên/lớp, tên đăng nhập hoặc mật khẩu không hợp lệ, email/SĐT sai định dạng)
- Client không tự đăng nhập sau khi đăng ký: quay về màn Đăng nhập với tên đăng nhập điền sẵn.

#### `LOGOUT` 👤
- **data:** không có · **OK data:** `null`. Token bị hủy ngay.

#### `CHANGE_PASSWORD` 👤
- **data:** `{"oldPassword":"123456","newPassword":"matkhaumoi"}` (mới ≥ 6 ký tự, khác mật khẩu cũ)
- **OK data:** `null`. Các phiên khác của tài khoản bị đăng xuất.
- **Lỗi:** `BAD_REQUEST` (sai mật khẩu hiện tại / mật khẩu mới không hợp lệ)

#### `UPDATE_PROFILE` 👤
- **data:** `{"email":"a@b.vn","phone":"0912345678","birthDate":"2008-09-05"}` (trường rỗng = xóa)
- **OK data:** `User` đã cập nhật · **Lỗi:** `BAD_REQUEST` (email/SĐT/ngày sinh không hợp lệ)

### 4.2 Sách

#### `SEARCH_BOOK` 👤
- **data:** `BookSearchCriteria` – mọi trường tùy chọn
  | Trường | Giá trị |
  |---|---|
  | `keyword` | Từ khóa, **không phân biệt hoa thường và dấu** |
  | `field` | `ALL` (mặc định) \| `TITLE` \| `AUTHOR` \| `ISBN` |
  | `author`, `category` | Lọc chính xác |
  | `yearFrom`, `yearTo` | Khoảng năm xuất bản |
  | `onlyAvailable` | `true` = chỉ sách còn bản Có sẵn |
  | `sort` | `RELEVANCE` (mặc định) \| `TITLE` \| `NEWEST` \| `MOST_AVAILABLE` |
  | `page`, `pageSize` | Bắt đầu từ 1; `pageSize` ≤ 100 (mặc định 20) |
- **OK data:** `BookSearchResult` = `{"items":[Book…],"total":15,"page":1,"pageSize":12,"categories":[…],"authors":[…]}`;
  mỗi `Book` có `totalCopies`, `availableCopies`, `waitingCount`.
- **Lỗi:** `BAD_REQUEST` (`yearFrom` > `yearTo`)

#### `GET_BOOK_DETAIL` 👤
- **data:** `{"bookId":2}`
- **OK data:** `BookDetailResult` = `{"book":{…,"copies":[BookCopy…]},"borrowedByMe":false,"myReservation":{…}|null,"loanDays":14,"maxRenewals":2}`;
  `BookCopy` có `code`, `shelfLocation`, `status` (`AVAILABLE`/`BORROWED`/`RESERVED`/`DAMAGED`), `note`, `expectedReturnDate`.
- **Lỗi:** `BAD_REQUEST` (thiếu `bookId`) · `NOT_FOUND`

### 4.3 Mượn – trả – gia hạn

#### `BORROW` 👤
- **data** (một trong các dạng):
  - `{"copyId":38}` – mượn **đúng** bản sao này
  - `{"bookId":4}` – mượn một bản bất kỳ còn sẵn (ưu tiên bản đang được giữ cho người mượn)
  - `{"copyCode":"TV-000038"}` – theo mã bản sao (quầy)
  - Thủ thư thêm `"userId":5` để **mượn hộ** thành viên
- **OK data:** `Loan` `{"id":16,"userId":5,"copyId":38,"borrowDate":"2026-12-15","dueDate":"2026-12-29","renewCount":0,"status":"BORROWED","bookTitle":"Clean Code","copyCode":"TV-000038",…}` · message `"Mượn sách thành công. Hạn trả: 29/12/2026."`
- **Lỗi:**
  - `CONFLICT` **"Bản sao vừa được người khác mượn."**
  - `RULE_VIOLATION`: "Đã đạt giới hạn 5 sách đang mượn…", "Bạn đang mượn một bản của sách này rồi.", "Bản sao … đang hỏng…", "Bản sao … đang được giữ cho người đặt trước.", "Sách hiện đã hết bản có sẵn. Bạn có thể đặt trước."
  - `FORBIDDEN` (tài khoản khóa; Thành viên gửi `userId` của người khác) · `NOT_FOUND`
- **Đảm bảo đồng thời:** khóa riêng bản sao → transaction → đọc lại trạng thái → `UPDATE … WHERE status = …` → commit. Xem README mục 10.

#### `RETURN` 👤
- **data:** `{"loanId":1}` hoặc `{"copyCode":"TV-000020"}`; Thủ thư thêm `"finePaid":true` (đã thu tiền tại quầy), `"damaged":true` (đánh dấu bản sao Hỏng). Thành viên chỉ trả được phiếu của mình, không đặt được 2 cờ trên.
- **OK data:** `ReturnResult` `{"loan":{…,"status":"RETURNED"},"overdueDays":2,"fineAmount":10000,"finePaid":true,"reservedForName":"Lê Hải Yến"}`
  - Tiền phạt = số ngày trễ × `finePerDay`.
  - Nếu có người chờ, người **đầu hàng (FIFO)** chuyển `READY`, bản sao chuyển `RESERVED` (giữ `reservationHoldDays` ngày); ngược lại về `AVAILABLE`.
- **Lỗi:** `CONFLICT` "Phiếu mượn này đã được trả trước đó." · `FORBIDDEN` · `NOT_FOUND` "Không tìm thấy phiếu mượn đang mở."

#### `RENEW` 👤
- **data:** `{"loanId":2}` · **OK data:** `Loan` (hạn mới = hạn cũ + `renewDays`, `renewCount` + 1)
- **Lỗi `RULE_VIOLATION`:** đã gia hạn tối đa; sách đã quá hạn; có người đang chờ đặt trước · `CONFLICT` (bị cập nhật song song) · `FORBIDDEN`

#### `MY_LOANS` 👤
- **OK data:** `[Loan…]` – sách đang mượn, hạn gần nhất trước; `fineAmount` = phạt **tạm tính** nếu quá hạn; `hasWaitingReservations` cho biết có thể gia hạn không.

#### `HISTORY` 👤
- **data:** `{"months":3}` (≤ 0 = toàn bộ)
- **OK data:** `HistoryResult` `{"loans":[Loan…],"totalLoans":6,"lateReturns":3,"totalFine":35000,"unpaidFine":20000}`;
  với phiếu đã trả, `fineAmount`/`finePaid` lấy từ bảng tiền phạt.

### 4.4 Đặt trước

#### `RESERVE` 👤
- **data:** `{"bookId":6}`
- **OK data:** `Reservation` `{"id":7,"status":"WAITING","queuePosition":4,"queueSize":4,"bookTitle":"Đắc nhân tâm",…}`
- **Lỗi `RULE_VIOLATION`:** "Sách vẫn còn bản có sẵn, bạn có thể mượn ngay.", "Bạn đã đặt trước sách này rồi.", "Bạn đang mượn một bản của sách này."

#### `CANCEL_RESERVATION` 👤
- **data:** `{"reservationId":7}` (Thủ thư hủy được của người khác)
- **OK data:** `Reservation` (`CANCELLED`). Nếu lượt đang `READY`, bản sao đang giữ chuyển cho người kế tiếp hoặc về `AVAILABLE`.
- **Lỗi:** `FORBIDDEN` · `RULE_VIOLATION` (lượt đã kết thúc)

#### `MY_RESERVATIONS` 👤
- **OK data:** `[Reservation…]` – `READY` trước (kèm `copyCode`, `expireDate`), sau đó `WAITING` (kèm `queuePosition`, `queueSize`).

Trạng thái đặt trước: `WAITING` → `READY` (có sách, giữ N ngày) → `FULFILLED` (đã mượn) | `EXPIRED` (quá hạn nhận – job nền mỗi 60 giây) | `CANCELLED`.

### 4.5 Quản trị (Thủ thư)

Các lệnh `CRUD_*` nhận `data.action` = `LIST` | `GET` | `CREATE` | `UPDATE` | `DELETE` (mặc định `LIST`).

#### `CRUD_USER` 🛡
| action | data | OK data |
|---|---|---|
| `LIST` | `{"keyword","type":"STUDENT\|TEACHER\|LIBRARIAN","status":"ACTIVE\|LOCKED","page","pageSize"}` | `UserPage` `{"items":[User…(có activeLoanCount)],"total","page","pageSize"}` |
| `GET` | `{"id":3}` | `User` |
| `CREATE` | `{"user":{"username","fullName","role","memberType","className","email","phone"},"password":"…"}` | `User` |
| `UPDATE` | `{"user":{"id",…,"status":"LOCKED"},"newPassword":"…"?}` | `User` – khóa tài khoản / đặt lại mật khẩu ⇒ đăng xuất mọi phiên của người đó |
| `DELETE` | `{"id":12}` | `null` |

Lỗi: `CONFLICT` (trùng tên đăng nhập) · `BAD_REQUEST` (dữ liệu không hợp lệ) · `RULE_VIOLATION` (xóa tài khoản có lịch sử; tự khóa/xóa chính mình).

#### `CRUD_BOOK` 🛡
| action | data | OK data |
|---|---|---|
| `LIST` | các trường của `BookSearchCriteria` | `BookSearchResult` |
| `GET` | `{"id":6}` | `Book` kèm `copies` |
| `CREATE` / `UPDATE` | `{"book":{"id"?, "title","author","category","publishYear","isbn","publisher","description"}}` | `Book` |
| `DELETE` | `{"id":16}` | `null` – lỗi `RULE_VIOLATION` nếu có bản sao đang mượn/giữ hoặc đã có lịch sử |

#### `CRUD_COPY` 🛡
| action | data | OK data |
|---|---|---|
| `LIST` | `{"bookId":6}` | `[BookCopy…]` |
| `CREATE` | `{"bookId":6,"code"?:"TV-…","shelfLocation","note"}` – bỏ trống `code` để tự sinh | `BookCopy` – nếu đầu sách có người chờ, bản mới được giữ ngay (`RESERVED`) |
| `UPDATE` | `{"id":3,"shelfLocation","note","status":"AVAILABLE\|DAMAGED"}` | `BookCopy` – chỉ chuyển được Có sẵn ↔ Hỏng |
| `DELETE` | `{"id":46}` | `null` – chỉ xóa bản sao chưa từng được mượn |

#### `LIST_OVERDUE` 🛡
- **OK data:** `[OverdueEntry…]` – `{"loan":Loan,"className":"Học sinh · 11B2","phone","email","overdueDays":8,"fineAmount":40000}`, trễ nhiều nhất trước.

#### `LIST_RESERVATIONS` 🛡
- **OK data:** `[ReservationQueue…]` – `{"bookId","title","author","totalCopies","borrowedCopies","entries":[Reservation…]}` (READY trước, sau đó WAITING theo FIFO).

#### `PREVIEW_TRANSACTION` 🛡 – *không ghi CSDL*
- **data:** `{"mode":"BORROW","memberCode":"TV0005","copyCode":"TV-000003"}` hoặc `{"mode":"RETURN","copyCode":"TV-000020"}`
  (`memberCode` nhận `TV0005`, id hoặc tên đăng nhập)
- **OK data:** `TransactionPreview` `{"mode","member":User,"unpaidFine","copy":BookCopy,"loan"(RETURN),"expectedDueDate"(BORROW),"overdueDays","fineAmount","canProceed":true,"blockReason":null,"nextReservationName"}`
- Khi Thủ thư xác nhận, client gửi `BORROW {"userId","copyCode"}` / `RETURN {"copyCode","finePaid","damaged"}` – server kiểm tra lại toàn bộ.

#### `DASHBOARD` 🛡
- **OK data:** `DashboardStats` – `totalBooks`, `booksAddedThisMonth`, `totalCopies`, `availableCopies`, `borrowedCopies`, `reservedCopies`, `damagedCopies`, `loansToday`, `overdueLoans`, `waitingReservations`, `readyReservations`, `totalMembers`, `unpaidFines`, `loansLast7Days:[{date,count}]`, `topBooksThisMonth:[{bookId,title,author,category,count}]`.

#### `SERVER_STATS` 🛡
- **OK data:** `ServerStatsDto` – `running`, `port`, `startedAt`, `clientCount`, `activeSessions`, `threadPoolSize`, `totalRequests`, `errors`, `conflicts`, `successRate`, `currentRate`, `averageRate`, `peakPerSecond`, `history` (60 số request/giây), `clients:[{id,address,username,connectedAt,requestCount}]`, `recentLog` (50 dòng).

## 5. Ví dụ phiên làm việc hoàn chỉnh

```text
C → {"requestId":"1","command":"PING"}
S ← {"requestId":"1","status":"OK","message":"pong","data":{"version":"1.0.0","serverTime":"2026-12-15T20:15:29"}}

C → {"requestId":"2","command":"LOGIN","data":{"username":"nguyenminhanh","password":"123456","role":"MEMBER"}}
S ← {"requestId":"2","status":"OK","message":"Đăng nhập thành công","data":{"token":"Tk…","user":{…},"rules":{…}}}

C → {"requestId":"3","command":"SEARCH_BOOK","token":"Tk…","data":{"keyword":"clean code"}}
S ← {"requestId":"3","status":"OK","message":"OK","data":{"items":[{"id":12,"title":"Clean Code","availableCopies":2,…}],"total":1,…}}

C → {"requestId":"4","command":"BORROW","token":"Tk…","data":{"copyId":38}}
S ← {"requestId":"4","status":"ERROR","code":"CONFLICT","message":"Bản sao vừa được người khác mượn."}

C → {"requestId":"5","command":"BORROW","token":"Tk…","data":{"bookId":12}}
S ← {"requestId":"5","status":"OK","message":"Mượn sách thành công. Hạn trả: 29/12/2026.","data":{"id":17,"copyCode":"TV-000039",…}}

C → {"requestId":"6","command":"LIST_OVERDUE","token":"Tk…"}
S ← {"requestId":"6","status":"ERROR","code":"FORBIDDEN","message":"Bạn không có quyền thực hiện chức năng này."}
```

Có thể tự thử bằng bất kỳ công cụ TCP nào (ví dụ `ncat 127.0.0.1 8080`), gõ từng dòng JSON và nhấn Enter.
