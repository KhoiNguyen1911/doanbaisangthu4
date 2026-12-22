# =====================================================================
# Bật TCP/IP cho một instance SQL Server rồi khởi động lại service.
# Driver JDBC của Microsoft chỉ kết nối qua TCP.
# Cần chạy bằng quyền Administrator:
#   powershell -ExecutionPolicy Bypass -File database\enable-tcp-sqlserver.ps1 -Instance SQLSERVER2022
# Cổng: dùng cổng động + dịch vụ SQL Server Browser (JDBC tìm cổng qua instanceName).
# =====================================================================
param([string]$Instance = 'SQLSERVER2022')

$ErrorActionPreference = 'Stop'
try {
    $id = (Get-ItemProperty 'HKLM:\SOFTWARE\Microsoft\Microsoft SQL Server\Instance Names\SQL').$Instance
    if (-not $id) { throw "Không tìm thấy instance $Instance" }
    $tcp = "HKLM:\SOFTWARE\Microsoft\Microsoft SQL Server\$id\MSSQLServer\SuperSocketNetLib\Tcp"
    Set-ItemProperty -Path $tcp -Name Enabled -Value 1
    Write-Host "Đã bật TCP/IP cho $Instance ($id)."

    $service = 'MSSQL$' + $Instance
    Restart-Service -Name $service -Force
    Write-Host "Đã khởi động lại service $service."

    # SQL Server Browser giúp JDBC tìm cổng động của instance
    Set-Service -Name SQLBrowser -StartupType Automatic
    Start-Service -Name SQLBrowser
    Write-Host 'SQL Server Browser đang chạy.'
    Write-Host 'HOÀN TẤT – có thể đóng cửa sổ này.' -ForegroundColor Green
} catch {
    Write-Host "LỖI: $_" -ForegroundColor Red
}
Start-Sleep -Seconds 6
