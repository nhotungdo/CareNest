param(
    [switch]$CheckOnly,
    [int]$Port = 8080,
    [string]$ApiBaseUrl = "",
    [switch]$BuildOnly,
    [switch]$InstallOnly
)

$ErrorActionPreference = "Stop"
$Adb = "C:\Users\hunng\AppData\Local\Android\sdk\platform-tools\adb.exe"
$WatchGuid = "adb-RFAR931T6BA-ztHgGV"
$WatchDir = $PSScriptRoot
$ApkPath = Join-Path $WatchDir "build\app\outputs\flutter-apk\app-release.apk"

$TargetApiBaseUrl = $ApiBaseUrl.Trim().TrimEnd("/")
if ($TargetApiBaseUrl) {
    if ($TargetApiBaseUrl -notmatch "/api/v1$") {
        $TargetApiBaseUrl = "$TargetApiBaseUrl/api/v1"
    }
} else {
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
        throw "Không tìm thấy địa chỉ IP LAN của máy tính. Hãy truyền -ApiBaseUrl nếu dùng tunnel."
    }

    $TargetApiBaseUrl = "http://${LanIp}:${Port}/api/v1"
}

if ($BuildOnly) {
    Write-Host "Build APK với Backend API: $TargetApiBaseUrl" -ForegroundColor Green
    Push-Location $WatchDir
    try {
        flutter build apk --release "--dart-define=API_BASE_URL=$TargetApiBaseUrl"
        Write-Host "Đã build xong APK tại: $ApkPath" -ForegroundColor Green
    } finally {
        Pop-Location
    }
    exit 0
}

if (-not $CheckOnly -and -not $InstallOnly) {
    Push-Location $WatchDir
    try {
        flutter build apk --release "--dart-define=API_BASE_URL=$TargetApiBaseUrl"
    } finally {
        Pop-Location
    }
}

# Ưu tiên thiết bị đồng hồ đang online sẵn trước khi quét mDNS
& $Adb start-server | Out-Null
Start-Sleep -Seconds 1
$TargetEndpoint = $null
$DeviceLine = (& $Adb devices) | Where-Object {
    $_ -match "^(\d+\.\d+\.\d+\.\d+:\d+)\s+device$" -or $_ -match "^$WatchGuid\S*\s+device$"
} | Select-Object -First 1
if ($DeviceLine -match "^(.+?)\s+device$") {
    $TargetEndpoint = $Matches[1].Trim()
}

if (-not $TargetEndpoint) {
    $MdnsLines = @(& $Adb mdns services 2>&1)
    [array]::Reverse($MdnsLines)
    foreach ($line in $MdnsLines) {
        if ($line -match "$WatchGuid(?:\s+\(\d+\))?\s+_adb-tls-connect\._tcp\s+(\S+)") {
            $Candidate = $Matches[1]
            & cmd /c "`"$Adb`" connect $Candidate >nul 2>&1"
            $ConnectedLine = (& $Adb devices) | Where-Object {
                $_ -match "^$([regex]::Escape($Candidate))\s+device$"
            } | Select-Object -First 1
            if ($ConnectedLine) {
                $TargetEndpoint = $Candidate
                break
            }
        }
    }
}

if (-not $TargetEndpoint) {
    Write-Host "Chưa thấy Galaxy Watch 4 qua mDNS. Hãy mở 'Gỡ lỗi không dây' (Wireless debugging) trên đồng hồ cùng mạng Wi-Fi, hoặc dùng -BuildOnly." -ForegroundColor Yellow
    exit 1
}

Write-Host "Đã kết nối đồng hồ: $TargetEndpoint | Backend API: $TargetApiBaseUrl" -ForegroundColor Green

if ($CheckOnly) {
    exit 0
}

& $Adb -s $TargetEndpoint install -r $ApkPath
& $Adb -s $TargetEndpoint shell am start -n com.carenest.carenest_watch/.MainActivity
