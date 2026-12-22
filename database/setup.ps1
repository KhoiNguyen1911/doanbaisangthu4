<#
=====================================================================
 Cài đặt CSDL SQL Server cho đồ án Remote School Library – chạy MỘT LẦN trên mỗi máy.

 Cách chạy: chuột phải PowerShell → "Run as administrator", rồi:
     cd <thư mục đồ án>
     powershell -ExecutionPolicy Bypass -File database\setup.ps1
 (hoặc trong VS Code: Tasks: Run Task → "Cài đặt CSDL SQL Server (lần đầu)")

 Script sẽ:
   1. Tìm các instance SQL Server trên máy (hỏi chọn nếu có nhiều).
   2. Bật TCP/IP + chế độ đăng nhập Mixed (SQL Server Authentication) cho instance đó,
      khởi động lại service, bật SQL Server Browser.            ← cần quyền Administrator
   3. Tạo CSDL LibraryDB, LibraryDB_Test (collation Vietnamese_CI_AS) và tài khoản
      library_app với mật khẩu NGẪU NHIÊN, chỉ có quyền trên 2 CSDL này.
   4. Ghi file server.local.properties ở thư mục gốc đồ án (không đưa lên git).
 Bảng + dữ liệu mẫu do server Java tự tạo ở lần chạy đầu.

 Tham số:
   -Instance <tên>   Chọn instance (vd SQLEXPRESS, MSSQLSERVER). Bỏ trống = tự tìm / hỏi.
   -ResetData        Chỉ xóa các bảng của LibraryDB để lần chạy sau nạp lại dữ liệu mẫu (không cần Admin).
