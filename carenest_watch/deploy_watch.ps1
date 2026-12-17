param(
    [switch]$CheckOnly,
    [int]$Port = 8080
)

$ErrorActionPreference = "Stop"
$Adb = "C:\Users\hunng\AppData\Local\Android\sdk\platform-tools\adb.exe"
$WatchGuid = "adb-RFAR931T6BA-ztHgGV"
$WatchDir = $PSScriptRoot
$ApkPath = Join-Path $WatchDir "build\app\outputs\flutter-apk\app-release.apk"

# Lấy IPv4 Wi-Fi / LAN hiện tại của máy tính
$LanIp = (Get-NetIPAddress -AddressFamily IPv4 |
    Where-Object {
        $_.IPAddress -notlike "127.*" -and
        $_.IPAddress -notlike "169.254.*" -and
        $_.PrefixOrigin -ne "WellKnown" -and
        $_.InterfaceAlias -match "Wi-Fi|Ethernet|WLAN"
    } |
    Select-Object -First 1 -ExpandProperty IPAddress)

if (-not $LanIp) {
    $LanIp = (Get-NetIPAddress -AddressFamily IPv4 |
        Where-Object { $_.IPAddress -notlike "127.*" -and $_.IPAddress -notlike "169.254.*" } |
        Select-Object -First 1 -ExpandProperty IPAddress)
}

if (-not $LanIp) {
    throw "Không tìm thấy địa chỉ IP LAN của máy tính."
}

# Tìm Galaxy Watch 4 đã ghép nối qua mDNS
$MdnsLines = & $Adb mdns services 2>&1
$TargetEndpoint = $null
foreach ($line in $MdnsLines) {
    if ($line -match "$WatchGuid\s+_adb-tls-connect\._tcp\s+(\S+)") {
        $TargetEndpoint = $Matches[1]
        break
    }
}

if (-not $TargetEndpoint) {
    # Thử lấy thiết bị đang online sẵn
    $DeviceLine = (& $Adb devices) | Where-Object { $_ -match "^(\d+\.\d+\.\d+\.\d+:\d+)\s+device" } | Select-Object -First 1
    if ($DeviceLine -match "^(\S+)\s+device") {
        $TargetEndpoint = $Matches[1]
    }
}

if (-not $TargetEndpoint) {
    Write-Host "Chưa thấy Galaxy Watch 4 qua mDNS. Hãy mở 'Gỡ lỗi không dây' (Wireless debugging) trên đồng hồ cùng mạng Wi-Fi." -ForegroundColor Yellow
    exit 1
}

& $Adb connect $TargetEndpoint | Out-Null
Write-Host "Đã kết nối đồng hồ: $TargetEndpoint | Backend LAN: http://${LanIp}:${Port}/api/v1" -ForegroundColor Green

if ($CheckOnly) {
    exit 0
}

Push-Location $WatchDir
try {
    flutter build apk --release "--dart-define=API_BASE_URL=http://${LanIp}:${Port}/api/v1"
    & $Adb -s $TargetEndpoint install -r $ApkPath
    & $Adb -s $TargetEndpoint shell am start -n com.carenest.carenest_watch/.MainActivity
} finally {
    Pop-Location
}
