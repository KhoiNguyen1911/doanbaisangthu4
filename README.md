# Remote School Library Management

Đồ án môn **Mạng máy tính** – hệ thống **client–server** quản lý mượn/trả sách thư viện trường học.
Client JavaFX giao tiếp với server qua **TCP socket**, mỗi message là **một dòng JSON**; server xử lý nhiều
client đồng thời bằng **thread pool** và đảm bảo **không có 2 người mượn trùng một bản sao**.

![Màn Tổng quan của Thủ thư](docs/screenshots/p6-1-dashboard.png)

---

## Mục lục
1. [Chức năng](#1-chức-năng)
2. [Công nghệ](#2-công-nghệ)
3. [Chạy đồ án trên VS Code](#3-chạy-đồ-án-trên-vs-code)
4. [Tài khoản mẫu](#4-tài-khoản-mẫu)
5. [Kịch bản demo khi báo cáo](#5-kịch-bản-demo-khi-báo-cáo)
6. [Chạy bằng dòng lệnh (không dùng VS Code)](#6-chạy-bằng-dòng-lệnh-không-dùng-vs-code)
7. [Chạy trên nhiều máy trong mạng LAN](#7-chạy-trên-nhiều-máy-trong-mạng-lan)
8. [Cấu hình](#8-cấu-hình)
9. [Kiến trúc](#9-kiến-trúc)
10. [Xử lý đồng thời](#10-xử-lý-đồng-thời)
11. [Giao thức](#11-giao-thức)
12. [Cấu trúc thư mục](#12-cấu-trúc-thư-mục)
13. [Kiểm thử](#13-kiểm-thử)
14. [Xử lý sự cố](#14-xử-lý-sự-cố)

---

## 1. Chức năng

**Thành viên (học sinh / giáo viên)**
- Đăng nhập (có chọn vai trò, ghi nhớ đăng nhập, kiểm tra server "Khả dụng").
- **Đăng ký thành viên** (học sinh / giáo viên) ngay trên màn đăng nhập – gợi ý tên đăng nhập không dấu, kiểm tra dữ liệu trên form; không thể tự đăng ký quyền Thủ thư.
- Trang chủ: số sách đang mượn, sắp đến hạn, đặt trước, tiền phạt, thông báo.
- Tìm kiếm sách theo tên / tác giả / ISBN / thể loại / năm, **không phân biệt dấu** ("nha gia kim" → "Nhà giả kim"), lọc "chỉ hiện sách còn", sắp xếp, phân trang.
- Chi tiết sách: danh sách bản sao và trạng thái (Có sẵn / Đang mượn / Đã đặt / Hỏng), mượn, đặt trước.
- Sách đang mượn: gia hạn (tối đa 2 lần), trả sách, phạt tạm tính khi quá hạn.
- Đặt trước: hàng chờ **FIFO**, tự chuyển "Sẵn sàng nhận" khi có người trả, nhận sách / hủy.
- Lịch sử mượn trả & tiền phạt; hồ sơ cá nhân, đổi mật khẩu.

**Thủ thư (quản trị)**
- Tổng quan: số liệu thư viện, biểu đồ lượt mượn 7 ngày, sách mượn nhiều nhất.
- Quản lý tài khoản: thêm / sửa / khóa / mở khóa / xóa, tìm kiếm, lọc, phân trang.
- Quản lý sách & bản sao: thêm / sửa / xóa đầu sách và bản sao, đánh dấu bản sao hỏng.
- Quầy Mượn / Trả: nhập mã thành viên + mã bản sao → xem trước → xác nhận; thu tiền phạt tại quầy.
- Quá hạn & đặt trước: danh sách quá hạn (xuất CSV), điều phối hàng chờ.
- Giám sát Server (xem từ xa).

**Server**
- Cửa sổ **Giám sát Server**: Start/Stop, số client, danh sách client (IP, user), log request realtime, request/giây, tỷ lệ thành công.
- Tính quá hạn & tiền phạt theo số ngày trễ (cấu hình được), job nền hết hạn giữ sách.

## 2. Công nghệ

| Thành phần | Công nghệ |
|---|---|
| Ngôn ngữ | Java 17 (chạy tốt trên JDK 17 – 22) |
| Build | Maven, multi-module (`common`, `server`, `client`) |
| Giao diện | JavaFX 21 – FXML + CSS (dựng lại từ thiết kế Figma) |
| Mạng | `java.net.Socket` / `ServerSocket` (TCP), `ExecutorService` (thread pool) |
| Dữ liệu | JDBC + **Microsoft SQL Server 2022** (driver `mssql-jdbc`), instance `SQLSERVER2022`, CSDL `LibraryDB` |
| JSON | Gson |
| Bảo mật | Mật khẩu băm **BCrypt** (jBCrypt), token phiên ngẫu nhiên (`SecureRandom`), `PreparedStatement` chống SQL injection |
| Test | JUnit 5 – 61 test (chạy trên CSDL `LibraryDB_Test`), gồm test 50 client đồng thời |

## 3. Chạy đồ án trên VS Code

### 3.1 Cài đặt (một lần cho mỗi máy)
| Cần có | Ghi chú |
|---|---|
| **JDK 17 trở lên** | Ví dụ [Eclipse Temurin 21](https://adoptium.net) – khi cài nhớ tick *Set JAVA_HOME* / *Add to PATH*. Kiểm tra: `java -version` |
| **SQL Server** (Express miễn phí) | [SQL Server 2022 Express](https://www.microsoft.com/sql-server/sql-server-downloads) → chọn kiểu **Basic**. Máy đã có SQL Server thì dùng luôn |
| **VS Code** + **Extension Pack for Java** | VS Code tự gợi ý cài extension khi mở thư mục đồ án |
| **Git** | Để clone repo |
| ~~Maven~~ | **Không cần cài** – repo có sẵn Maven Wrapper (`mvnw.cmd`), lần đầu tự tải Maven về |

### 3.2 Lấy bài về và chạy (dành cho người clone về)
1. **Clone vào thư mục KHÔNG dấu, không khoảng trắng** (tránh lỗi bảng mã của Windows):
   ```powershell
   cd C:\
   git clone https://github.com/KhoiNguyen1911/doanbaisangthu4.git
   cd doanbaisangthu4
   ```
2. **Cài CSDL** – mở **PowerShell bằng "Run as administrator"**, `cd` vào thư mục đồ án rồi chạy:
   ```powershell
   powershell -ExecutionPolicy Bypass -File database\setup.ps1
   ```
   Script tự tìm instance SQL Server (có nhiều thì hỏi chọn), bật TCP/IP + đăng nhập Mixed, tạo CSDL `LibraryDB`,
   `LibraryDB_Test`, tài khoản `library_app` với **mật khẩu ngẫu nhiên** và ghi file **`server.local.properties`**
   (cấu hình riêng của máy, không đưa lên git). Thấy dòng **HOÀN TẤT!** là xong.
   *(Trong VS Code cũng có task "Cài đặt CSDL SQL Server (lần đầu)" – Windows sẽ hỏi UAC.)*
3. **Mở VS Code:** *File → Open Folder…* → chọn `C:\doanbaisangthu4`. Chờ thanh trạng thái báo Java đã nạp xong project (lần đầu 1–3 phút, cần mạng để tải thư viện).
4. **Build lần đầu:** `Ctrl+Shift+B` (task *Build (bỏ qua test)*).
5. **Chạy:** tab **Run and Debug** (`Ctrl+Shift+D`) → chọn **"Server + Client"** → **F5**.
   - Cửa sổ **Giám sát Server** mở ra, tự khởi động ở cổng 8080 và **tự tạo bảng + dữ liệu mẫu** ở lần chạy đầu.
   - Cửa sổ **client** mở ra → đăng nhập bằng [tài khoản mẫu](#4-tài-khoản-mẫu) (mật khẩu `123456`) hoặc bấm **Đăng ký thành viên**.
6. Muốn thêm client thứ hai: chọn **"Client (JavaFX)"** và nhấn F5 lần nữa.

> Nếu server báo **"Chưa cấu hình CSDL cho máy này"** → chưa chạy bước 2.
> Nếu báo **"Không kết nối được SQL Server"** → SQL Server chưa chạy, hoặc chạy lại bước 2 (quyền Administrator).

| Cấu hình Run and Debug | Tác dụng |
|---|---|
| **Server + Client** | Chạy cửa sổ Giám sát Server + 1 client |
| Server (cửa sổ Giám sát) | Chỉ chạy server có giao diện |
| Server (console) | Server không giao diện; gõ `status` / `stop` / `start` |
| Client (JavaFX) | Chỉ chạy client |
| **Mô phỏng 50 client cùng mượn 1 bản sao** | Demo xử lý đồng thời (cần server đang chạy) |

| Task (`Ctrl+Shift+P` → *Tasks: Run Task*) | Tác dụng |
|---|---|
| Build (bỏ qua test) | Biên dịch nhanh bằng `mvnw.cmd` |
| Chạy toàn bộ test (cần SQL Server đã setup) | Chạy 61 test JUnit (trên CSDL `LibraryDB_Test`, không đụng dữ liệu thật) |
| Chạy server / Chạy client (Maven) | Chạy không qua debugger |
| Cài đặt CSDL SQL Server (lần đầu) | Chạy `database\setup.ps1` bằng quyền Administrator |
| Xóa database | Xóa các bảng của `LibraryDB` (dừng server trước) → lần chạy sau server tạo lại + nạp dữ liệu mẫu |

## 4. Tài khoản mẫu

Mật khẩu của **mọi** tài khoản mẫu: **`123456`**

| Tên đăng nhập | Vai trò khi đăng nhập | Ghi chú dữ liệu mẫu |
|---|---|---|
| `thuthu.lan` | **Thủ thư (Admin)** | Thủ thư Nguyễn Thị Lan |
| `admin` | Thủ thư (Admin) | Quản trị hệ thống |
| `nguyenminhanh` | Thành viên | Học sinh 12A1 – đang mượn 3 cuốn (1 quá hạn), 1 sách **sẵn sàng nhận**, đứng thứ 2 hàng chờ "Đắc nhân tâm", nợ phạt 20.000đ |
| `lehoangnam` | Thành viên | Giáo viên Toán |
| `phamgiahan` | Thành viên | Học sinh 11B2 – quá hạn 8 ngày |
| `tranquocbao` | Thành viên | **Đã bị khóa** (thử đăng nhập để thấy thông báo) |
| `dogiahuy`, `lethutrang`, `hoangminhduc`, `lehaiyen`, `nguyenthanhha` | Thành viên | Có sách đang mượn / quá hạn / đặt trước |

Ngày mượn/hạn trả trong dữ liệu mẫu **tính theo ngày chạy** nên lúc demo luôn có sách quá hạn, sắp đến hạn.

## 5. Kịch bản demo khi báo cáo

1. **F5 "Server + Client"** → giới thiệu cửa sổ Giám sát (cổng, Start/Stop, client, log).
2. Màn đăng nhập → **Đăng ký thành viên** → tạo tài khoản mới (ví dụ học sinh 11A3) → quay lại đăng nhập với tên đã điền sẵn.
   Sau đó đăng nhập `nguyenminhanh` → Trang chủ → Tìm "nha gia kim" (không dấu) → Chi tiết sách → **Mượn**.
   Quan sát log `BORROW OK` trên cửa sổ Giám sát.
3. "Sách đang mượn" → **Gia hạn**; "Trả ngay" cuốn quá hạn → thấy tiền phạt 15.000đ.
4. Đăng xuất → đăng nhập `thuthu.lan` (vai trò Thủ thư) → Tổng quan → **Quầy Mượn/Trả**:
   - Nhận trả `TV-000020` → xem trước: trễ 2 ngày, phạt 10.000đ, "sách sẽ được giữ cho Lê Hải Yến" → xác nhận.
   - "Quá hạn & đặt trước" → hàng chờ "Đắc nhân tâm": Lê Hải Yến chuyển **Sẵn sàng nhận** (FIFO).
5. **Xử lý đồng thời:** chạy cấu hình **"Mô phỏng 50 client cùng mượn 1 bản sao"** → terminal in:
   ```
   49 × CONFLICT: Bản sao vừa được người khác mượn.
    1 × OK
   => ĐÚNG: chỉ 1 client mượn được, các client còn lại bị từ chối.
   ```
   Trên cửa sổ Giám sát: số client vọt lên 51, request/giây tăng đột biến, log hiện 49 dòng xung đột (màu vàng).
6. Bấm **Dừng** trên cửa sổ Giám sát → client hiện banner "Mất kết nối"; bấm **Khởi động** → client tự kết nối lại,
   thao tác tiếp sẽ hiện hộp thoại "Phiên đăng nhập đã hết hạn" (vì dừng server xóa mọi phiên).

## 6. Chạy bằng dòng lệnh (không dùng VS Code)

Mở PowerShell tại thư mục đồ án (cần JDK 17+, đã chạy `database\setup.ps1`). `mvnw.cmd` là Maven Wrapper có sẵn trong repo:

```powershell
.\mvnw.cmd install -DskipTests      # build
.\mvnw.cmd install                  # build + chạy 61 test (cần SQL Server)
.\mvnw.cmd -q -pl server exec:java  # cửa sổ Giám sát Server
.\mvnw.cmd -q -pl client exec:java  # client (mở thêm cửa sổ PowerShell khác)
.\mvnw.cmd -q -pl server exec:java "-Dexec.args=--console"                                  # server không giao diện
.\mvnw.cmd -q -pl server exec:java "-Dexec.mainClass=edu.library.server.tools.LoadSimulator" "-Dexec.args=127.0.0.1 8080 50 TV-000038"
```

> Dùng `exec:java` thay cho `javafx:run`: nếu thư mục đồ án có dấu tiếng Việt, `javafx:run` truyền classpath qua dòng lệnh
> nên bị lỗi bảng mã Cp1252 của Windows (xem [mục 14](#14-xử-lý-sự-cố)).

## 7. Chạy trên nhiều máy trong mạng LAN

1. Máy chủ: chạy server, xem IP bằng `ipconfig` (ví dụ `192.168.1.10`).
2. Cho phép cổng 8080 qua **Windows Defender Firewall** (lần đầu chạy Windows sẽ hỏi → chọn *Private networks*).
3. Máy khách: chạy client, ở màn đăng nhập ô **Server** nhập `192.168.1.10:8080` (badge chuyển "Khả dụng").

## 8. Cấu hình

Thứ tự đọc cấu hình (sau ghi đè trước):
1. [server/src/main/resources/server.properties](server/src/main/resources/server.properties) – mặc định, **có trên git, không chứa mật khẩu**.
2. **`server.local.properties`** ở thư mục gốc đồ án – instance SQL Server + mật khẩu **riêng của từng máy**, do `database\setup.ps1` tạo, **không đưa lên git**.
3. Tham số JVM `-Dkhóa=giá_trị` (ví dụ `-Dserver.port=9090`).

| Khóa | Mặc định | Ý nghĩa |
|---|---|---|
| `server.port` | 8080 | Cổng TCP |
| `server.threadPoolSize` | 64 | Số thread phục vụ client (= số kết nối đồng thời tối đa) |
| `db.url` | `jdbc:sqlserver://localhost;instanceName=<instance>;databaseName=LibraryDB;encrypt=false` | Chuỗi kết nối SQL Server (JDBC tìm cổng qua SQL Server Browser) – setup.ps1 ghi theo instance của máy |
| `db.user` / `db.password` | `library_app` / (ngẫu nhiên mỗi máy) | Tài khoản SQL của ứng dụng, do `database\setup.ps1` tạo |
| `db.testUrl` | `…databaseName=LibraryDB_Test…` | CSDL riêng cho kiểm thử – bị xóa và tạo lại trước mỗi test |
| `db.seedIfEmpty` | true | Nạp dữ liệu mẫu khi CSDL trống |
| `rules.loanDays` | 14 | Số ngày mượn |
| `rules.maxActiveLoans` | 5 | Số sách được mượn cùng lúc |
| `rules.maxRenewals` | 2 | Số lần gia hạn tối đa |
| `rules.renewDays` | 14 | Số ngày cộng thêm mỗi lần gia hạn |
| `rules.finePerDay` | 5000 | Tiền phạt mỗi ngày trễ (VNĐ) |
| `rules.reservationHoldDays` | 3 | Số ngày giữ sách cho người đặt trước |

## 9. Kiến trúc

### Tổng quan

```
┌──────────────────────── CLIENT (JavaFX) ────────────────────────┐          ┌──────────────────────────── SERVER ─────────────────────────────┐
│                                                                 │          │                                                                  │
│  FXML + CSS  ──►  Controller (UI)                               │          │  ServerSocket.accept()  (thread "acceptor")                      │
│                     │  chỉ gọi ClientService,                   │          │        │ mỗi kết nối mới                                         │
│                     │  chạy trên Task (thread nền),             │          │        ▼                                                         │
│                     │  cập nhật UI qua Platform.runLater        │   TCP    │  ExecutorService (thread pool 64)                                │
│                     ▼                                           │◄────────►│        │ 1 thread / 1 ClientHandler                              │
│  ClientService  ── 1 socket dùng chung, requestId,              │ 1 dòng   │        ▼                                                         │
│                    thread "reader", heartbeat PING,             │  JSON    │  ClientHandler: đọc dòng → JsonUtil → RequestDispatcher           │
│                    tự kết nối lại, báo hết phiên                │          │        │  kiểm tra token + quyền (Command.requiresAuth/librarian) │
│                                                                 │          │        ▼                                                         │
└─────────────────────────────────────────────────────────────────┘          │  *Commands  ──►  Service (nghiệp vụ, LockRegistry, transaction)  │
                                                                             │                       │                                          │
            common: model, DTO, Request/Response, Command, JsonUtil          │                       ▼                                          │
            (dùng chung cho cả 2 phía)                                       │                     DAO (JDBC, PreparedStatement) ──► SQL Server │
                                                                             │                                                                  │
                                                                             │  ServerListener ──► Cửa sổ Giám sát (JavaFX), RequestLog, Metrics │
                                                                             └──────────────────────────────────────────────────────────────────┘
```

```mermaid
flowchart LR
    subgraph Client["Client (JavaFX)"]
        UI["FXML + CSS"] --> C["Controller"]
        C -- "Task / Platform.runLater" --> CS["ClientService<br/>1 socket, requestId,<br/>heartbeat, reconnect"]
    end
    CS <-- "TCP · 1 dòng JSON / message" --> A
    subgraph Server
        A["ServerSocket<br/>(acceptor)"] --> P["Thread pool<br/>ClientHandler"]
        P --> D["RequestDispatcher<br/>xác thực + phân quyền"]
        D --> S["Service<br/>LockRegistry + transaction"]
        S --> DAO["DAO (JDBC)"] --> DB[("SQL Server<br/>LibraryDB")]
        P -. "ServerListener" .-> M["Cửa sổ Giám sát"]
    end
```

### Các lớp chính

| Module | Lớp | Vai trò |
|---|---|---|
| common | `Request`, `Response`, `Command`, `ErrorCode`, `JsonUtil`, `LineReader` | Giao thức một-dòng-JSON, giới hạn độ dài dòng |
| common | `User`, `Book`, `BookCopy`, `Loan`, `Reservation`, `Fine`, các `dto.*` | Dữ liệu trao đổi |
| common | `LibraryRules` | Quy định thư viện + tính tiền phạt |
| server | `LibraryServer` | `ServerSocket`, thread pool, start/stop, từ chối khi quá tải |
| server | `ClientHandler` | Đọc/ghi một kết nối trên một thread của pool |
| server | `RequestDispatcher` | Định tuyến lệnh, kiểm tra phiên & quyền tập trung, đổi ngoại lệ → mã lỗi |
| server | `SessionManager` | Token phiên (32 byte ngẫu nhiên), hết hạn khi không hoạt động 60 phút |
| server | `AuthService`, `BookService`, `LoanService`, `ReservationService`, `UserAdminService`, `CatalogService`, `ReportService` | Nghiệp vụ |
| server | `LockRegistry` | Khóa `ReentrantLock` theo từng bản sao / đầu sách |
| server | `*Dao`, `Database` | JDBC + T-SQL, transaction; cột `*_norm` / `search_norm` lưu chuỗi đã bỏ dấu để tìm kiếm không dấu (collation tiếng Việt của SQL Server không coi "đ" là "d") |
| server | `MonitorApp`, `MonitorController` | Cửa sổ Giám sát Server |
| server | `LoadSimulator` | Công cụ demo N client đồng thời |
| client | `ClientService` | Lớp **duy nhất** làm việc với socket |
| client | `ShellController` + controller từng màn | Giao diện (không chứa code socket/SQL) |

## 10. Xử lý đồng thời

**Bài toán:** 2 (hoặc 50) client cùng bấm "Mượn" một bản sao tại cùng thời điểm.

Mỗi thao tác trên một bản sao ([LoanService.java](server/src/main/java/edu/library/server/service/LoanService.java)):

1. **Khóa phạm vi nhỏ nhất:** lấy `ReentrantLock` *của riêng bản sao đó* ([LockRegistry.java](server/src/main/java/edu/library/server/concurrency/LockRegistry.java)).
   Hai người mượn hai bản sao khác nhau vẫn chạy song song.
2. **Transaction + đọc lại:** mở transaction, **đọc lại trạng thái bản sao trong CSDL** (không tin dữ liệu client gửi).
3. **Ghi có điều kiện:** `UPDATE book_copies SET status='BORROWED' WHERE id=? AND status=<trạng thái vừa đọc>` –
   nếu 0 dòng bị cập nhật → xung đột.
4. **COMMIT rồi mới nhả khóa** → thread kế tiếp chắc chắn thấy dữ liệu mới.
5. **Chốt chặn cuối ở CSDL:** unique index `ux_loans_active_copy` – mỗi bản sao chỉ có tối đa 1 phiếu mượn đang mở.

Client đến sau nhận `{"status":"ERROR","code":"CONFLICT","message":"Bản sao vừa được người khác mượn."}`.
Chống deadlock: khi cần nhiều khóa luôn lấy theo thứ tự **bản sao → đầu sách**; khóa có timeout 10 giây.

Kiểm chứng: [ConcurrentBorrowTest.java](server/src/test/java/edu/library/server/core/ConcurrentBorrowTest.java) –
50 client TCP thật, 50 tài khoản, cùng xuất phát (`CyclicBarrier`), lặp 5 vòng: mỗi vòng **đúng 1 thành công, 49 CONFLICT**.

## 11. Giao thức

- TCP, mã hóa **UTF-8**, **mỗi message là một dòng JSON** kết thúc bằng `\n` (tối đa 1.000.000 ký tự).
- Request: `{"requestId":"7","command":"BORROW","token":"…","data":{"copyId":38}}`
- Response: `{"requestId":"7","status":"OK|ERROR","code":"CONFLICT","message":"…","data":{…}}`
- `requestId` do client sinh để ghép đúng response (client gửi nhiều request trên cùng một kết nối).

| Nhóm | Lệnh |
|---|---|
| Không cần đăng nhập | `PING`, `LOGIN`, `REGISTER` |
| Thành viên & Thủ thư | `LOGOUT`, `SEARCH_BOOK`, `GET_BOOK_DETAIL`, `BORROW`, `RETURN`, `RENEW`, `RESERVE`, `CANCEL_RESERVATION`, `MY_LOANS`, `MY_RESERVATIONS`, `HISTORY`, `CHANGE_PASSWORD`, `UPDATE_PROFILE` |
| Chỉ Thủ thư | `CRUD_USER`, `CRUD_BOOK`, `CRUD_COPY`, `LIST_OVERDUE`, `LIST_RESERVATIONS`, `PREVIEW_TRANSACTION`, `DASHBOARD`, `SERVER_STATS` |

Mã lỗi: `BAD_REQUEST`, `UNAUTHORIZED`, `FORBIDDEN`, `NOT_FOUND`, `CONFLICT`, `RULE_VIOLATION`, `INTERNAL`.

👉 **Mô tả chi tiết từng lệnh (dữ liệu gửi, dữ liệu nhận, lỗi, ví dụ): [docs/giao-thuc.md](docs/giao-thuc.md)**

## 12. Cấu trúc thư mục

```
├── pom.xml                         parent POM (Java 17, version thư viện)
├── common/                         dùng chung
│   └── src/main/java/edu/library/common/
│       ├── model/                  User, Book, BookCopy, Loan, Reservation, Fine + enum trạng thái
│       ├── dto/                    LoginResult, BookSearchCriteria/Result, HistoryResult, DashboardStats, ...
│       ├── protocol/               Command, Request, Response, ErrorCode, JsonUtil, LineReader
│       ├── util/TextUtil           chuẩn hóa tiếng Việt (bỏ dấu)
│       ├── AppConstants, LibraryRules
├── server/
│   ├── src/main/java/edu/library/server/
│   │   ├── ServerMain, ServerBootstrap, TestSupport (cấu hình CSDL kiểm thử)
│   │   ├── core/                   LibraryServer, ClientHandler, SessionManager, ClientInfo
│   │   ├── dispatch/               RequestDispatcher + *Commands (ánh xạ lệnh → service)
│   │   ├── service/                Auth, Book, Loan, Reservation, UserAdmin, Catalog, Report
│   │   ├── dao/                    UserDao, BookDao, CopyDao, LoanDao, ReservationDao, FineDao, StatsDao
│   │   ├── db/                     Database, SqlScriptRunner
│   │   ├── concurrency/            LockRegistry
│   │   ├── logging/                RequestLog, ServerMetrics
│   │   ├── ui/                     MonitorApp, MonitorController (cửa sổ Giám sát)
│   │   └── tools/                  LoadSimulator
│   └── src/main/resources/         server.properties, db/schema.sql, db/seed.sql, ui/monitor.fxml|css
├── client/
│   ├── src/main/java/edu/library/client/
│   │   ├── ClientMain, LibraryApp
│   │   ├── network/                ClientService, ApiException, ConnectionException
│   │   └── ui/                     Navigator, Async, Formats, component/, controller/, controller/admin/
│   └── src/main/resources/edu/library/client/   fxml/ (17 file FXML), css/theme.css, fonts/
├── database/                       setup.ps1 (cài CSDL tự động), setup-sqlserver.sql, enable-tcp-sqlserver.ps1, reset-database.sql
├── docs/                           giao-thuc.md, screenshots/
├── mvnw, mvnw.cmd, .mvn/           Maven Wrapper (không cần cài Maven)
├── server.local.properties         (mỗi máy tự sinh bằng setup.ps1, KHÔNG có trên git)
└── .vscode/                        settings, launch (Run and Debug), tasks
```

Quy tắc đã tuân thủ: controller **không** chứa code socket hay SQL; mọi thao tác mạng chạy trên `javafx.concurrent.Task`
và cập nhật giao diện trên JavaFX thread; có trạng thái loading, thông báo lỗi, banner mất kết nối.

## 13. Kiểm thử

Chạy: task **"Chạy toàn bộ test"** hoặc `.\mvnw.cmd install` – **61 test, tất cả đạt** (chạy trên CSDL `LibraryDB_Test` của SQL Server).

| Lớp test | Nội dung |
|---|---|
| `ProtocolTest` (8) | JSON một dòng, ngày tháng, lỗi định dạng, tính phạt, cấu hình |
| `SchemaSeedTest` (10) | Schema + dữ liệu mẫu trên SQL Server nhất quán, tiếng Việt + cột bỏ dấu, BCrypt, filtered unique index chặn mượn trùng (lỗi 2601) |
| `ServerIntegrationTest` (14) | Qua socket thật: đăng ký (không thể tự lên Thủ thư), đăng nhập, phân quyền, tìm kiếm không dấu, SQL injection, 50 client, pool đầy, stop/start |
| `LoanFlowTest` (12) | Mượn / trả / phạt / gia hạn / đặt trước FIFO / hết hạn giữ sách; 40 thread cùng mượn 1 bản |
| `AdminFlowTest` (8) | CRUD tài khoản, sách, bản sao; báo cáo; xem trước giao dịch |
| `ConcurrentBorrowTest` (2) | **50 client TCP cùng mượn 1 bản sao × 5 vòng**; 50 client mượn theo đầu sách còn 3 bản |
| `ClientServiceTest` (7) | Client thật ↔ server thật: ghép requestId với 100 request song song, mất kết nối & tự kết nối lại, hết phiên |

## 14. Xử lý sự cố

| Hiện tượng | Nguyên nhân / cách xử lý |
|---|---|
| `Could not find or load main class ...` | Đường dẫn thư mục có dấu tiếng Việt + Windows dùng bảng mã Cp1252. Cấu hình VS Code đã đặt `"shortenCommandLine": "jarmanifest"`; khi chạy bằng Maven hãy dùng `exec:java` (không dùng `javafx:run`). Cách triệt để: đổi tên thư mục sang không dấu, ví dụ `C:\do-an-mang-may-tinh`. |
| Badge "Không kết nối" ở màn đăng nhập | Server chưa chạy, sai IP/cổng, hoặc tường lửa chặn cổng 8080. |
| "Không mở được cổng 8080" | Cổng đang bị chương trình khác dùng → đổi cổng trên cửa sổ Giám sát hoặc `-Dserver.port=9090`. |
| "Chưa cấu hình CSDL cho máy này (db.password trống)" | Chưa chạy `database\setup.ps1` → chạy bằng PowerShell **Run as administrator** (mục 3.2 bước 2). |
| Muốn dữ liệu mẫu như ban đầu | Dừng server → task **"Xóa database"** (hoặc `powershell -ExecutionPolicy Bypass -File database\setup.ps1 -ResetData`) → chạy lại. |
| `The TCP/IP connection to the host localhost … has failed` | SQL Server chưa chạy, hoặc instance chưa bật TCP/IP / SQL Server Browser → chạy lại `database\setup.ps1` bằng **Run as administrator**. |
| `Login failed for user 'library_app'` | Chạy lại `database\setup.ps1` (tạo lại mật khẩu và ghi lại `server.local.properties`). |
| setup.ps1 báo "cần quyền sysadmin" | Tài khoản Windows đang dùng không phải người cài SQL Server → đăng nhập Windows bằng tài khoản đã cài, hoặc nhờ người đó cấp quyền. |
| Không chạy được script (`running scripts is disabled`) | Dùng đúng lệnh có `-ExecutionPolicy Bypass` như hướng dẫn. |
| Muốn xem dữ liệu | SQL Server Management Studio (SSMS) hoặc extension **SQL Server (mssql)** của VS Code: kết nối `localhost\<instance>` (máy tác giả: `localhost\SQLSERVER2022`), Windows Authentication → CSDL `LibraryDB`. |
| Chữ tiếng Việt lỗi dấu trong terminal | Terminal VS Code đã cấu hình UTF-8; với PowerShell ngoài VS Code chạy `chcp 65001` trước. |
| Cảnh báo `Unsupported JavaFX configuration` | Do JavaFX nằm trên classpath (không dùng module). Không ảnh hưởng chức năng. |
| Font khác Figma | Giao diện dùng **Inter** nếu có file `Inter-Regular/SemiBold/Bold.ttf` trong `client/src/main/resources/edu/library/client/fonts/`, nếu không dùng Segoe UI. |