=====================================================================
#>
param(
    [string]$Instance = '',
    [switch]$ResetData
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$localFile = Join-Path $root 'server.local.properties'
$sqlKey = 'HKLM:\SOFTWARE\Microsoft\Microsoft SQL Server'

function Info($m) { Write-Host "  $m" }
function Ok($m) { Write-Host "  [OK] $m" -ForegroundColor Green }
function Warn($m) { Write-Host "  [!] $m" -ForegroundColor Yellow }
function Fail($m) { Write-Host "`n  [LỖI] $m`n" -ForegroundColor Red; exit 1 }

function Test-Admin {
    ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole(
        [Security.Principal.WindowsBuiltInRole]::Administrator)
}

# Chuỗi server cho SqlClient (shared memory, đăng nhập Windows)
function Get-ServerName($inst) { if ($inst -eq 'MSSQLSERVER') { '.' } else { ".\$inst" } }

function Invoke-Sql($server, $database, $sql) {
    $cs = "Server=$server;Database=$database;Integrated Security=True;Connect Timeout=15"
    $conn = New-Object System.Data.SqlClient.SqlConnection $cs
    $conn.Open()
    try {
        foreach ($batch in ($sql -split '(?im)^\s*GO\s*$')) {
            if ($batch.Trim()) {
                $cmd = $conn.CreateCommand(); $cmd.CommandText = $batch; $cmd.CommandTimeout = 120
                [void]$cmd.ExecuteNonQuery()
            }
        }
    } finally { $conn.Close() }
}

function Read-LocalInstance {
    if (Test-Path $localFile) {
        $m = Select-String -Path $localFile -Pattern 'instanceName=([^;]+)' | Select-Object -First 1
        if ($m) { return $m.Matches[0].Groups[1].Value }
        if (Select-String -Path $localFile -Pattern 'db\.url=jdbc:sqlserver://localhost:\d+' -Quiet) { return 'MSSQLSERVER' }
    }
    return ''
}

Write-Host "`n=== Cài đặt CSDL SQL Server cho Remote School Library ===`n"

# ---------------------------------------------------------------- 1. Chọn instance
$names = Get-ItemProperty "$sqlKey\Instance Names\SQL" -ErrorAction SilentlyContinue
if (-not $names) {
    Fail "Máy chưa cài SQL Server. Tải SQL Server 2022 Express (miễn phí) tại https://www.microsoft.com/sql-server/sql-server-downloads , cài kiểu Basic, rồi chạy lại script."
}
$all = @($names.PSObject.Properties | Where-Object { $_.Name -notlike 'PS*' } | ForEach-Object { $_.Name })

if (-not $Instance) { $Instance = Read-LocalInstance }
if ($Instance -and ($all -notcontains $Instance)) { Fail "Không có instance '$Instance'. Các instance trên máy: $($all -join ', ')" }
if (-not $Instance) {
    if ($all.Count -eq 1) {
        $Instance = $all[0]
    } else {
        Info "Máy có nhiều instance SQL Server:"
        for ($i = 0; $i -lt $all.Count; $i++) {
            $svc = if ($all[$i] -eq 'MSSQLSERVER') { 'MSSQLSERVER' } else { 'MSSQL$' + $all[$i] }
            $st = (Get-Service $svc -ErrorAction SilentlyContinue).Status
            Info ("  [{0}] {1}  ({2})" -f ($i + 1), $all[$i], $st)
        }
        $def = if ($all -contains 'SQLEXPRESS') { [array]::IndexOf($all, 'SQLEXPRESS') + 1 } else { 1 }
        $ans = Read-Host "  Chọn số (Enter = $def)"
        if (-not $ans) { $ans = $def }
        $Instance = $all[[int]$ans - 1]
    }
}
$server = Get-ServerName $Instance
$service = if ($Instance -eq 'MSSQLSERVER') { 'MSSQLSERVER' } else { 'MSSQL$' + $Instance }
Ok "Instance: $Instance (service $service)"

# ---------------------------------------------------------------- Chế độ -ResetData
if ($ResetData) {
    Invoke-Sql $server 'LibraryDB' "DROP TABLE IF EXISTS dbo.fines, dbo.reservations, dbo.loans, dbo.book_copies, dbo.books, dbo.users;"
    Ok "Đã xóa các bảng của LibraryDB. Khởi động lại server để nạp dữ liệu mẫu."
    exit 0
}

# ---------------------------------------------------------------- 2. TCP/IP + Mixed mode
$id = $names.$Instance
$base = "$sqlKey\$id\MSSQLServer"
$tcpKey = "$base\SuperSocketNetLib\Tcp"
$needTcp = (Get-ItemProperty $tcpKey).Enabled -ne 1
$needMixed = (Get-ItemProperty $base).LoginMode -ne 2
$svcObj = Get-Service $service
$needStart = $svcObj.Status -ne 'Running'
$browser = Get-Service SQLBrowser -ErrorAction SilentlyContinue
$needBrowser = ($Instance -ne 'MSSQLSERVER') -and (-not $browser -or $browser.Status -ne 'Running')

if ($needTcp -or $needMixed -or $needStart -or $needBrowser) {
    if (-not (Test-Admin)) {
        Fail "Cần quyền Administrator để cấu hình SQL Server. Mở PowerShell bằng 'Run as administrator' rồi chạy lại script."
    }
    if ($needTcp) { Set-ItemProperty $tcpKey -Name Enabled -Value 1; Ok "Đã bật TCP/IP" } else { Ok "TCP/IP đã bật sẵn" }
    if ($needMixed) { Set-ItemProperty $base -Name LoginMode -Value 2; Ok "Đã bật chế độ đăng nhập Mixed (SQL Server Authentication)" } else { Ok "Chế độ Mixed đã bật sẵn" }
    if ($needTcp -or $needMixed) {
        Info "Đang khởi động lại $service ..."
        Restart-Service $service -Force
    } elseif ($needStart) {
        Start-Service $service
    }
    Ok "$service đang chạy"
    if ($Instance -ne 'MSSQLSERVER') {
        Set-Service SQLBrowser -StartupType Automatic
        Start-Service SQLBrowser
        Ok "SQL Server Browser đang chạy (JDBC dùng để tìm cổng của instance)"
    }
} else {
    Ok "TCP/IP, chế độ Mixed, service và SQL Server Browser đều đã sẵn sàng"
}

# ---------------------------------------------------------------- 3. CSDL + tài khoản
$chars = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789'.ToCharArray()
$bytes = New-Object byte[] 18
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$password = 'Lib#' + (-join ($bytes | ForEach-Object { $chars[$_ % $chars.Length] })) + '9a'

$setupSql = @"
IF DB_ID(N'LibraryDB') IS NULL CREATE DATABASE LibraryDB COLLATE Vietnamese_CI_AS;
GO
IF DB_ID(N'LibraryDB_Test') IS NULL CREATE DATABASE LibraryDB_Test COLLATE Vietnamese_CI_AS;
GO
ALTER DATABASE LibraryDB SET READ_COMMITTED_SNAPSHOT ON WITH ROLLBACK IMMEDIATE;
ALTER DATABASE LibraryDB_Test SET READ_COMMITTED_SNAPSHOT ON WITH ROLLBACK IMMEDIATE;
GO
IF SUSER_ID(N'library_app') IS NULL
    CREATE LOGIN library_app WITH PASSWORD = N'$password', DEFAULT_DATABASE = LibraryDB, CHECK_POLICY = ON;
ELSE
    ALTER LOGIN library_app WITH PASSWORD = N'$password';
ALTER LOGIN library_app ENABLE;
GO
USE LibraryDB;
IF USER_ID(N'library_app') IS NULL CREATE USER library_app FOR LOGIN library_app;
ALTER ROLE db_owner ADD MEMBER library_app;
GO
USE LibraryDB_Test;
IF USER_ID(N'library_app') IS NULL CREATE USER library_app FOR LOGIN library_app;
ALTER ROLE db_owner ADD MEMBER library_app;
GO
"@
try {
    Invoke-Sql $server 'master' $setupSql
} catch {
    Fail ("Không tạo được CSDL/tài khoản: $($_.Exception.Message)`n" +
          "  Tài khoản Windows hiện tại cần quyền sysadmin trên instance $Instance (người cài SQL Server thường có sẵn).")
}
Ok "Đã tạo/cập nhật CSDL LibraryDB, LibraryDB_Test và tài khoản library_app"

# ---------------------------------------------------------------- 4. Ghi server.local.properties
if ($Instance -eq 'MSSQLSERVER') {
    $ipall = Get-ItemProperty "$tcpKey\IPAll"
    $port = if ($ipall.TcpPort) { $ipall.TcpPort } elseif ($ipall.TcpDynamicPorts) { $ipall.TcpDynamicPorts } else { '1433' }
    $hostPart = "localhost:$port"
} else {
    $hostPart = "localhost;instanceName=$Instance"
}
$props = @"
# Cấu hình CSDL RIÊNG của máy này – KHÔNG đưa lên git (có trong .gitignore).
# Tạo bởi database\setup.ps1 lúc $(Get-Date -Format 'dd/MM/yyyy HH:mm'). Chạy lại script để tạo mật khẩu mới.
db.url=jdbc:sqlserver://$hostPart;databaseName=LibraryDB;encrypt=false
db.testUrl=jdbc:sqlserver://$hostPart;databaseName=LibraryDB_Test;encrypt=false
db.user=library_app
db.password=$password
"@
[IO.File]::WriteAllText($localFile, $props, (New-Object Text.UTF8Encoding $false))
Ok "Đã ghi $localFile"

# ---------------------------------------------------------------- 5. Kiểm tra đăng nhập qua TCP (như JDBC)
$tcpServer = if ($Instance -eq 'MSSQLSERVER') { "tcp:localhost,$port" } else { "tcp:localhost\$Instance" }
try {
    $c = New-Object System.Data.SqlClient.SqlConnection "Server=$tcpServer;Database=LibraryDB;User ID=library_app;Password=$password;Connect Timeout=15"
    $c.Open(); $c.Close()
    Ok "Đăng nhập thử bằng library_app qua TCP thành công"
} catch {
    Warn "Chưa đăng nhập thử được qua TCP: $($_.Exception.Message)"
    Warn "Nếu vừa bật TCP/Mixed, hãy chắc chắn service đã khởi động lại rồi chạy lại script."
    exit 1
}

Write-Host "`n  HOÀN TẤT! Giờ mở VS Code → Run and Debug → 'Server + Client' → F5." -ForegroundColor Green
Write-Host "  Lần đầu chạy server sẽ tự tạo bảng + dữ liệu mẫu (mật khẩu mọi tài khoản mẫu: 123456).`n"
